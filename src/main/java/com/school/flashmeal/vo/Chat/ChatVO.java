package com.school.flashmeal.vo.Chat;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Data
public class ChatVO {
    @Schema(description = "会话ID")
    private String id;

    @Schema(description = "回答内容")
    private String answer;
//
//    @Schema(description = "回答类型")
//    private AgentType type;
}
