package com.school.flashmeal.agent.handlers;

import com.school.flashmeal.agent.prompt.PromptManager;
import com.school.flashmeal.agent.tools.DishTools;
import com.school.flashmeal.agent.tools.OrderLifecycleTools;
import com.school.flashmeal.agent.tools.OrderTools;
import com.school.flashmeal.common.UnauthorizedException;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.stereotype.Component;

import java.util.Map;

@Component
public class ChatHandler {

    private final ChatClient chatClient;
    private final PromptManager promptManager;
    private final DishTools dishTools;
    private final OrderTools orderTools;
    private final OrderLifecycleTools orderLifecycleTools;

    public ChatHandler(ChatClient chatClient,
                       PromptManager promptManager,
                       DishTools dishTools,
                       OrderTools orderTools,
                       OrderLifecycleTools orderLifecycleTools) {
        this.chatClient = chatClient;
        this.promptManager = promptManager;
        this.dishTools = dishTools;
        this.orderTools = orderTools;
        this.orderLifecycleTools = orderLifecycleTools;
    }

    /**
     * 处理一轮对话。
     *
     * @param id      会话 ID，用于把多轮消息串到同一条记忆里
     * @param message 用户本轮输入
     * @param userId  当前登录用户，放进 ToolContext 供下单工具使用
     * @return 模型最终回答
     */
    public String handle(String id, String message, Integer userId) {
        if (userId == null) {
            throw new UnauthorizedException("未登录");
        }

        var callResponse = chatClient.prompt()
                .system(promptManager.renderSystemPrompt())
                .user(message)
                // 把菜品查询、下单和订单管理工具都注册给本次请求
                .tools(dishTools, orderTools, orderLifecycleTools)
                // 模型看不到这个 Map，工具里通过 ToolContext 读取，防止伪造 userId
                // ToolContext 是 Spring AI 提供的一个**"模型看不见的侧信道"**
                // conversationId 用于定位当前会话的待确认订单
                .toolContext(Map.of(
                        "userId", userId,
                        "conversationId", id))
                .advisors(a -> a
                        .param(ChatMemory.CONVERSATION_ID, id)
                        .param("operationType", "agent/chat"))
                .call();

        return callResponse.content();
    }
}
