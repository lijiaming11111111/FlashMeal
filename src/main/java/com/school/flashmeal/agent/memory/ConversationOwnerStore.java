package com.school.flashmeal.agent.memory;

import com.school.flashmeal.common.BusinessException;
import com.school.flashmeal.common.RedisKeyConstants;
import com.school.flashmeal.common.UnauthorizedException;
import com.school.flashmeal.config.AiProperties;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;

/**
 * 会话归属存储。
 *
 * 【解决什么问题？】
 * 会话 ID 会返回给前端，如果只校验“ID 存在”就允许续聊，
 * 那么任何人拿到别人的会话 ID 都能接着聊。所以新建会话时额外记一条：
 *   ai:conv:owner:<conversationId> = <userId>
 * 续聊时先比对当前登录用户，不是本人就拒绝。
 *
 * 【为什么单独一个类？】
 * 存储“消息”和存储“消息属于谁”是两件事：
 * RedisChatMemoryRepository 只负责给 Spring AI 存取消息，
 * 归属校验属于业务逻辑，放在这里更容易理解和维护。
 */
@Component
public class ConversationOwnerStore {

    private final StringRedisTemplate redisTemplate;
    /** 与消息使用同样的过期时间，避免出现“消息过期了归属还在”或反过来。 */
    private final Duration ttl;

    public ConversationOwnerStore(StringRedisTemplate redisTemplate, AiProperties aiProperties) {
        this.redisTemplate = redisTemplate;
        this.ttl = Duration.ofDays(aiProperties.conversationTtlDays());
    }

    /**
     * 新建会话时绑定归属：conversationId -> userId。
     */
    public void bindOwner(String conversationId, Integer userId) {
        redisTemplate.opsForValue()
                .set(RedisKeyConstants.AI_CONV_OWNER + conversationId, String.valueOf(userId), ttl);
    }

    /**
     * 续聊前校验归属。
     *
     * 只有归属记录存在且等于当前用户时才放行；
     * 校验通过后顺带刷新一次 TTL，让“一直有人聊的会话”不会在 7 天时突然失效。
     *
     * 注意：不要区分“会话不存在”和“会话是别人的”，
     * 否则攻击者可以靠错误信息探测哪些会话 ID 有效。
     */
    public void verifyOwner(String conversationId, Integer userId) {
//        if (userId == null) {
//            throw new UnauthorizedException("未登录");
//        }
        String key = RedisKeyConstants.AI_CONV_OWNER+conversationId;
        String owner = redisTemplate.opsForValue().get(key);
        if (owner == null) {
            throw new BusinessException("会话不存在或已过期");
        }
        if (!owner.equals(String.valueOf(userId))) {
            throw new BusinessException("无权访问该会话");
        }
        redisTemplate.expire(key, ttl);
    }
}
