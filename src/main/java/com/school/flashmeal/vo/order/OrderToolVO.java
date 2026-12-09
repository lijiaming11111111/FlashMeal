package com.school.flashmeal.vo.order;

import com.school.flashmeal.enums.order.OrderStatus;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 给 AI 订单工具用的查询视图。
 *
 * 只暴露模型需要的信息，并额外带上菜品名称；
 * 不直接把 Order 实体交给模型，避免泄露内部字段。
 */
@Data
public class OrderToolVO {
    private Long id;

    private Long dishId;

    private String dishName;

    private BigDecimal amount;

    private OrderStatus status;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}
