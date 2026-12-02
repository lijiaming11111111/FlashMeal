package com.school.flashmeal.service;

import com.school.flashmeal.dto.chat.ChatDTO;
import com.school.flashmeal.vo.Chat.ChatVO;
import org.springframework.stereotype.Service;


public interface ChatService {
    ChatVO chat(ChatDTO chatDTO);
}
