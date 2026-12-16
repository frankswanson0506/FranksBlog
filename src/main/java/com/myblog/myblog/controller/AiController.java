package com.myblog.myblog.controller;

import com.myblog.myblog.exception.AiException;
import com.myblog.myblog.model.Result;
import com.myblog.myblog.model.SummarizeRequest;
import com.myblog.myblog.service.AiService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

@RestController
@RequestMapping("/ai")
public class AiController {

    private static final Logger log = LoggerFactory.getLogger(AiController.class);

    private final AiService aiService;
    private final ExecutorService streamWorkers = Executors.newCachedThreadPool();

    public AiController(AiService aiService) {
        this.aiService = aiService;
    }

    /** Week12 非流式路径：请求体 { "articleId": 1 } —— 只送 id；文章从库里来。 */
    @PostMapping("/articles/summarize")
    public Result<Map<String, String>> summarize(@RequestBody SummarizeRequest req) {
        if (req == null || req.articleId() == null) {
            throw new AiException(400, "articleId is required");
        }
        String summary = aiService.summarize(req.articleId(), req.length(), req.style());
        return Result.ok(Map.of("summary", summary));
    }

    /**
     * Week13 流式路径：GET /ai/articles/summarize/stream?articleId=1
     * text/event-stream；逐 chunk 发 {"text":...}，结束 {"done":true}，出错 {"error":"..."}。
     * key 仍只在后端 LlmProperties；浏览器只拿到文字增量。
     */
    @GetMapping(value = "/articles/summarize/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter summarizeStream(@RequestParam(required = false) Long articleId,
                                      @RequestParam(required = false) String length,
                                      @RequestParam(required = false) String style) {
        SseEmitter emitter = new SseEmitter(180_000L); // 3 分钟上限，防挂死
        emitter.onTimeout(() -> log.warn("SSE timeout: articleId={}", articleId));

        streamWorkers.execute(() -> {
            try {
                if (articleId == null) {
                    throw new AiException(400, "articleId is required");
                }
                aiService.streamSummarize(articleId, length, style, piece -> {
                    try {
                        emitter.send(SseEmitter.event().data(Map.of("text", piece)));
                    } catch (IOException e) {
                        throw new IllegalStateException("client disconnected", e);
                    }
                });
                emitter.send(SseEmitter.event().data(Map.of("done", true)));
                emitter.complete();
            } catch (NoSuchElementException e) {
                sendError(emitter, 404, "Article not found");
            } catch (AiException e) {
                sendError(emitter, e.getCode(), e.getMessage());
            } catch (Exception e) {
                log.error("SSE stream failed: articleId={}", articleId, e);
                sendError(emitter, 500, "AI stream failed: " + e.getMessage());
            }
        });
        return emitter;
    }

    private void sendError(SseEmitter emitter, int code, String message) {
        try {
            emitter.send(SseEmitter.event().data(Map.of("error", message, "code", code)));
            emitter.complete();
        } catch (IOException ignored) {
            emitter.completeWithError(ignored);
        }
    }
}
