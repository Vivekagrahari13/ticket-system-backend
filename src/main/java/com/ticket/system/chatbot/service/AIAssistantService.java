package com.ticket.system.chatbot.service;

import com.ticket.system.chatbot.tools.TicketReadTools;
import com.ticket.system.security.CustomUserDetails;
import com.ticket.system.ticket.service.TicketService;

import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;

@Slf4j
@Service
public class AIAssistantService {

    private final ChatClient chatClient;
    private final TicketService ticketService;

    public AIAssistantService(
            @Qualifier("geminiChatClient") ChatClient chatClient,
            TicketService ticketService) {

        this.chatClient = chatClient;
        this.ticketService = ticketService;
    }

    public String chat(String message, CustomUserDetails me) {
        long start = System.currentTimeMillis();
        log.info("AI chat request from user {} (role={}, messageLength={})",
                me.getId(), me.getRole(), message == null ? 0 : message.length());
        // User content may contain personal data, so it is DEBUG only
        log.debug("AI chat message from user {}: {}", me.getId(), message);

        TicketReadTools ticketReadTools = new TicketReadTools(ticketService, me);

        try {
            String response = chatClient.prompt()
                    .system("""
                        You are an AI assistant for a Ticket Management System.

                        Authenticated user information:
                        Email: %s
                        Role: %s

                        Instructions:
                        1. Answer general questions directly.
                        2. For questions about the user's identity, use the
                           authenticated user information above.
                        3. Use ticket tools only when the user asks about tickets.
                        4. Never call a ticket tool when it is not relevant.
                        5. Never invent ticket or user information.
                        6. Only access information belonging to this user.
                        """.formatted(
                            me.getUsername(),
                            me.getRole()
                    ))
                    .user(message)
                    .tools(ticketReadTools)
                    .call()
                    .content();

            log.info("AI chat completed for user {} in {} ms (responseLength={})",
                    me.getId(), System.currentTimeMillis() - start,
                    response == null ? 0 : response.length());
            log.debug("AI chat response for user {}: {}", me.getId(), response);
            return response;
        } catch (RuntimeException e) {
            log.error("AI chat failed for user {} after {} ms",
                    me.getId(), System.currentTimeMillis() - start, e);
            throw e;
        }
    }
}