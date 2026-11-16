package com.school.flashmeal.entity;

import com.school.flashmeal.enums.dish.DishStatus;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
public class Dish {
    private Integer id;

    private String name;

    private BigDecimal price;

    private Long stock;

    private String image;

    private String category;

    private String description;

    private DishStatus dishStatus;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}
