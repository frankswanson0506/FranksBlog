package com.myblog.myblog.service;

import com.myblog.myblog.config.LlmProperties;
import com.myblog.myblog.exception.AiException;
import com.myblog.myblog.model.Article;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.function.Consumer;

/**
 * MyBlog 的"会想的员工"：和 ArticleService 同级同规矩——
 * 从数据库取真文章、用 system+user 双信纸问 LLM、出错诚实抛异常。
 * Week13：同一颗大脑，新增逐 chunk 的流式交付（stream=true）。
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

    /** 一次校验后的提问：system + user + 需要的 articleId 都已确认。 */
    private record Prepared(Long articleId, String system, String user) { }

    /** 公共的取文章 / 边界 / 白名单 / key 校验——非流与流两条路共用，规矩一致。 */
    private Prepared prepare(Long articleId, String length, String style) {
        if (articleId == null) {
            throw new AiException(400, "articleId is required");
        }
        Article article = articleService.findById(articleId)
                .orElseThrow(() -> new NoSuchElementException("Article not found"));

        String content = article.getContent();
        if (content == null || content.trim().length() < 15) {
            throw new AiException(400, "Nothing to summarize: article content is empty or too short");
        }
        content = content.trim();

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

        String system = "You are MyBlog's writing helper. Summarize " + lengthPhrase
                + " in a " + stylePhrase + " tone. "
                + "Use only the given content; do not invent facts.";
        String user = "Title: " + article.getTitle() + "\nContent: " + content;

        log.info("AI request prepared: articleId={}, model={}, system={}, userChars={}",
                articleId, llm.getModel(), system, user.length());
        return new Prepared(articleId, system, user);
    }

    /** 通用非流式对话：Week14 RAG 复用同一条后端代理链与 key hygiene。 */
    public String chat(String system, String user) {
        if (llm.getApiKey() == null || llm.getApiKey().isBlank()) {
            throw new AiException(503, "AI key is not configured on the server");
        }
        if (llm.getBaseUrl() == null || llm.getBaseUrl().isBlank()) {
            throw new AiException(503, "AI base URL is not configured on the server");
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", llm.getModel());
        body.put("stream", false);
        body.put("messages", List.of(
                Map.of("role", "system", "content", system),
                Map.of("role", "user", "content", user)));

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.setBearerAuth(llm.getApiKey());

        try {
            ResponseEntity<String> resp = rest.postForEntity(
                    llm.getBaseUrl().replaceAll("/$", "") + "/chat/completions",
                    new HttpEntity<>(body, headers), String.class);
            JsonNode root = mapper.readTree(resp.getBody());
            String answer = root.path("choices").path(0).path("message").path("content").asText("");
            if (answer.isBlank()) {
                throw new AiException(502, "AI returned an empty answer");
            }
            return answer.trim();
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

    /** Week12 非流式路径（保留为对照组 / 回退）。 */
    public String summarize(Long articleId) {
        return summarize(articleId, null, null);
    }

    /** Week12 非流式路径 + Level3 白名单选项。 */
    public String summarize(Long articleId, String length, String style) {
        Prepared p = prepare(articleId, length, style);
        Map<String, Object> request = requestBody(p, false);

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
            log.info("AI response: articleId={}, summaryChars={}", p.articleId(), summary.length());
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

    /**
     * Week13 流式路径：stream=true，逐行读 SSE，每来一个增量 piece 就立刻交给 onText。
     * 定义性规则：绝不先收集完整答案再一次性 push（那是 buffering costume）。
     */
    public void streamSummarize(Long articleId, String length, String style, Consumer<String> onText) {
        Prepared p = prepare(articleId, length, style);
        Map<String, Object> request = requestBody(p, true);
        String json;
        try {
            json = mapper.writeValueAsString(request);
        } catch (Exception e) {
            throw new AiException(502, "Failed to build AI request: " + e.getMessage());
        }

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.setAccept(List.of(MediaType.TEXT_EVENT_STREAM));
        headers.setBearerAuth(llm.getApiKey());

        log.info("AI stream open: articleId={}, model={}, system={}, userChars={}",
                p.articleId(), llm.getModel(), p.system(), p.user().length());

        try {
            rest.execute(llm.getBaseUrl().replaceAll("/$", "") + "/chat/completions",
                    HttpMethod.POST,
                    req -> {
                        req.getHeaders().putAll(headers);
                        req.getBody().write(json.getBytes(StandardCharsets.UTF_8));
                    },
                    response -> {
                        int chunks = 0;
                        try (BufferedReader reader = new BufferedReader(
                                new InputStreamReader(response.getBody(), StandardCharsets.UTF_8))) {
                            String line;
                            while ((line = reader.readLine()) != null) {
                                line = line.trim();
                                if (line.isEmpty() || !line.startsWith("data:")) {
                                    continue;
                                }
                                String data = line.substring(5).trim();
                                if ("[DONE]".equals(data)) {
                                    break;
                                }
                                JsonNode node = mapper.readTree(data);
                                String piece = extractPiece(node);
                                if (!piece.isEmpty()) {
                                    chunks++;
                                    onText.accept(piece); // 立即交付，不缓存
                                }
                            }
                        }
                        log.info("AI stream closed: articleId={}, chunks={}", p.articleId(), chunks);
                        return null;
                    });
        } catch (HttpClientErrorException.Unauthorized e) {
            throw new AiException(502, "AI key invalid or missing (401 from provider)");
        } catch (HttpClientErrorException e) {
            throw new AiException(502, "AI provider rejected the request: HTTP " + e.getStatusCode().value());
        } catch (ResourceAccessException e) {
            throw new AiException(504, "AI request timed out or network unreachable");
        } catch (AiException e) {
            throw e;
        } catch (Exception e) {
            throw new AiException(502, "AI stream failed: " + e.getMessage());
        }
    }

    private Map<String, Object> requestBody(Prepared p, boolean stream) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", llm.getModel());
        body.put("stream", stream);
        body.put("messages", List.of(
                Map.of("role", "system", "content", p.system()),
                Map.of("role", "user", "content", p.user())));
        return body;
    }

    /** provider-flexible：delta.content / delta.text / message.content 都认。 */
    private String extractPiece(JsonNode node) {
        JsonNode choice = node.path("choices").path(0);
        JsonNode delta = choice.path("delta");
        String piece = delta.path("content").asText("");
        if (piece.isEmpty()) {
            piece = delta.path("text").asText("");
        }
        if (piece.isEmpty()) {
            piece = choice.path("message").path("content").asText("");
        }
        return piece;
    }
}
