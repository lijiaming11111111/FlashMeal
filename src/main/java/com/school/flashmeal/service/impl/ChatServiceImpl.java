package com.school.flashmeal.service.impl;

import com.school.flashmeal.agent.guard.AiChatGuard;
import com.school.flashmeal.agent.handlers.ChatHandler;
import com.school.flashmeal.agent.memory.ConversationOwnerStore;
import com.school.flashmeal.common.BusinessException;
import com.school.flashmeal.common.UnauthorizedException;
import com.school.flashmeal.context.BaseContext;
import com.school.flashmeal.dto.chat.ChatDTO;
import com.school.flashmeal.service.ChatService;
import com.school.flashmeal.vo.Chat.ChatVO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.UUID;

@Slf4j
@Service
public class ChatServiceImpl implements ChatService {

    @Autowired
    private ChatHandler chatHandler;

    @Autowired
    private ConversationOwnerStore conversationOwnerStore;

    @Autowired
    private AiChatGuard aiChatGuard;

    @Override
    public ChatVO chat(ChatDTO chatDTO) {
        // 当前登录用户由 JwtInterceptor 放进 BaseContext
        Integer userId = BaseContext.getCurrentUserId();
        if (userId == null) {
            throw new UnauthorizedException("未登录");
        }

        // 身份、消息长度、限流都在调用模型之前完成
        aiChatGuard.check(userId, chatDTO);

        if (chatDTO.getId() == null || chatDTO.getId().isBlank()) {
            // 没有会话 id 才生成；同时记录“这个会话属于谁”
            chatDTO.setId(UUID.randomUUID().toString());
            conversationOwnerStore.bindOwner(chatDTO.getId(), userId);
        } else {
            // 已有 id 表示继续同一轮对话，先确认是本人
            conversationOwnerStore.verifyOwner(chatDTO.getId(), userId);
        }

        long start = System.currentTimeMillis();
        String answer;
        try {
            // handle 的返回值就是 AI 的回答；userId 会通过 ToolContext 传给下单工具
            answer = chatHandler.handle(chatDTO.getId(), chatDTO.getMessage(), userId);
        } catch (BusinessException e) {
            // 业务失败（会话不存在、工具明确拒绝等）原样返回，不包装成“系统异常”
            log.info("AI 对话业务失败: userId={}, conversationId={}, elapsedMs={}, message={}",
                    userId, chatDTO.getId(), System.currentTimeMillis() - start, e.getMessage());
            throw e;
        } catch (Exception e) {
            // 模型超时、网络错误、Redis/序列化异常等：记录完整堆栈，对外只给友好提示
            log.error("AI 对话异常: userId={}, conversationId={}, elapsedMs={}",
                    userId, chatDTO.getId(), System.currentTimeMillis() - start, e);
            throw new BusinessException("AI 服务暂时不可用，请稍后再试");
        }

        if (answer == null || answer.isBlank()) {
            log.warn("AI 返回空内容: userId={}, conversationId={}, elapsedMs={}",
                    userId, chatDTO.getId(), System.currentTimeMillis() - start);
            throw new BusinessException("AI 没有返回有效内容，请稍后再试");
        }

        log.info("AI 对话完成: userId={}, conversationId={}, elapsedMs={}, answerLength={}",
                userId, chatDTO.getId(), System.currentTimeMillis() - start, answer.length());

        ChatVO chatVO = new ChatVO();
        chatVO.setId(chatDTO.getId());
        chatVO.setAnswer(answer);
        return chatVO;
    }
}
