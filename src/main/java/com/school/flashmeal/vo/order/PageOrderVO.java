package com.school.flashmeal.vo.order;

import com.school.flashmeal.enums.order.OrderStatus;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
public class PageOrderVO {
    private Long id;

    private Long userId;

    private Long dishId;

    private BigDecimal amount;

    private OrderStatus status;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}
