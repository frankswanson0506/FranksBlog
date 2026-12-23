package com.myblog.myblog.controller;

import com.myblog.myblog.model.RagAskRequest;
import com.myblog.myblog.model.RagIndexRequest;
import com.myblog.myblog.model.Result;
import com.myblog.myblog.service.RagService;
import com.myblog.myblog.service.VectorStore;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/ai/rag")
public class RagController {

    private final RagService ragService;
    private final VectorStore store;
    private final com.myblog.myblog.service.EmbeddingProvider embedder;

    public RagController(RagService ragService, VectorStore store,
                         com.myblog.myblog.service.EmbeddingProvider embedder) {
        this.ragService = ragService;
        this.store = store;
        this.embedder = embedder;
    }

    /** 索引触发：{ "scope": "all" } 或 { "articleIds": [1,2] }；幂等可重跑。 */
    @PostMapping("/index")
    public Result<Map<String, Object>> index(@RequestBody(required = false) RagIndexRequest req) {
        String scope = (req == null || req.scope() == null) ? "all" : req.scope();
        return Result.ok(ragService.index(scope, req == null ? null : req.articleIds()));
    }

    /** 问答：{ "question": "...", "topK": 3 } → { answer, sources, status }。 */
    @PostMapping("/ask")
    public Result<Map<String, Object>> ask(@RequestBody RagAskRequest req) {
        if (req == null) {
            throw new com.myblog.myblog.exception.AiException(400, "question is required");
        }
        return Result.ok(ragService.ask(req.question(), req.topK()));
    }

    /** Case B 对照：同一问题不给摘录，纯 LLM 回答（记录 fluent stranger）。 */
    @PostMapping("/ask-plain")
    public Result<Map<String, Object>> askPlain(@RequestBody RagAskRequest req) {
        if (req == null) {
            throw new com.myblog.myblog.exception.AiException(400, "question is required");
        }
        return Result.ok(ragService.askPlain(req.question()));
    }

    /** 索引核对：块数与一条样例元数据（indexing proof）。 */
    @GetMapping("/stats")
    public Result<Map<String, Object>> stats() {
        var chunks = store.loadAll();
        Map<String, Object> body = new java.util.LinkedHashMap<>();
        body.put("chunksStored", chunks.size());
        body.put("embedder", embedder.name());
        if (!chunks.isEmpty()) {
            body.put("sampleRecord", Map.of(
                    "articleId", chunks.get(0).getArticleId(),
                    "title", chunks.get(0).getTitle(),
                    "excerpt", chunks.get(0).getExcerpt(),
                    "vectorDim", chunks.get(0).getVector().size()));
        } else {
            body.put("sampleRecord", null);
        }
        return Result.ok(body);
    }
}
