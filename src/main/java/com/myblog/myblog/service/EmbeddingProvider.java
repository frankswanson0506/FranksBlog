package com.myblog.myblog.service;

import java.util.List;

/** 可插拔 embedding：智谱 embedding-3（语义）或本地确定性向量（兜底）。 */
public interface EmbeddingProvider {
    List<Double> embed(String text);
    double cosine(List<Double> a, List<Double> b);
    String name();
}
