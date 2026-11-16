package com.school.flashmeal.enums.order;

import com.baomidou.mybatisplus.annotation.EnumValue;
import com.fasterxml.jackson.annotation.JsonValue;
import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public enum OrderStatus {
    UNPAID(0,"未支付"),

    PAID(1,"已支付"),

    CANCEL(2,"已取消");

    @JsonValue
    @EnumValue
    private final Integer code;

    private final String desc;
}
