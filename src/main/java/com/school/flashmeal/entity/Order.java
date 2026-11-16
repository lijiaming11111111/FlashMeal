package com.school.flashmeal.entity;

import com.school.flashmeal.enums.order.OrderStatus;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Date;

@Data
public class Order {
    private Long id;

    private Long userId;

    private Long dishId;

    private BigDecimal amount;

    private OrderStatus status;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}
