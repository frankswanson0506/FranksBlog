package com.myblog.myblog.service;

import com.myblog.myblog.exception.AiException;
import com.myblog.myblog.model.Article;
import com.myblog.myblog.model.RagChunk;
import com.myblog.myblog.model.RagSource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Week14 个人知识 RAG pipeline：
 *   chunk → embed → store → retrieve(topK=3) → generate（grounded prompt）
 * 语料 = 用户自己的 Articles；来源卡片由索引时的元数据构建。
 * 诚实边界：空索引 / no-hit 时不调用 LLM 编造，直接返回 "I don't know from MyBlog's articles"。
 */
@Service
public class RagService {

    private static final Logger log = LoggerFactory.getLogger(RagService.class);

    // 课堂默认：块长 ~300-800 字符，轻重叠；topK=3
    private static final int CHUNK_SIZE = 400;
    private static final int OVERLAP = 60;
    private static final int DEFAULT_TOPK = 3;
    // no-hit 阈值按 embedding 后端区分：本地 n-gram 实测 Case A top=0.650 / Case C top=0.336
    private static final double MIN_SCORE_LOCAL = 0.38;
    // 智谱 embedding-3 语义向量余弦分布不同，拿到 key 后按实测校准
    private static final double MIN_SCORE_ZHIPU = 0.32;

    private double minScore() {
        return embedder.name().startsWith("zhipu") ? MIN_SCORE_ZHIPU : MIN_SCORE_LOCAL;
    }

    private final ArticleService articleService;
    private final EmbeddingProvider embedder;
    private final VectorStore store;
    private final AiService aiService;

    public RagService(ArticleService articleService, EmbeddingProvider embedder,
                      VectorStore store, AiService aiService) {
        this.articleService = articleService;
        this.embedder = embedder;
        this.store = store;
        this.aiService = aiService;
    }

    /** 索引触发：scope=all 或指定 articleIds；幂等可重跑。 */
    public Map<String, Object> index(String scope, List<Long> articleIds) {
        List<Article> articles = new ArrayList<>();
        if (articleIds != null && !articleIds.isEmpty()) {
            for (Long id : articleIds) {
                articleService.findById(id).ifPresent(articles::add);
            }
        } else {
            // 默认全量：走分页把库里所有文章取出来
            long page = 1;
            while (true) {
                var result = articleService.search(null, page, 100);
                List<Article> batch = result.getItems();
                articles.addAll(batch);
                if (batch.size() < 100) break;
                page++;
            }
        }

        List<RagChunk> chunks = new ArrayList<>();
        for (Article a : articles) {
            if (a.getContent() == null || a.getContent().trim().length() < 15) {
                continue; // 空/近空文章不入索引，避免噪声
            }
            String text = "Title: " + a.getTitle() + "\n" + a.getContent().trim();
            for (String piece : chunk(text)) {
                chunks.add(new RagChunk(a.getId(), a.getTitle(), piece, embedder.embed(piece)));
            }
        }
        store.replaceAll(chunks); // 全量重建，保证可重复触发且无残留
        log.info("RAG index done: articles={}, chunks={}", articles.size(), chunks.size());
        return Map.of("indexedArticles", articles.size(), "chunksStored", chunks.size());
    }

    /** 问答：embed → retrieve topK → grounded prompt → generate + sources。 */
    public Map<String, Object> ask(String question, Integer topK) {
        if (question == null || question.isBlank()) {
            throw new AiException(400, "question is required");
        }
        int k = (topK == null || topK < 1) ? DEFAULT_TOPK : Math.min(topK, 10);

        List<RagChunk> all = store.loadAll();
        if (all.isEmpty()) {
            return honest("MyBlog's article index is empty. Please run POST /ai/rag/index first.",
                    List.of(), "empty_index");
        }

        List<VectorStore.Scored> hits = store.search(embedder.embed(question), k);
        log.info("RAG retrieve: question={}, topScores={}", question,
                hits.stream().map(h -> String.format("%.3f", h.score())).toList());

        double min = minScore();
        // no-hit：检索不出相关摘录 → 诚实拒绝，不编造答案与来源
        if (hits.isEmpty() || hits.get(0).score() < min) {
            return honest("I don't know from MyBlog's articles — none of my articles cover this.",
                    List.of(), "no_hit");
        }

        // 只把达到阈值的命中作为上下文（避免把弱相关块塞进 prompt）
        List<VectorStore.Scored> used = hits.stream().filter(h -> h.score() >= min).toList();
        StringBuilder context = new StringBuilder();
        List<RagSource> sources = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (int i = 0; i < used.size(); i++) {
            RagChunk c = used.get(i).chunk();
            context.append("[").append(i + 1).append("] Article #")
                   .append(c.getArticleId()).append(" \"").append(c.getTitle()).append("\": ")
                   .append(c.getExcerpt()).append("\n");
            String key = c.getArticleId() + "|" + c.getExcerpt();
            if (seen.add(key)) {
                sources.add(new RagSource(c.getArticleId(), c.getTitle(), c.getExcerpt()));
            }
        }

        String system = "You are MyBlog's personal knowledge helper. "
                + "Answer ONLY using the provided article excerpts. "
                + "If the excerpts are insufficient, say you don't know from MyBlog's articles. "
                + "Do not invent facts, numbers, or sources.";
        String user = "Article excerpts:\n" + context + "\nQuestion: " + question;

        String answer = aiService.chat(system, user);
        return Map.of("answer", answer, "sources", sources, "status", "ok");
    }

    /** Case B 对照：同一个问题走纯 LLM（不给任何摘录）——记录"流利的陌生人"。 */
    public Map<String, Object> askPlain(String question) {
        if (question == null || question.isBlank()) {
            throw new AiException(400, "question is required");
        }
        String system = "You are a helpful assistant. Answer the user's question concisely.";
        String answer = aiService.chat(system, question);
        return Map.of("answer", answer, "sources", List.of(), "status", "plain_no_retrieval");
    }

    private Map<String, Object> honest(String answer, List<RagSource> sources, String status) {
        return Map.of("answer", answer, "sources", sources, "status", status);
    }

    /** 轻量分块：按字符窗口 + 轻重叠，优先在标点/换行处断开。 */
    private List<String> chunk(String text) {
        List<String> out = new ArrayList<>();
        int start = 0;
        int n = text.length();
        while (start < n) {
            int end = Math.min(n, start + CHUNK_SIZE);
            if (end < n) {
                int breakAt = text.lastIndexOf('\n', end);
                if (breakAt > start + CHUNK_SIZE / 2) end = breakAt;
            }
            String piece = text.substring(start, end).trim();
            if (!piece.isEmpty()) out.add(piece);
            if (end >= n) break;
            start = Math.max(start + 1, end - OVERLAP);
        }
        return out;
    }
}
