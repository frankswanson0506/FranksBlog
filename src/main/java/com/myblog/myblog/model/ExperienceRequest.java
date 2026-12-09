package com.myblog.myblog.model;

/** 新增/修改经历的请求体：只传业务字段，id 与 createdAt 由后端管理。 */
public record ExperienceRequest(Integer year, String title, String category, String description) {
}
