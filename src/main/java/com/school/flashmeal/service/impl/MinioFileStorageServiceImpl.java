package com.school.flashmeal.service.impl;

import com.school.flashmeal.common.BusinessException;
import com.school.flashmeal.common.FileUploadValidator;
import com.school.flashmeal.config.MinioProperties;
import com.school.flashmeal.service.FileStorageService;
import com.school.flashmeal.service.storage.StoredFile;
import io.minio.*;
import io.minio.errors.MinioException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.security.InvalidKeyException;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class MinioFileStorageServiceImpl implements FileStorageService {

    private final MinioClient minioClient;
    private final MinioProperties properties;

    @Override
    public StoredFile upload(MultipartFile file) {
        String ext = FileUploadValidator.validateAndGetExtension(file);
        String objectKey = buildObjectKey(ext);
        String contentType = FileUploadValidator.contentTypeOf(ext);

        try (InputStream in = file.getInputStream()) {
            minioClient.putObject(PutObjectArgs.builder()
                    .bucket(properties.bucket())
                    .object(objectKey)
                    .stream(in, file.getSize(), -1)
                    .contentType(contentType)
                    .build());
            return new StoredFile(objectKey, url(objectKey));
        } catch (MinioException | IOException | InvalidKeyException | NoSuchAlgorithmException e) {
            log.error("MinIO 上传失败 bucket={}, object={}",
                    properties.bucket(), objectKey, e);
            throw new BusinessException("文件上传失败，请稍后重试");
        }
    }

    @Override
    public void delete(String objectKey) {
        try {
            minioClient.removeObject(RemoveObjectArgs.builder()
                    .bucket(properties.bucket()).object(objectKey).build());
        } catch (MinioException | IOException | InvalidKeyException | NoSuchAlgorithmException e) {
            log.error("MinIO 删除失败 bucket={}, object={}",
                    properties.bucket(), objectKey, e);
            throw new BusinessException("文件删除失败，请稍后重试");
        }
    }

    @Override
    public InputStream open(String objectKey) {
        try {
            return minioClient.getObject(GetObjectArgs.builder()
                    .bucket(properties.bucket()).object(objectKey).build());
        } catch (MinioException | IOException | InvalidKeyException | NoSuchAlgorithmException e) {
            log.error("MinIO 读取失败 bucket={}, object={}",
                    properties.bucket(), objectKey, e);
            throw new BusinessException("文件读取失败");
        }
    }

    @Override
    public String url(String objectKey) {
        String base = StringUtils.hasText(properties.publicUrl())
                ? properties.publicUrl()
                : properties.endpoint();
        return base.replaceAll("/+$", "")
                + "/" + properties.bucket() + "/" + objectKey;
    }

    private String buildObjectKey(String ext) {
        String date = LocalDate.now().format(DateTimeFormatter.BASIC_ISO_DATE);
        String name = UUID.randomUUID().toString().replace("-", "") + "." + ext;
        String prefix = properties.objectPrefix();
        return StringUtils.hasText(prefix) ? prefix + "/" + date + "/" + name
                : date + "/" + name;
    }
}
