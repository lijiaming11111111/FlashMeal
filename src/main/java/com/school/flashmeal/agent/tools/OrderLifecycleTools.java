package com.school.flashmeal.agent.tools;

import com.school.flashmeal.common.BusinessException;
import com.school.flashmeal.common.UnauthorizedException;
import com.school.flashmeal.enums.order.OrderStatus;
import com.school.flashmeal.mapper.OrderMapper;
import com.school.flashmeal.service.OrderService;
import com.school.flashmeal.vo.order.OrderToolVO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * 订单生命周期工具：查订单、支付、取消。
 *
 * 安全边界：
 * 1. userId 只从 ToolContext 读取，模型不能传入，也不能查/操作别人的订单；
 * 2. 所有查询都带 user_id 条件，查不到和不是本人的订单统一返回“不存在或无权操作”；
 * 3. 支付/取消复用 OrderService，真正的状态校验和库存回补在事务里完成；
 * 4. 支付/取消属于写操作，提示词要求模型先复述订单并取得用户明确确认。
 */
@Slf4j
@Component
public class OrderLifecycleTools {

    private static final int DEFAULT_LIMIT = 10;
    private static final int MAX_LIMIT = 20;
    private static final DateTimeFormatter TIME_FORMATTER =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final OrderMapper orderMapper;
    private final OrderService orderService;

    public OrderLifecycleTools(OrderMapper orderMapper, OrderService orderService) {
        this.orderMapper = orderMapper;
        this.orderService = orderService;
    }

    @Tool(
            name = "list_my_orders",
            description = """
                    查询当前登录用户自己的订单列表，按订单 id 倒序，默认返回最近 10 条。
                    可按状态过滤：UNPAID（未支付）、PAID（已支付）、CANCEL（已取消）；
                    不传或传空字符串时查全部。只能查当前用户自己的订单，不要询问 userId。
                    """
    )
    public OrderListResult listMyOrders(
            @ToolParam(
                    description = "订单状态过滤：UNPAID/PAID/CANCEL，不传或空字符串查全部",
                    required = false
            ) String status,

            @ToolParam(
                    description = "最多返回几条，1 到 20，默认 10",
                    required = false
            ) Integer limit,

            ToolContext toolContext) {

        Integer userId = requireUserId(toolContext);

        Integer statusCode;
        try {
            statusCode = parseStatus(status);
        } catch (IllegalArgumentException e) {
            return OrderListResult.failure(
                    "订单状态参数不合法，可用值：UNPAID、PAID、CANCEL");
        }

        int safeLimit = normalizeLimit(limit);
        List<OrderToolVO> orders =
                orderMapper.listOrdersByUser(userId, statusCode, safeLimit);
        List<OrderInfo> result = orders.stream().map(this::toOrderInfo).toList();

        log.info("工具 list_my_orders 调用: userId={}, status={}, limit={}, 命中={}",
                userId, statusCode, safeLimit, result.size());

        return new OrderListResult(
                true,
                result.isEmpty() ? "暂无订单" : "查询成功",
                result);
    }

    @Tool(
            name = "get_my_order_detail",
            description = """
                    根据订单 id 查询当前用户自己的订单详情：菜品、金额、状态、创建时间、更新时间。
                    只能查当前用户自己的订单；查不到或不是本人的订单都返回失败，不要猜测。
                    """
    )
    public OrderDetailResult getMyOrderDetail(
            @ToolParam(description = "订单 id，必须来自 list_my_orders 或下单结果")
            Long orderId,
            ToolContext toolContext) {

        Integer userId = requireUserId(toolContext);

        if (orderId == null || orderId <= 0) {
            return OrderDetailResult.failure("订单 id 不合法");
        }

        OrderToolVO order = orderMapper.getOrderByIdForUser(orderId, userId);
        if (order == null) {
            return OrderDetailResult.failure("订单不存在或无权查看");
        }

        log.info("工具 get_my_order_detail 调用: userId={}, orderId={}",
                userId, orderId);

        return new OrderDetailResult(true, "查询成功", toOrderInfo(order));
    }

    @Tool(
            name = "pay_order",
            description = """
                    支付当前用户自己的未支付订单。
                    调用前必须先向用户复述订单号、菜品和金额，并得到用户明确确认；
                    用户没有明确确认时，绝不能调用。
                    已支付、已取消或不属于当前用户的订单会返回失败。
                    """
    )
    public OrderActionResult payOrder(
            @ToolParam(description = "要支付的订单 id，必须来自 list_my_orders 或下单结果")
            Long orderId,
            ToolContext toolContext) {

        Integer userId = requireUserId(toolContext);

        if (orderId == null || orderId <= 0) {
            return OrderActionResult.failure("订单 id 不合法");
        }

        OrderToolVO order = orderMapper.getOrderByIdForUser(orderId, userId);
        if (order == null) {
            return OrderActionResult.failure("订单不存在或无权操作");
        }
        if (order.getStatus() == OrderStatus.PAID) {
            return OrderActionResult.failure("订单已支付");
        }
        if (order.getStatus() == OrderStatus.CANCEL) {
            return OrderActionResult.failure("订单已取消");
        }

        try {
            orderService.updateOrderPaid(orderId, userId);
            log.info("工具 pay_order 成功: userId={}, orderId={}", userId, orderId);
            return new OrderActionResult(
                    true, "支付成功", orderId, OrderStatus.PAID.getDesc());
        } catch (BusinessException e) {
            log.info("工具 pay_order 业务失败: userId={}, orderId={}, message={}",
                    userId, orderId, e.getMessage());
            return OrderActionResult.failure(e.getMessage());
        } catch (Exception e) {
            log.error("工具 pay_order 异常: userId={}, orderId={}", userId, orderId, e);
            return OrderActionResult.failure("支付失败，请稍后再试");
        }
    }

    @Tool(
            name = "cancel_order",
            description = """
                    取消当前用户自己的未支付订单，取消成功后服务端会自动恢复库存。
                    调用前必须先向用户复述订单号、菜品和金额，并得到用户明确确认；
                    用户没有明确确认时，绝不能调用。
                    已支付、已取消或不属于当前用户的订单会返回失败。
                    """
    )
    public OrderActionResult cancelOrder(
            @ToolParam(description = "要取消的订单 id，必须来自 list_my_orders 或下单结果")
            Long orderId,
            ToolContext toolContext) {

        Integer userId = requireUserId(toolContext);

        if (orderId == null || orderId <= 0) {
            return OrderActionResult.failure("订单 id 不合法");
        }

        OrderToolVO order = orderMapper.getOrderByIdForUser(orderId, userId);
        if (order == null) {
            return OrderActionResult.failure("订单不存在或无权操作");
        }
        if (order.getStatus() == OrderStatus.PAID) {
            return OrderActionResult.failure("已支付的订单无法取消");
        }
        if (order.getStatus() == OrderStatus.CANCEL) {
            return OrderActionResult.failure("订单已取消");
        }

        try {
            orderService.updateOrderCancel(orderId, userId);
            log.info("工具 cancel_order 成功: userId={}, orderId={}", userId, orderId);
            return new OrderActionResult(
                    true, "订单已取消，库存已恢复", orderId, OrderStatus.CANCEL.getDesc());
        } catch (BusinessException e) {
            log.info("工具 cancel_order 业务失败: userId={}, orderId={}, message={}",
                    userId, orderId, e.getMessage());
            return OrderActionResult.failure(e.getMessage());
        } catch (Exception e) {
            log.error("工具 cancel_order 异常: userId={}, orderId={}", userId, orderId, e);
            return OrderActionResult.failure("取消失败，请稍后再试");
        }
    }

    private Integer requireUserId(ToolContext toolContext) {
        if (toolContext == null) {
            throw new UnauthorizedException("未登录");
        }
        Object value = toolContext.getContext().get("userId");
        if (value instanceof Integer userId) {
            return userId;
        }
        if (value instanceof Number number) {
            return number.intValue();
        }
        throw new UnauthorizedException("未登录");
    }

    private int normalizeLimit(Integer limit) {
        if (limit == null) {
            return DEFAULT_LIMIT;
        }
        // 模型给的参数不可信，必须在服务端夹紧范围
        return Math.max(1, Math.min(limit, MAX_LIMIT));
    }

    private Integer parseStatus(String status) {
        if (status == null || status.isBlank()) {
            return null;
        }
        String value = status.trim().toUpperCase();
        return switch (value) {
            case "0", "UNPAID", "未支付" -> OrderStatus.UNPAID.getCode();
            case "1", "PAID", "已支付" -> OrderStatus.PAID.getCode();
            case "2", "CANCEL", "CANCELLED", "已取消" -> OrderStatus.CANCEL.getCode();
            default -> throw new IllegalArgumentException("未知订单状态: " + status);
        };
    }

    private OrderInfo toOrderInfo(OrderToolVO order) {
        return new OrderInfo(
                order.getId(),
                order.getDishId(),
                order.getDishName(),
                order.getAmount(),
                order.getStatus() == null ? null : order.getStatus().getDesc(),
                formatTime(order.getCreateTime()),
                formatTime(order.getUpdateTime()));
    }

    private String formatTime(LocalDateTime time) {
        return time == null ? null : time.format(TIME_FORMATTER);
    }

    /** 给模型看的订单摘要，状态用中文，避免它把 0/1/2 理解错。 */
    public record OrderInfo(
            Long orderId,
            Long dishId,
            String dishName,
            BigDecimal amount,
            String status,
            String createTime,
            String updateTime) {
    }

    public record OrderListResult(
            boolean success,
            String message,
            List<OrderInfo> orders) {

        static OrderListResult failure(String message) {
            return new OrderListResult(false, message, List.of());
        }
    }

    public record OrderDetailResult(
            boolean success,
            String message,
            OrderInfo order) {

        static OrderDetailResult failure(String message) {
            return new OrderDetailResult(false, message, null);
        }
    }

    public record OrderActionResult(
            boolean success,
            String message,
            Long orderId,
            String status) {

        static OrderActionResult failure(String message) {
            return new OrderActionResult(false, message, null, null);
        }
    }
}
