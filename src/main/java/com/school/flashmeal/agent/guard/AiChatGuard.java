package com.school.flashmeal.agent.guard;

import com.school.flashmeal.common.BusinessException;
import com.school.flashmeal.common.RedisKeyConstants;
import com.school.flashmeal.common.UnauthorizedException;
import com.school.flashmeal.config.AiProperties;
import com.school.flashmeal.dto.chat.ChatDTO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * AI 对话入口护栏。
 *
 * 在真正调用模型之前做三件事：
 * 1. 身份检查：没有 userId 不允许调用（正常情况下拦截器已经保证，这里再兜一层）；
 * 2. 输入检查：空消息、超长消息、超长会话 ID 直接拒绝，避免浪费 token 和污染 Redis key；
 * 3. 限流：按 userId 每分钟计数，超过 flashmeal.ai.rate-limit-per-minute 就拒绝。
 *
 * 限流用 Redis INCR + EXPIRE 的 Lua 脚本完成，保证“第一次计数”和“设置过期时间”原子执行。
 * key 里带分钟编号，过期的旧 key 由 TTL 自动清理，不需要额外扫描。
 */
@Slf4j
@Component
public class AiChatGuard {

    private static final DefaultRedisScript<Long> RATE_LIMIT_SCRIPT =
            new DefaultRedisScript<>("""
                    local current = redis.call('INCR', KEYS[1])
                    if current == 1 then
                        redis.call('EXPIRE', KEYS[1], ARGV[1])
                    end
                    return current
                    """, Long.class);

    /** 会话 ID 最大长度，防止有人用超长字符串把 Redis key 撑大。 */
    private static final int MAX_CONVERSATION_ID_LENGTH = 64;

    private final StringRedisTemplate redisTemplate;
    private final int maxMessageLength;
    private final int rateLimitPerMinute;

    public AiChatGuard(StringRedisTemplate redisTemplate, AiProperties aiProperties) {
        this.redisTemplate = redisTemplate;
        this.maxMessageLength = aiProperties.maxMessageLength();
        this.rateLimitPerMinute = aiProperties.rateLimitPerMinute();
        // 启动时打印一次，方便确认改完配置后应用真的重启并加载了新值
        log.info("AI 护栏已加载: rateLimitPerMinute={}, maxMessageLength={}",
                this.rateLimitPerMinute, this.maxMessageLength);
    }

    public void check(Integer userId, ChatDTO chatDTO) {
        if (userId == null) {
            throw new UnauthorizedException("未登录");
        }

        validateMessage(chatDTO.getMessage());
        validateConversationId(chatDTO.getId());
        checkRateLimit(userId);
    }

    private void validateMessage(String message) {
        if (message == null || message.isBlank()) {
            throw new BusinessException("消息不能为空");
        }
        if (message.length() > maxMessageLength) {
            throw new BusinessException(
                    "消息过长，请控制在 " + maxMessageLength + " 字以内");
        }
    }

    private void validateConversationId(String conversationId) {
        if (conversationId != null
                && conversationId.length() > MAX_CONVERSATION_ID_LENGTH) {
            throw new BusinessException("会话 ID 不合法");
        }
    }

    private void checkRateLimit(Integer userId) {
        if (rateLimitPerMinute <= 0) {
            return;
        }

        String key = RedisKeyConstants.AI_RATE_LIMIT
                + userId + ":" + (System.currentTimeMillis() / 60_000);

        try {
            Long count = redisTemplate.execute(
                    RATE_LIMIT_SCRIPT, List.of(key), "90");
            if (count != null && count > rateLimitPerMinute) {
                log.warn("AI 限流触发: userId={}, limit={}, count={}",
                        userId, rateLimitPerMinute, count);
                throw new BusinessException("请求过于频繁，请稍后再试");
            }
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            // Redis 故障时放行本次请求：
            // 限流是保护措施，不应该在 Redis 抖动时把整个聊天入口直接打死。
            // 如果 Redis 真挂了，后续的会话记忆/订单预览也会暴露问题并有自己的日志。
            log.warn("AI 限流检查失败，放行本次请求: userId={}", userId, e);
        }
    }
}
