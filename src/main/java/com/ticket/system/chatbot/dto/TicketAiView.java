package com.ticket.system.chatbot.dto;

import com.ticket.system.ticket.dto.TicketResponse;
import com.ticket.system.ticket.enums.Priority;
import com.ticket.system.ticket.enums.TicketStatus;

import java.time.LocalDateTime;

public record TicketAiView(
        Long id,
        String title,
        String description,
        Priority priority,
        TicketStatus status,
        LocalDateTime createdAt,
        String resolutionNote,
        LocalDateTime closedAt,
        LocalDateTime withdrawnAt
) {
    public static TicketAiView from(TicketResponse ticket) {
        return new TicketAiView(
                ticket.id(),
                ticket.title(),
                ticket.description(),
                ticket.priority(),
                ticket.status(),
                ticket.createdAt(),
                ticket.resolutionNote(),
                ticket.closedAt(),
                ticket.withdrawnAt()
        );
    }
}
