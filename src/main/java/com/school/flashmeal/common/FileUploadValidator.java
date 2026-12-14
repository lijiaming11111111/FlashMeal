package com.school.flashmeal.common;

import org.springframework.web.multipart.MultipartFile;

import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * 文件上传统一校验入口：空文件、大小、文件名与扩展名白名单。
 * 存储实现只负责写数据，不再各自复制一套校验规则。
 */
public final class FileUploadValidator {

    private static final Map<String, String> EXTENSION_TO_CONTENT_TYPE = Map.of(
            "jpg", "image/jpeg",
            "jpeg", "image/jpeg",
            "png", "image/png",
            "gif", "image/gif",
            "webp", "image/webp");

    private static final Set<String> ALLOWED_EXTENSIONS = EXTENSION_TO_CONTENT_TYPE.keySet();

    // 与 application.yml 中 spring.servlet.multipart.max-file-size 保持一致
    private static final long MAX_SIZE = 5L * 1024 * 1024;

    private FileUploadValidator() {
    }

    /**
     * 校验文件并返回规范化后的扩展名（小写、无点）。
     * Controller 与各存储实现都应以这个方法作为统一入口。
     */
    public static String validateAndGetExtension(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BusinessException("文件不能为空");
        }
        if (file.getSize() > MAX_SIZE) {
            throw new BusinessException("文件大小不能超过 5MB");
        }
        return extensionOf(file);
    }

    public static String extensionOf(MultipartFile file) {
        if (file == null) {
            throw new BusinessException("文件不能为空");
        }
        String original = file.getOriginalFilename();
        if (original == null || original.isBlank()) {
            throw new BusinessException("文件名不能为空");
        }

        // 某些客户端会携带完整路径（如 C:\fakepath\a.jpg），只保留文件名部分
        String baseName = original.replace('\\', '/');
        int slash = baseName.lastIndexOf('/');
        if (slash >= 0) {
            baseName = baseName.substring(slash + 1);
        }
        baseName = baseName.trim();

        int dot = baseName.lastIndexOf('.');
        if (dot < 0 || dot == baseName.length() - 1) {
            throw new BusinessException("文件缺少扩展名");
        }

        String ext = baseName.substring(dot + 1).toLowerCase(Locale.ROOT);
        if (!ALLOWED_EXTENSIONS.contains(ext)) {
            // 不回显客户端原始扩展名，避免反射型 XSS 与日志注入
            throw new BusinessException("不支持的文件类型，仅支持 jpg/jpeg/png/gif/webp");
        }
        return ext;
    }

    /**
     * 根据已经通过校验的扩展名获取 Content-Type。
     */
    public static String contentTypeOf(String extension) {
        String contentType = EXTENSION_TO_CONTENT_TYPE.get(extension);
        if (contentType == null) {
            throw new BusinessException("不支持的文件类型，仅支持 jpg/jpeg/png/gif/webp");
        }
        return contentType;
    }
}
