package com.ticket.system.chatbot.dto;

import java.util.List;

public record TicketListResult(long totalMatching, int returned, List<TicketAiView> tickets) {
}
