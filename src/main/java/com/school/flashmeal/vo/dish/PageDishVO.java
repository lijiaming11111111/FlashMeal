package com.school.flashmeal.vo.dish;

import com.school.flashmeal.enums.dish.DishStatus;
import lombok.Data;

import java.math.BigDecimal;

@Data
public class PageDishVO {
    private Integer id;

    private String name;

    private BigDecimal price;

    private String image;

    private String category;

    private String description;

    private DishStatus dishStatus;
}
