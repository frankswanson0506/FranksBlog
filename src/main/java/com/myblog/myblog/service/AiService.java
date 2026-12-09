package com.myblog.myblog.service;

import com.myblog.myblog.config.LlmProperties;
import com.myblog.myblog.exception.AiException;
import com.myblog.myblog.model.Article;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;

/**
 * MyBlog 的第一位"会想的员工"：和 ArticleService 同级同规矩——
 * 从数据库取真文章、用 system+user 双信纸问 LLM、出错诚实抛异常。
 */
@Service
public class AiService {

    private static final Logger log = LoggerFactory.getLogger(AiService.class);

    private final LlmProperties llm;
    private final ArticleService articleService;
    private final RestTemplate rest;
    private final ObjectMapper mapper = new ObjectMapper();

    public AiService(LlmProperties llm, ArticleService articleService) {
        this.llm = llm;
        this.articleService = articleService;
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(5000);
        factory.setReadTimeout(60000);
        this.rest = new RestTemplate(factory);
    }

    /** 默认摘要（Level 1 路径）：几句话、中性语气。 */
    public String summarize(Long articleId) {
        return summarize(articleId, null, null);
    }

    /** Level 3：长度/风格选项只从白名单取值，重塑 system prompt，不接受自由文本。 */
    public String summarize(Long articleId, String length, String style) {
        if (articleId == null) {
            throw new AiException(400, "articleId is required");
        }

        // ① 从数据库加载耐久的真文章 —— 不是前端送来的文本
        Article article = articleService.findById(articleId)
                .orElseThrow(() -> new NoSuchElementException("Article not found"));

        String content = article.getContent();
        if (content == null || content.trim().length() < 15) {
            // 边界案例：空/近空内容要诚实失败，不让模型流利地编造
            throw new AiException(400, "Nothing to summarize: article content is empty or too short");
        }
        content = content.trim();

        // Level 3 护栏先校验：不接受自由文本，防 prompt 注入
        String lengthPhrase = switch (length == null ? "normal" : length) {
            case "short" -> "in 1-2 short sentences";
            case "normal" -> "in a few sentences";
            case "detailed" -> "in 4-6 sentences";
            default -> throw new AiException(400, "Unsupported summary length");
        };
        String stylePhrase = switch (style == null ? "plain" : style) {
            case "plain" -> "plain and neutral";
            case "friendly" -> "warm and friendly";
            case "academic" -> "formal and precise";
            default -> throw new AiException(400, "Unsupported summary style");
        };

        if (llm.getApiKey() == null || llm.getApiKey().isBlank()) {
            throw new AiException(503, "AI key is not configured on the server");
        }
        if (llm.getBaseUrl() == null || llm.getBaseUrl().isBlank()) {
            throw new AiException(503, "AI base URL is not configured on the server");
        }

        // ② 双信纸：system 定角色，user 装材料（只用原文，不编事实）
        String system = "You are MyBlog's writing helper. Summarize " + lengthPhrase
                + " in a " + stylePhrase + " tone. "
                + "Use only the given content; do not invent facts.";
        String user = "Title: " + article.getTitle() + "\nContent: " + content;

        // 调试顺序本周升级为：what was sent → what came back → then the UI。
        // 只记录 prompt 形状与长度，绝不记录 key。
        log.info("AI request: articleId={}, model={}, length={}, style={}, system={}, userChars={}",
                articleId, llm.getModel(), lengthPhrase, stylePhrase, system, user.length());

        Map<String, Object> request = Map.of(
                "model", llm.getModel(),
                "messages", List.of(
                        Map.of("role", "system", "content", system),
                        Map.of("role", "user", "content", user)));

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.setBearerAuth(llm.getApiKey()); // key 只在这里出现，只住在后端

        try {
            ResponseEntity<String> resp = rest.postForEntity(
                    llm.getBaseUrl().replaceAll("/$", "") + "/chat/completions",
                    new HttpEntity<>(request, headers), String.class);

            JsonNode root = mapper.readTree(resp.getBody());
            JsonNode textNode = root.path("choices").path(0).path("message").path("content");
            String summary = textNode.asText("");
            if (summary.isBlank()) {
                throw new AiException(502, "AI returned an empty summary");
            }
            log.info("AI response: articleId={}, summaryChars={}", articleId, summary.length());
            return summary.trim();
        } catch (HttpClientErrorException.Unauthorized e) {
            throw new AiException(502, "AI key invalid or missing (401 from provider)");
        } catch (HttpClientErrorException e) {
            throw new AiException(502, "AI provider rejected the request: HTTP " + e.getStatusCode().value());
        } catch (ResourceAccessException e) {
            throw new AiException(504, "AI request timed out or network unreachable");
        } catch (AiException e) {
            throw e;
        } catch (Exception e) {
            throw new AiException(502, "AI request failed: " + e.getMessage());
        }
    }
}
