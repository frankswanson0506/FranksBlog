package com.myblog.myblog.model;

import java.util.List;

/** POST /ai/rag/index 请求体：{ "scope": "all" } 或 { "articleIds": [1,2,3] }。 */
public record RagIndexRequest(String scope, List<Long> articleIds) {
}
