package com.ticket.system.chatbot.tools;

import com.ticket.system.chatbot.dto.TicketAiView;
import com.ticket.system.chatbot.dto.TicketListResult;
import com.ticket.system.security.CustomUserDetails;
import com.ticket.system.ticket.dto.TicketHistoryResponse;
import com.ticket.system.ticket.dto.TicketResponse;
import com.ticket.system.ticket.enums.TicketStatus;
import com.ticket.system.ticket.service.TicketService;

import com.ticket.system.user.enums.Role;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;

import java.util.List;

@Slf4j
public class TicketReadTools {

    private final TicketService ticketService;
    private final CustomUserDetails me;

    public TicketReadTools(TicketService ticketService, CustomUserDetails me) {
        this.ticketService = ticketService;
        this.me = me;
    }

    @Tool(description = """
        Get tickets belonging to the currently authenticated user, newest first.
        Call this tool with NO status to get tickets of every status.
        To filter, pass exactly one status: OPEN, IN_PROGRESS, CLOSED or WITHDRAWN.
        Returns at most 10 tickets plus the total number of matching tickets.
        If totalMatching is larger than returned, tell the user that only the newest tickets are shown.
        Do not use this tool to retrieve another user's tickets.
        """)
    public TicketListResult getMyTickets(@ToolParam(
            description = "Leave empty for all tickets. Otherwise one status: OPEN, IN_PROGRESS, CLOSED or WITHDRAWN",
            required = false) String status) {

        log.info("AI tool getMyTickets invoked for user {} (status={})", me.getId(), status);

        TicketStatus ticketStatus = null;

        if (status != null && !status.isBlank()) {
            try {
                ticketStatus = TicketStatus.valueOf(status.trim().toUpperCase());
            } catch (IllegalArgumentException ex) {
                log.warn("AI tool getMyTickets: model passed invalid status '{}' for user {}",
                        status, me.getId());
                throw new IllegalArgumentException("Invalid ticket status: " + status
                        + ". Valid statuses are OPEN, IN_PROGRESS, CLOSED and WITHDRAWN.");
            }
        }

        try {
            Page<TicketResponse> tickets;
            if (me.getRole() != Role.ADMIN) {
                tickets = ticketService.listMine(
                        ticketStatus,
                        PageRequest.of(0, 10, Sort.by(Sort.Direction.DESC, "createdAt")),
                        me);
            } else {
                tickets = ticketService.listAll(
                        ticketStatus,
                        PageRequest.of(0, 10, Sort.by(Sort.Direction.DESC, "createdAt")),
                        me);

            }

            List<TicketAiView> views = tickets.getContent()
                    .stream()
                    .map(TicketAiView::from)
                    .toList();

            log.info("AI tool getMyTickets returned {} tickets for user {} (totalMatching={})",
                    views.size(), me.getId(), tickets.getTotalElements());
            return new TicketListResult(tickets.getTotalElements(), views.size(), views);
        } catch (RuntimeException e) {
            log.error("AI tool getMyTickets failed for user {}", me.getId(), e);
            throw e;
        }
    }

    @Tool(description = """
            Get detailed information about one specific ticket.
            Works only for tickets belonging to the currently authenticated user.
            """)
    public TicketAiView getMyTicketDetails(
            @ToolParam(description = "The ticket ID") Long ticketId
    ) {
        log.info("AI tool getMyTicketDetails invoked for user {} (ticketId={})", me.getId(), ticketId);

        try {
            TicketResponse ticket = ticketService.getOwn(ticketId, me);   // owner-only, even for admins
            log.info("AI tool getMyTicketDetails returned ticket {} for user {}", ticketId, me.getId());
            return TicketAiView.from(ticket);
        } catch (RuntimeException e) {
            // Expected failures (not found / forbidden) are already logged in TicketService
            log.warn("AI tool getMyTicketDetails failed for user {} (ticketId={}): {}",
                    me.getId(), ticketId, e.getMessage());
            throw e;
        }
    }

    @Tool(description = """
            Get the status history of a ticket belonging to the currently
            authenticated user. Includes previous status, new status,
            notes and timestamps.
            """)
    public List<TicketHistoryResponse> getMyTicketHistory(
            @ToolParam(description = "The ticket ID") Long ticketId) {

        log.info("AI tool getMyTicketHistory invoked for user {} (ticketId={})", me.getId(), ticketId);

        try {
            ticketService.getOwn(ticketId, me);   // owner-only check first, even for admins
            List<TicketHistoryResponse> history = ticketService.history(ticketId, me);
            log.info("AI tool getMyTicketHistory returned {} entries for ticket {} (user {})",
                    history.size(), ticketId, me.getId());
            return history;
        } catch (RuntimeException e) {
            log.warn("AI tool getMyTicketHistory failed for user {} (ticketId={}): {}",
                    me.getId(), ticketId, e.getMessage());
            throw e;
        }
    }
}