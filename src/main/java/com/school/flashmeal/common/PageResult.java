package com.school.flashmeal.common;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.lang.annotation.Annotation;
import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class PageResult<T> implements Serializable {
   @Schema(description = "总记录数")
   private int total;

    @Schema(description = "返回数据列表")
    private List<T> records;
}
