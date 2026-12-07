package com.school.flashmeal.agent.memory;

import com.school.flashmeal.common.RedisKeyConstants;
import com.school.flashmeal.config.AiProperties;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.memory.ChatMemoryRepository;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.MessageType;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Repository;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

import java.time.Duration;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * 基于 Redis 的会话记忆仓库。
 *
 * 【它在整个 AI 对话里负责什么？】
 * Spring AI 会把“会话 ID -> 聊天记录”的存取抽象成 ChatMemoryRepository 接口。
 * 默认实现 InMemoryChatMemoryRepository 把记录放在 JVM 内存里，应用一重启就丢，
 * 多台机器之间也不共享。这里换成 Redis，做到：
 *   - 服务重启后会话还在；
 *   - 多实例部署时任何一台都能读到同一份上下文；
 *   - 通过 TTL 让过期会话自动清理，不会只增不减。
 *
 * 【为什么不直接实现 ChatMemory？】
 * ChatMemory 负责“怎么用记忆”（比如只保留最近 N 条），
 * ChatMemoryRepository 负责“存在哪里”。我们只替换存储层，
 * 窗口裁剪策略继续复用 Spring AI 的 MessageWindowChatMemory。
 *
 * 【Redis 里长什么样？】
 *   key    ai:conv:messages:<conversationId>
 *   value  [{"role":"USER","text":"我想吃辣的"},{"role":"ASSISTANT","text":"..."}]
 *   TTL    7 天（flashmeal.ai.conversation-ttl-days）
 *
 * 【为什么不用 RedisTemplate<String,Object>？】
 * 它的 JSON 序列化器会写入 Java 类型信息（@class 之类），存出来的不是干净的 JSON 数组；
 * 这里用 StringRedisTemplate 自己序列化，Redis 里的内容可读、可调试。
 */
@Slf4j
@Repository
public class RedisChatMemoryRepository implements ChatMemoryRepository {

    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;
    /** 会话记忆的过期时间，来自配置 flashmeal.ai.conversation-ttl-days。 */
    private final Duration ttl;

    public RedisChatMemoryRepository(StringRedisTemplate redisTemplate,
                                     ObjectMapper objectMapper,
                                     AiProperties aiProperties) {
        this.redisTemplate = redisTemplate;
        this.objectMapper = objectMapper;
        this.ttl = Duration.ofDays(aiProperties.conversationTtlDays());
    }

    /**
     * 列出所有会话 ID。
     * 生产环境数据量大时 keys 命令会阻塞 Redis，通常改用 SCAN；
     * 这里只是接口要求实现，业务里没有调用，先用 keys 保持简单。
     */
    @Override
    public List<String> findConversationIds() {
        Set<String> keys = redisTemplate.keys(RedisKeyConstants.AI_CONV_MESSAGES + "*");
        if (keys == null || keys.isEmpty()) {
            return List.of();
        }
        return keys.stream()
                // 去掉前缀，只保留 conversationId
                .map(key -> key.substring(RedisKeyConstants.AI_CONV_MESSAGES.length()))
                .toList();
    }

    /**
     * 读取某个会话的全部消息。
     * 注意：会话不存在时必须返回空列表而不是 null，
     * 因为 MessageWindowChatMemory 拿到 null 会直接空指针。
     */
    @Override
    public List<Message> findByConversationId(String conversationId) {
        if (conversationId == null || conversationId.isBlank()) {
            return List.of();
        }
        String json = redisTemplate.opsForValue().get(messagesKey(conversationId));
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            StoredMessage[] storedMessages = objectMapper.readValue(json, StoredMessage[].class);
            return Arrays.stream(storedMessages)
                    .map(this::toMessage)
                    .filter(Objects::nonNull)
                    .toList();
        } catch (JacksonException e) {
            // Redis 里的数据损坏（例如被手工改错），当成没有记忆处理，
            // 不要让一条坏缓存把整个对话永久卡死。
            log.warn("会话记忆反序列化失败，conversationId={}", conversationId, e);
            return List.of();
        }
    }

    /**
     * 覆盖保存某个会话的全部消息。
     * MessageWindowChatMemory 先取出旧消息、裁剪到窗口大小，再把完整列表传进来，
     * 所以这里直接整体覆盖即可；每次写入同时刷新 TTL。
     */
    @Override
    public void saveAll(String conversationId, List<Message> messages) {
        if (conversationId == null || conversationId.isBlank() || messages == null) {
            return;
        }
        List<StoredMessage> storedMessages = messages.stream()
                // 当前只处理纯文本消息；工具调用（TOOL）不在本项目的对话范围内
                .filter(this::isSupported)
                .map(message -> new StoredMessage(message.getMessageType().name(), message.getText()))
                .toList();
        String json = objectMapper.writeValueAsString(storedMessages);
        redisTemplate.opsForValue().set(messagesKey(conversationId), json, ttl);
    }

    /**
     * 删除会话：消息和归属关系一起删，避免留下“有归属没消息”的脏数据。
     */
    @Override
    public void deleteByConversationId(String conversationId) {
        if (conversationId.isBlank()) {
            return;
        }
        redisTemplate.delete(List.of(
                messagesKey(conversationId),
                RedisKeyConstants.AI_CONV_OWNER + conversationId));
    }

    private String messagesKey(String conversationId) {
        return RedisKeyConstants.AI_CONV_MESSAGES + conversationId;
    }

    /** 只有这三种消息能无损地还原成 Spring AI 的对象。 */
    private boolean isSupported(Message message) {
        if (message == null || message.getText() == null) {
            return false;
        }
        MessageType type = message.getMessageType();
        return type == MessageType.USER
                || type == MessageType.ASSISTANT
                || type == MessageType.SYSTEM;
    }

    /** 把 Redis 里读出的简单结构还原成 Spring AI 的 Message。 */
    private Message toMessage(StoredMessage storedMessage) {
        if (storedMessage == null || storedMessage.role() == null || storedMessage.text() == null) {
            return null;
        }
        return switch (storedMessage.role()) {
            case "USER" -> new UserMessage(storedMessage.text());
            case "ASSISTANT" -> new AssistantMessage(storedMessage.text());
            case "SYSTEM" -> new SystemMessage(storedMessage.text());
            // 未知角色（例如旧版本写入的 TOOL）直接忽略
            default -> null;
        };
    }

    /**
     * Redis 里存的消息结构。
     * 不直接序列化 Spring AI 的 Message，是因为接口/实现细节可能随版本变化，
     * 用这个简单结构存储更稳定，Redis 里的 JSON 也更直观。
     */
    private record StoredMessage(String role, String text) {
    }
}
