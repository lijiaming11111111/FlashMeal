package com.school.flashmeal.dto.chat;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class ChatDTO {
    @Schema(description = "会话ID")
    private String id;

    @Schema(description = "内容")
    @NotNull(message = "内容不能为空")
    private String message;
}
