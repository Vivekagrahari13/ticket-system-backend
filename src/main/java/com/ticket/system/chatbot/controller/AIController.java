package com.ticket.system.chatbot.controller;


import com.ticket.system.auth.ratelimit.TokenBucketLimiter;
import com.ticket.system.chatbot.dto.ChatRequest;
import com.ticket.system.chatbot.service.AIAssistantService;
import com.ticket.system.chatbot.config.Constants;
import com.ticket.system.common.exception.TooManyRequestsException;
import com.ticket.system.security.CustomUserDetails;
import jakarta.validation.Valid;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/tickets/ai")
@Validated
public class AIController {

    private final AIAssistantService aiAssistantService;
    private final TokenBucketLimiter chatLimiter;
    private final ChatClient chatClient;

    public AIController(AIAssistantService aiAssistantService,
                        @Qualifier("chatLimiter") TokenBucketLimiter chatLimiter,
                        @Qualifier("geminiChatClient") ChatClient chatClient) {
        this.aiAssistantService = aiAssistantService;
        this.chatLimiter = chatLimiter;
        this.chatClient = chatClient;

    }

    @PostMapping("/chat")
    public String chat(@Valid @RequestBody ChatRequest request,
                       @AuthenticationPrincipal CustomUserDetails me) {
        var decision = chatLimiter.tryAcquire("user:" + me.getId());
        if (!decision.allowed()) {
            throw new TooManyRequestsException("Too many assistant requests. Please wait a moment.",
                    decision.retryAfterSeconds());
        }
        return aiAssistantService.chat(request.message(), me);
    }


    @GetMapping("/posts/new")
    public String newPost(
            @RequestParam(value = "topic",
                    defaultValue = "JDK Virtual Threads") String topic) {
        // A system message in LLMS is a special type of inout that provides high-level instrutions, context or behavioral
        // guidelines to the model before it processes user queries. Think of it as the "behind-the-scenes"
        // instructions that shape how the AI should respond.
        //
        //Use it as a guide or a restriction/constraint to the model's behavior.

        return chatClient.prompt()
                .system(Constants.BLOG_SYSTEM_PROMPT)
                .user("Write a blog post about: " + topic)
                .call()
                .content();
    }

}

