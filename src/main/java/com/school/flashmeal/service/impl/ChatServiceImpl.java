package com.school.flashmeal.service.impl;

import com.school.flashmeal.agent.handlers.ChatHandler;
import com.school.flashmeal.agent.memory.ConversationOwnerStore;
import com.school.flashmeal.common.UnauthorizedException;
import com.school.flashmeal.context.BaseContext;
import com.school.flashmeal.dto.chat.ChatDTO;
import com.school.flashmeal.service.ChatService;
import com.school.flashmeal.vo.Chat.ChatVO;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.UUID;

@Service
public class ChatServiceImpl implements ChatService {

    @Autowired
    private ChatHandler chatHandler;

    @Autowired
    private ConversationOwnerStore conversationOwnerStore;

    @Override
    public ChatVO chat(ChatDTO chatDTO) {
        // 当前登录用户由 JwtInterceptor 放进 BaseContext
        Integer userId = BaseContext.getCurrentUserId();
        if (userId == null) {
            throw new UnauthorizedException("未登录");
        }

        if (chatDTO.getId() == null || chatDTO.getId().isBlank()) {
            // 没有会话 id 才生成；同时记录“这个会话属于谁”
            chatDTO.setId(UUID.randomUUID().toString());
            conversationOwnerStore.bindOwner(chatDTO.getId(), userId);
        } else {
            // 已有 id 表示继续同一轮对话，先确认是本人
            conversationOwnerStore.verifyOwner(chatDTO.getId(), userId);
        }

        // handle 的返回值就是 AI 的回答；userId 会通过 ToolContext 传给下单工具
        String answer = chatHandler.handle(chatDTO.getId(), chatDTO.getMessage(), userId);

        ChatVO chatVO = new ChatVO();
        chatVO.setId(chatDTO.getId());
        chatVO.setAnswer(answer);
        return chatVO;
    }
}
