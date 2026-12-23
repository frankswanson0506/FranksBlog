package com.myblog.myblog.model;

/** POST /ai/rag/ask 请求体：{ "question": "...", "topK": 3 }。 */
public record RagAskRequest(String question, Integer topK) {
}
