package com.myblog.myblog.model;

/** 来源卡片：告诉读者答案是从哪篇文章的哪段摘出来的。 */
public record RagSource(Long articleId, String title, String excerpt) {
}
