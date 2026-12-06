package com.school.flashmeal.config;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.MessageChatMemoryAdvisor;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties(AiProperties.class)
public class ChatConfig {

    /**
     * ChatClient 不是自动注入的，只有 ChatClient.Builder 是自动配置的，需要自己 build。
     * ChatMemory 由 Spring AI 自动配置（内存版，默认窗口 20 条），这里把它挂到 advisor 上，
     * 之后 ChatHandler 里传的 CONVERSATION_ID 才会真正起作用。
     */
    @Bean
    public ChatClient chatClient(ChatClient.Builder builder, ChatMemory chatMemory) {
        return builder
                .defaultAdvisors(MessageChatMemoryAdvisor.builder(chatMemory).build())
                .build();
    }
}
