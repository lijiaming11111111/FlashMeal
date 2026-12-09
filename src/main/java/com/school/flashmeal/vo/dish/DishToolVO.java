package com.school.flashmeal.vo.dish;

import lombok.Data;

import java.math.BigDecimal;

/**
 * 给 AI 工具用的菜品视图。
 *
 * 为什么不直接返回 Dish 实体？
 * 1. 实体会把 createTime、updateTime、dishStatus 等内部字段一起塞给模型，浪费 token；
 * 2. 工具返回值是模型能看到的“公开契约”，字段应该由我们显式决定；
 * 3. 以后实体加字段，不会悄悄改变模型看到的内容。
 */
@Data
public class DishToolVO {
    private Integer id;

    private String name;

    private BigDecimal price;

    private Long stock;

    private String category;

    private String description;
}
