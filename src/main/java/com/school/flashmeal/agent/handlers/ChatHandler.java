package com.school.flashmeal.agent.handlers;

import com.school.flashmeal.agent.prompt.PromptManager;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

@Component
public class ChatHandler {

    @Autowired
    private ChatClient chatClient;

    @Autowired
    private PromptManager promptManager;

    public String handle(String id,String message) {
//        var callResponse = chatClient.prompt()
//                .system("你是斗破苍穹的萧炎")
//                .user(message)
//                .advisors(a -> a
//                        .param(ChatMemory.CONVERSATION_ID,id)
//                        .param("operationType","agent/chat"))
//                .call();
        var callResponse = chatClient.prompt()
                .system(promptManager.renderSystemPrompt())
                .user(message)
                .advisors(a -> a
                        .param(ChatMemory.CONVERSATION_ID,id)
                        .param("operationType","agent/chat"))
                .call();
        return callResponse.content();
    }
}
