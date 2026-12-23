package com.myblog.myblog.model;

import java.util.List;

/**
 * 一个已索引的文本块：向量 + 元数据。
 * 元数据（articleId/title/excerpt）不可省——前端的来源卡片全靠它。
 */
public class RagChunk {
    private Long articleId;
    private String title;
    private String excerpt;
    private List<Double> vector;

    public RagChunk() { }

    public RagChunk(Long articleId, String title, String excerpt, List<Double> vector) {
        this.articleId = articleId;
        this.title = title;
        this.excerpt = excerpt;
        this.vector = vector;
    }

    public Long getArticleId() { return articleId; }
    public void setArticleId(Long articleId) { this.articleId = articleId; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public String getExcerpt() { return excerpt; }
    public void setExcerpt(String excerpt) { this.excerpt = excerpt; }
    public List<Double> getVector() { return vector; }
    public void setVector(List<Double> vector) { this.vector = vector; }
}
