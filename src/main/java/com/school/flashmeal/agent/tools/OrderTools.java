package com.school.flashmeal.agent.tools;

import com.school.flashmeal.common.BusinessException;
import com.school.flashmeal.common.RedisKeyConstants;
import com.school.flashmeal.common.UnauthorizedException;
import com.school.flashmeal.config.AiProperties;
import com.school.flashmeal.enums.dish.DishStatus;
import com.school.flashmeal.enums.order.OrderStatus;
import com.school.flashmeal.mapper.DishMapper;
import com.school.flashmeal.service.DishService;
import com.school.flashmeal.vo.dish.DishToolVO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.List;

/**
 * 下单工具：两阶段确认。
 *
 * 【为什么需要两阶段？】
 * 模型可能误解用户意图，用户也可能中途改变主意。如果模型一调用工具就直接扣库存，
 * 一次误判就会产生真实订单。所以拆成：
 *
 *   1. prepare_order：只做查询和计算，返回预览，并把预览保存到服务端，不产生订单；
 *   2. confirm_order：用户明确确认后，读取并消费预览，真正扣库存、创建订单。
 *
 * 【为什么 confirm_order 不需要 token 参数？】
 * 会话记忆只保存用户消息和助手最终回答，不保存上一轮的工具返回值。
 * 如果把 token 放在工具结果里交给模型，用户下一轮说“确认”时，模型很可能已经看不到它。
 * 所以预览保存在 Redis，key 用 userId + conversationId 隔离，
 * confirm_order 直接从 ToolContext 取这两个值去读取，模型不需要记住任何 token。
 *
 * 【userId 从哪里来？】
 * 绝对不能从 @ToolParam 里取——模型可能被用户诱导传入别人的 userId。
 * ChatHandler 通过 .toolContext(...) 把当前登录用户和会话 ID 传进来，
 * 工具只读 ToolContext，这些值模型看不到也改不了。
 */
@Slf4j
@Component
public class OrderTools {

    /**
     * GET + DEL 放在同一段 Lua 里执行，Redis 保证脚本原子性。
     * 兼容 Redis 3.2；GETDEL 要 Redis 6.2 才有，不能直接用。
     */
    private static final DefaultRedisScript<String> CONSUME_PENDING_SCRIPT =
            new DefaultRedisScript<>("""
                    local value = redis.call('GET', KEYS[1])
                    if value then
                        redis.call('DEL', KEYS[1])
                    end
                    return value
                    """, String.class);

    private final DishMapper dishMapper;
    private final DishService dishService;
    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;
    /** 待确认订单的有效期，来自 flashmeal.ai.order-token-ttl-minutes。 */
    private final Duration pendingTtl;

    public OrderTools(DishMapper dishMapper,
                      DishService dishService,
                      StringRedisTemplate redisTemplate,
                      ObjectMapper objectMapper,
                      AiProperties aiProperties) {
        this.dishMapper = dishMapper;
        this.dishService = dishService;
        this.redisTemplate = redisTemplate;
        this.objectMapper = objectMapper;
        this.pendingTtl = Duration.ofMinutes(aiProperties.orderTokenTtlMinutes());
    }

    @Tool(
            name = "prepare_order",
            description = """
                    下单前必须先调用本工具，生成订单预览并保存到服务端。
                    用户明确要购买某个菜品时调用；dishId 必须来自 search_dishes 的返回结果。
                    本工具不会扣库存，也不会创建订单；库存以 confirm_order 的结果为准。
                    拿到结果后，必须先把菜品、单价、库存告诉用户，并明确询问“确认下单吗？”。
                    """
    )
    public PrepareOrderResult prepareOrder(
            @ToolParam(description = "菜品 id，必须来自 search_dishes 的返回结果")
            Integer dishId,
            ToolContext toolContext) {
        // 获取用户id以及AI回答id,并且不可变
        UserContext context = currentContext(toolContext);

        if (dishId == null || dishId <= 0) {
            return PrepareOrderResult.failure("菜品 id 不合法");
        }

        DishToolVO dish = dishMapper.getOnSaleDishById(
                dishId, DishStatus.GROUNDING.getCode());

        if (dish == null) {
            return PrepareOrderResult.failure("菜品不存在或已下架");
        }
        if (dish.getPrice() == null) {
            return PrepareOrderResult.failure("菜品价格异常，暂时无法下单");
        }
        if (dish.getStock() == null || dish.getStock() <= 0) {
            return PrepareOrderResult.failure("库存不足，暂时无法下单");
        }

        PreparedOrder preparedOrder = new PreparedOrder(
                dish.getId().longValue(), dish.getName(), dish.getPrice());

        try {
            String json = objectMapper.writeValueAsString(preparedOrder);
            // 同一用户同一会话只保留最近一次预览；用户改主意时直接覆盖
            redisTemplate.opsForValue()
                    .set(pendingKey(context), json, pendingTtl);
        } catch (Exception e) {
            log.error("工具 prepare_order 保存预览失败: userId={}, conversationId={}, dishId={}",
                    context.userId(), context.conversationId(), dishId, e);
            return PrepareOrderResult.failure("下单准备失败，请稍后再试");
        }

        log.info("工具 prepare_order 调用: userId={}, conversationId={}, dishId={}, stock={}, ttlSeconds={}",
                context.userId(), context.conversationId(), dishId,
                dish.getStock(), pendingTtl.toSeconds());

        return new PrepareOrderResult(
                true,
                "请向用户确认后再调用 confirm_order；库存以下单时为准",
                dish.getId(),
                dish.getName(),
                dish.getPrice(),
                dish.getStock(),
                pendingTtl.toSeconds());
    }

    @Tool(
            name = "confirm_order",
            description = """
                    用户明确确认下单后调用，真正扣减库存并创建订单。
                    不需要任何参数：服务端会读取 prepare_order 为当前用户和当前会话保存的订单预览，
                    一次性消费后执行下单。确认信息过期或已使用会失败，需要重新调用 prepare_order。
                    返回失败时如实告诉用户原因，不要反复调用 confirm_order。
                    """
    )
    public ConfirmOrderResult confirmOrder(ToolContext toolContext) {
        UserContext context = currentContext(toolContext);
        String key = pendingKey(context);

        // Lua 脚本原子 GET + DEL，防止同一个预览被并发确认两次
        String json;
        try {
            json = redisTemplate.execute(CONSUME_PENDING_SCRIPT, List.of(key));
        } catch (Exception e) {
            log.error("工具 confirm_order 读取预览失败: userId={}, conversationId={}",
                    context.userId(), context.conversationId(), e);
            return ConfirmOrderResult.failure("下单确认失败，请稍后再试");
        }

        if (json == null || json.isBlank()) {
            return ConfirmOrderResult.failure("没有待确认的订单，或确认信息已过期，请重新准备下单");
        }

        PreparedOrder preparedOrder;
        try {
            preparedOrder = objectMapper.readValue(json, PreparedOrder.class);
        } catch (Exception e) {
            log.warn("工具 confirm_order 解析预览失败: userId={}, conversationId={}",
                    context.userId(), context.conversationId(), e);
            return ConfirmOrderResult.failure("确认信息已失效，请重新准备下单");
        }
        if (preparedOrder == null
                || preparedOrder.dishId() == null
                || preparedOrder.price() == null) {
            log.warn("工具 confirm_order 预览字段不完整: userId={}, conversationId={}",
                    context.userId(), context.conversationId());
            return ConfirmOrderResult.failure("确认信息已失效，请重新准备下单");
        }

        // 确认前再检查一次：菜品可能在这几分钟内下架或改价
        DishToolVO current = dishMapper.getOnSaleDishById(
                preparedOrder.dishId().intValue(), DishStatus.GROUNDING.getCode());
        if (current == null) {
            return ConfirmOrderResult.failure("菜品已下架或不存在，请重新选择");
        }
        if (current.getPrice() == null
                || current.getPrice().compareTo(preparedOrder.price()) != 0) {
            return ConfirmOrderResult.failure("菜品价格已变化，请重新确认");
        }

        try {
            // 复用现有下单逻辑：分布式锁 + 原子扣库存 + 事务落订单
            Long orderId = dishService.orderDish(preparedOrder.dishId(), context.userId());
            log.info("工具 confirm_order 成功: userId={}, conversationId={}, dishId={}, orderId={}",
                    context.userId(), context.conversationId(),
                    preparedOrder.dishId(), orderId);

            return new ConfirmOrderResult(
                    true,
                    "下单成功，请尽快支付",
                    orderId,
                    preparedOrder.dishId().intValue(),
                    preparedOrder.dishName(),
                    preparedOrder.price(),
                    OrderStatus.UNPAID.getDesc());
        } catch (BusinessException e) {
            // 库存不足、系统超时等业务失败：转成模型能转述的结果，不抛堆栈
            log.info("工具 confirm_order 业务失败: userId={}, dishId={}, message={}",
                    context.userId(), preparedOrder.dishId(), e.getMessage());
            return ConfirmOrderResult.failure(e.getMessage());
        } catch (Exception e) {
            log.error("工具 confirm_order 异常: userId={}, dishId={}",
                    context.userId(), preparedOrder.dishId(), e);
            return ConfirmOrderResult.failure("下单失败，请稍后再试");
        }
    }

    /**
     * 只信任 ChatHandler 放进 ToolContext 的 userId 和 conversationId。
     */
    private UserContext currentContext(ToolContext toolContext) {
        if (toolContext == null) {
            throw new UnauthorizedException("未登录");
        }

        Object userIdValue = toolContext.getContext().get("userId");
        Integer userId;
        if (userIdValue instanceof Integer value) {
            userId = value;
        } else if (userIdValue instanceof Number number) {
            userId = number.intValue();
        } else {
            throw new UnauthorizedException("未登录");
        }

        Object conversationIdValue = toolContext.getContext().get("conversationId");
        if (!(conversationIdValue instanceof String conversationId)
                || conversationId.isBlank()) {
            throw new UnauthorizedException("会话信息缺失");
        }

        return new UserContext(userId, conversationId);
    }

    private String pendingKey(UserContext context) {
        return RedisKeyConstants.AI_ORDER_PENDING
                + context.userId() + ":" + context.conversationId();
    }
    /**
     * 从 ToolContext 取出的可信上下文，模型无法伪造。
     * 这是 Java 的 record（记录类），一行就定义了一个不可变的小数据载体。‘
     */
    private record UserContext(Integer userId, String conversationId) {
    }

    /**
     * 下单预览。success=false 时只有 message 有意义。
     */
    public record PrepareOrderResult(
            boolean success,
            String message,
            Integer dishId,
            String dishName,
            BigDecimal price,
            Long stock,
            Long expiresInSeconds) {

        static PrepareOrderResult failure(String message) {
            return new PrepareOrderResult(
                    false, message, null, null, null, null, null);
        }
    }

    /**
     * 下单结果。success=false 时只有 message 有意义。
     */
    public record ConfirmOrderResult(
            boolean success,
            String message,
            Long orderId,
            Integer dishId,
            String dishName,
            BigDecimal amount,
            String status) {
        // 失败时只有 message 有意义，其余全 null
        static ConfirmOrderResult failure(String message) {
            return new ConfirmOrderResult(
                    false, message, null, null, null, null, null);
        }
    }

    /**
     * 存进 Redis 的预览数据。只存服务端确认过的事实，不存模型传来的价格。
     */
    public record PreparedOrder(Long dishId, String dishName, BigDecimal price) {
    }
}
