package com.school.flashmeal.controller;

import com.school.flashmeal.common.BusinessException;
import com.school.flashmeal.common.Result;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Set;
import java.util.UUID;

@RestController
@Tag(name = "文件管理")
@RequestMapping("/file")
public class FileController {

    private static final Set<String> ALLOWED_EXTENSIONS = Set.of("jpg", "jpeg", "png", "gif", "webp");

    @Value("${flashmeal.upload.path:./uploads}")
    private String uploadPath;

    @PostMapping("/upload")
    @Operation(summary = "上传图片", description = "上传图片并返回访问地址")
    public Result<String> upload(@RequestParam MultipartFile file){
        String originalFilename = file.getOriginalFilename();
        if (originalFilename == null || originalFilename.isBlank()){
            throw new BusinessException("文件名不能为空");
        }
        int dot = originalFilename.lastIndexOf(".");
        if (dot < 0 || dot == originalFilename.length() - 1){
            throw new BusinessException("文件缺少扩展名");
        }
        String ext = originalFilename.substring(dot + 1).toLowerCase();
        if (!ALLOWED_EXTENSIONS.contains(ext)){
            throw new BusinessException("不支持的文件类型：" + ext);
        }

        String fileName = UUID.randomUUID() + "." + ext;
        Path dir = Paths.get(uploadPath).toAbsolutePath().normalize();
        try {
            Files.createDirectories(dir);
            file.transferTo(dir.resolve(fileName));
        } catch (IOException e) {
            throw new BusinessException("文件保存失败");
        }
        return Result.success("/uploads/" + fileName);
    }
}
