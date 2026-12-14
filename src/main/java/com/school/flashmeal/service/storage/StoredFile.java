package com.school.flashmeal.service.storage;

/** objectKey 用于数据库/删除；url 返回给前端展示 */
public record StoredFile(String objectKey, String url) {
}
