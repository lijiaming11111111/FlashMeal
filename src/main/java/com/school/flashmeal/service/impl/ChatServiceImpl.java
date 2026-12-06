package com.school.flashmeal.service.impl;

import com.school.flashmeal.agent.handlers.ChatHandler;
import com.school.flashmeal.agent.prompt.PromptManager;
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
    private PromptManager promptManager;
    @Override
    public ChatVO chat(ChatDTO chatDTO) {
        // 没有会话 id 才生成，已有 id 表示继续同一轮对话
        if (chatDTO.getId() == null || chatDTO.getId().isBlank()){
            chatDTO.setId(UUID.randomUUID().toString());
        }
        // handle 的返回值就是 AI 的回答
        String answer = chatHandler.handle(chatDTO.getId(), chatDTO.getMessage());

        ChatVO chatVO = new ChatVO();
        chatVO.setId(chatDTO.getId());
        chatVO.setAnswer(answer);
        return chatVO;
    }
}
