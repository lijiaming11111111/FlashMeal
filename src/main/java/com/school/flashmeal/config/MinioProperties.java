package com.school.flashmeal.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

@ConfigurationProperties(prefix = "flashmeal.minio")
public record MinioProperties(
        String endpoint,
        String accessKey,
        String secretKey,
        @DefaultValue("flashmeal") String bucket,
        @DefaultValue("") String publicUrl,
        @DefaultValue("dish") String objectPrefix,
        @DefaultValue("true") boolean autoCreateBucket,
        @DefaultValue("true") boolean publicRead,
        @DefaultValue("604800") int presignedExpirySeconds) {
}