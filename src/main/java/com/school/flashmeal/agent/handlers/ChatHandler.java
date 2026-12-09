package com.school.flashmeal.agent.handlers;

import com.school.flashmeal.agent.prompt.PromptManager;
import com.school.flashmeal.agent.tools.DishTools;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.stereotype.Component;

@Component
public class ChatHandler {

    private final ChatClient chatClient;
    private final PromptManager promptManager;
    private final DishTools dishTools;

    public ChatHandler(ChatClient chatClient,
                       PromptManager promptManager,
                       DishTools dishTools) {
        this.chatClient = chatClient;
        this.promptManager = promptManager;
        this.dishTools = dishTools;
    }

    /**
     * 处理一轮对话。
     *
     * @param id      会话 ID，用于把多轮消息串到同一条记忆里
     * @param message 用户本轮输入
     * @return 模型最终回答
     */
    public String handle(String id, String message) {
        var callResponse = chatClient.prompt()
                .system(promptManager.renderSystemPrompt())
                .user(message)
                // 把 DishTools 中所有 @Tool 方法注册给本次请求
                .tools(dishTools)
                .advisors(a -> a
                        .param(ChatMemory.CONVERSATION_ID, id)
                        .param("operationType", "agent/chat"))
                .call();

        return callResponse.content();
    }
}
