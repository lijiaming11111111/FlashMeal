package com.school.flashmeal.controller;

import com.school.flashmeal.common.Result;
import com.school.flashmeal.dto.chat.ChatDTO;
import com.school.flashmeal.service.ChatService;
import com.school.flashmeal.vo.Chat.ChatVO;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/ai")
@Tag(name = "ai对话")
public class ChatController {

    @Autowired
    private ChatService chatService;

    @PostMapping("/chat")
    public Result<ChatVO> chat(@RequestBody @Valid ChatDTO chatDTO){
        return Result.success("对话成功",chatService.chat(chatDTO));
    }
}
