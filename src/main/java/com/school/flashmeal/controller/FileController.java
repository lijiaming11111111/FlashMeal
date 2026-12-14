package com.school.flashmeal.controller;

import com.school.flashmeal.common.Result;
import com.school.flashmeal.service.FileStorageService;
import com.school.flashmeal.service.storage.StoredFile;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequiredArgsConstructor
@Tag(name = "文件管理")
@RequestMapping("/file")
public class FileController {

    private final FileStorageService fileStorageService;

    @PostMapping(value = "/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "上传图片", description = "上传图片并返回访问地址")
    public Result<String> upload(@RequestPart("file") MultipartFile file) {
        StoredFile storedFile = fileStorageService.upload(file);
        return Result.success(storedFile.url());
    }
}
