package com.school.flashmeal.config;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.MessageChatMemoryAdvisor;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.memory.ChatMemoryRepository;
import org.springframework.ai.chat.memory.MessageWindowChatMemory;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties(AiProperties.class)
public class ChatConfig {

    /**
     * 会话记忆的“使用策略”：只保留最近 N 条消息，真正的存取交给 ChatMemoryRepository。
     *
     * 这里显式 build 而不是交给 Spring AI 自动配置，是为了让窗口大小取自
     * flashmeal.ai.max-memory-messages（默认 20）。注入的 Repository 就是我们的
     * RedisChatMemoryRepository —— 自动配置里那个内存版 Repository 会因为
     * @ConditionalOnMissingBean 自动退让。
     */
    @Bean
    public ChatMemory chatMemory(ChatMemoryRepository chatMemoryRepository, AiProperties aiProperties) {
        return MessageWindowChatMemory.builder()
                .chatMemoryRepository(chatMemoryRepository)
                .maxMessages(aiProperties.maxMemoryMessages())
                .build();
    }

    /**
     * ChatClient 不是自动注入的，只有 ChatClient.Builder 是自动配置的，需要自己 build。
     * 把 ChatMemory 挂到 advisor 上，之后 ChatHandler 里传的 CONVERSATION_ID 才会真正起作用。
     */
    @Bean
    public ChatClient chatClient(ChatClient.Builder builder, ChatMemory chatMemory) {
        return builder
                .defaultAdvisors(MessageChatMemoryAdvisor.builder(chatMemory).build())
                .build();
    }
}
