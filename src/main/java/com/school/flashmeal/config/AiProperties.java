package com.school.flashmeal.config;


import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;


@ConfigurationProperties(prefix = "flashmeal.ai")
public record AiProperties(
        @DefaultValue("classpath:prompts/ordering-system.st") String promptLocation,
        @DefaultValue("20") int maxMemoryMessages,
        @DefaultValue("7") int conversationTtlDays,
        @DefaultValue("20") int rateLimitPerMinute,
        @DefaultValue("2000") int maxMessageLength,
        @DefaultValue("5") int orderTokenTtlMinutes) {

}