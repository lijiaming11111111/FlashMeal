package com.school.flashmeal.service;

import com.school.flashmeal.service.storage.StoredFile;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;

public interface FileStorageService {

    StoredFile upload(MultipartFile file);

    /** 供删除菜品、后台清理等场景使用 */
    void delete(String objectKey);

    /** 供后端代理读取或预签名下载使用 */
    InputStream open(String objectKey) throws IOException;

    /** objectKey -> 可访问 URL */
    String url(String objectKey);
}
