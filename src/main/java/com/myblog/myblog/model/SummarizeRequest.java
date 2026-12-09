package com.myblog.myblog.model;

/** POST /ai/articles/summarize 的请求体：只送 id，正文由后端从库里取。 */
public record SummarizeRequest(Long articleId, String length, String style) {
}
