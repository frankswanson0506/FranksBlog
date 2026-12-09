package com.myblog.myblog.controller;

import com.myblog.myblog.model.Result;
import com.myblog.myblog.model.SummarizeRequest;
import com.myblog.myblog.service.AiService;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/ai")
public class AiController {

    private final AiService aiService;

    public AiController(AiService aiService) {
        this.aiService = aiService;
    }

    /** 请求体 { "articleId": 1 } —— 只送 id；文章从库里来，不从前端来。 */
    @PostMapping("/articles/summarize")
    public Result<Map<String, String>> summarize(@RequestBody SummarizeRequest req) {
        if (req == null || req.articleId() == null) {
            throw new com.myblog.myblog.exception.AiException(400, "articleId is required");
        }
        String summary = aiService.summarize(req.articleId(), req.length(), req.style());
        return Result.ok(Map.of("summary", summary));
    }
}
