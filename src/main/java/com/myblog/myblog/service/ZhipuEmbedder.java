package com.myblog.myblog.service;

import com.myblog.myblog.config.EmbeddingProperties;
import com.myblog.myblog.exception.AiException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 智谱 embedding-3（OpenAI 兼容 /embeddings），真实语义向量。
 * 仅在 rag.embedding.api-key 配置时启用；key 只住后端。
 */
@Component
public class ZhipuEmbedder implements EmbeddingProvider {

    private static final Logger log = LoggerFactory.getLogger(ZhipuEmbedder.class);

    private final EmbeddingProperties props;
    private final RestTemplate rest;
    private final ObjectMapper mapper = new ObjectMapper();

    public ZhipuEmbedder(EmbeddingProperties props) {
        this.props = props;
        SimpleClientHttpRequestFactory f = new SimpleClientHttpRequestFactory();
        f.setConnectTimeout(5000);
        f.setReadTimeout(30000);
        this.rest = new RestTemplate(f);
    }

    @Override
    public List<Double> embed(String text) {
        String input = (text == null || text.isBlank()) ? " " : text;
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.setBearerAuth(props.getApiKey());

        Map<String, Object> body = Map.of(
                "model", props.getModel(),
                "input", input);

        try {
            var resp = rest.postForEntity(
                    props.getBaseUrl().replaceAll("/$", "") + "/embeddings",
                    new HttpEntity<>(body, headers), String.class);
            JsonNode root = mapper.readTree(resp.getBody());
            JsonNode arr = root.path("data").path(0).path("embedding");
            if (!arr.isArray() || arr.isEmpty()) {
                throw new AiException(502, "Embedding provider returned an empty vector");
            }
            List<Double> vec = new ArrayList<>();
            double norm = 0.0;
            for (JsonNode n : arr) {
                double d = n.asDouble();
                vec.add(d);
                norm += d * d;
            }
            norm = Math.sqrt(norm);
            if (norm > 0) {
                for (int i = 0; i < vec.size(); i++) vec.set(i, vec.get(i) / norm);
            }
            return vec; // L2 归一化，余弦 = 点积
        } catch (Exception e) {
            log.error("Embedding call failed", e);
            throw new AiException(502, "Embedding call failed: " + e.getMessage());
        }
    }

    @Override
    public double cosine(List<Double> a, List<Double> b) {
        if (a == null || b == null || a.size() != b.size()) return 0.0;
        double dot = 0.0;
        for (int i = 0; i < a.size(); i++) dot += a.get(i) * b.get(i);
        return dot;
    }

    @Override
    public String name() {
        return "zhipu-" + props.getModel();
    }
}
