package com.school.flashmeal.config;

import io.minio.*;
import io.minio.errors.ErrorResponseException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;


// 初始化Minio
@Slf4j
@Component
@RequiredArgsConstructor
public class MinioBucketInitializer implements ApplicationRunner {

    private final MinioClient minioClient;
    private final MinioProperties properties;

    @Override
    public void run(ApplicationArguments args) {
        String bucket = properties.bucket();
        try {
            ensureBucket(bucket);
            if (properties.publicRead()) {
                applyPublicReadPolicy(bucket);
            }
        } catch (Exception e) {
            // 启动阶段失败时把真正原因打出来，否则外层只会显示 "Failed to execute ApplicationRunner"
            log.error("MinIO 初始化失败：endpoint={}, bucket={}, accessKey={}, accessKey长度={}, 原因={}",
                    properties.endpoint(), bucket, mask(properties.accessKey()),
                    properties.accessKey() == null ? 0 : properties.accessKey().length(),
                    e.getMessage(), e);
            throw new IllegalStateException("MinIO 初始化失败：" + e.getMessage(), e);
        }
    }

    // 不存在就自动创建Minio的桶
    private void ensureBucket(String bucket) throws Exception {
        boolean exists = minioClient.bucketExists(
                BucketExistsArgs.builder().bucket(bucket).build());

        if (!exists) {
            if (!properties.autoCreateBucket()) {
                throw new IllegalStateException("MinIO bucket 不存在且未开启自动创建：" + bucket);
            }
            try {
                minioClient.makeBucket(MakeBucketArgs.builder().bucket(bucket).build());
                log.info("MinIO bucket 已创建：{}", bucket);
            } catch (ErrorResponseException e) {
                String code = e.errorResponse().code();
                // 并发启动或多实例部署时另一个实例可能刚创建成功
                if (!"BucketAlreadyOwnedByYou".equals(code)
                        && !"BucketAlreadyExists".equals(code)) {
                    throw e;
                }
            }
        }
    }

    private static String mask(String key) {
        if (key == null || key.isBlank()) {
            return "(空)";
        }
        return key.length() <= 4 ? "****" : key.substring(0, 4) + "****";
    }

    // 给直接可以访问的URL地址，但是是只读的，并且没有带Minio地址
    private void applyPublicReadPolicy(String bucket) {
        String policy = """
                {
                  "Version": "2012-10-17",
                  "Statement": [{
                    "Effect": "Allow",
                    "Principal": {"AWS": ["*"]},
                    "Action": ["s3:GetObject"],
                    "Resource": ["arn:aws:s3:::%s/*"]
                  }]
                }
                """.formatted(bucket);
        try {
            minioClient.setBucketPolicy(SetBucketPolicyArgs.builder()
                    .bucket(bucket).config(policy).build());
            log.info("MinIO bucket 已设置匿名只读策略：{}", bucket);
        } catch (Exception e) {
            // 有些环境由运维预先配好策略，应用账号没有 SetBucketPolicy 权限
            log.warn("MinIO bucket 只读策略设置失败，请确认策略已由运维配置：{}", bucket, e);
        }
    }
}
