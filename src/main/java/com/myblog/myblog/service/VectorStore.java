package com.myblog.myblog.service;

import com.myblog.myblog.model.RagChunk;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * 本地文件向量库（provider-flexible，零 Docker）：data/rag-store.json。
 * 存向量 + 元数据 {articleId,title,excerpt}，重启仍在，可反复重建。
 */
@Component
public class VectorStore {

    private static final Logger log = LoggerFactory.getLogger(VectorStore.class);
    private static final Path FILE = Path.of("data", "rag-store.json");

    private final ObjectMapper mapper = new ObjectMapper();
    private final EmbeddingProvider embedder;

    public VectorStore(EmbeddingProvider embedder) {
        this.embedder = embedder;
    }

    public synchronized List<RagChunk> loadAll() {
        if (!Files.exists(FILE)) return new ArrayList<>();
        try {
            String json = Files.readString(FILE, StandardCharsets.UTF_8);
            if (json.isBlank()) return new ArrayList<>();
            return mapper.readValue(json, new TypeReference<List<RagChunk>>() { });
        } catch (IOException e) {
            log.error("Failed to read vector store", e);
            return new ArrayList<>();
        }
    }

    public synchronized void replaceAll(List<RagChunk> chunks) {
        try {
            Files.createDirectories(FILE.getParent());
            String json = mapper.writeValueAsString(chunks);
            Files.writeString(FILE, json, StandardCharsets.UTF_8);
            log.info("Vector store saved: {} chunks -> {}", chunks.size(), FILE);
        } catch (IOException e) {
            throw new IllegalStateException("Failed to write vector store: " + e.getMessage(), e);
        }
    }

    public synchronized int count() {
        return loadAll().size();
    }

    /** 按余弦相似度降序取 topK；返回分数附在每条上以便调试与阈值判定。 */
    public List<Scored> search(List<Double> queryVec, int topK) {
        List<Scored> scored = new ArrayList<>();
        for (RagChunk c : loadAll()) {
            double score = embedder.cosine(queryVec, c.getVector());
            scored.add(new Scored(score, c));
        }
        scored.sort(Comparator.comparingDouble(Scored::score).reversed());
        return scored.stream().limit(topK).toList();
    }

    public record Scored(double score, RagChunk chunk) { }
}
