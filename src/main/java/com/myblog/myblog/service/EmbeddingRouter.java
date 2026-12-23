package com.myblog.myblog.service;

import com.myblog.myblog.config.EmbeddingProperties;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 按配置选择 embedding 后端：
 * 配了 rag.embedding.api-key → 智谱 embedding-3（语义）；
 * 否则 → 本地确定性字符 n-gram 向量（兜底，零 key 可跑）。
 */
@Component
@Primary
public class EmbeddingRouter implements EmbeddingProvider {

    private final EmbeddingProperties props;
    private final ZhipuEmbedder zhipu;
    private final LocalEmbedder local;

    public EmbeddingRouter(EmbeddingProperties props, ZhipuEmbedder zhipu, LocalEmbedder local) {
        this.props = props;
        this.zhipu = zhipu;
        this.local = local;
    }

    private EmbeddingProvider active() {
        return props.configured() ? zhipu : local;
    }

    @Override
    public List<Double> embed(String text) {
        return active().embed(text);
    }

    @Override
    public double cosine(List<Double> a, List<Double> b) {
        return active().cosine(a, b);
    }

    @Override
    public String name() {
        return active().name();
    }
}
