package com.ticket.system.ticket.service;

import com.ticket.system.common.exception.BadRequestException;
import com.ticket.system.common.exception.ConflictException;
import com.ticket.system.common.exception.ForbiddenException;
import com.ticket.system.common.exception.NotFoundException;
import com.ticket.system.common.exception.UnauthorizedException;
import com.ticket.system.security.CustomUserDetails;
import com.ticket.system.ticket.dto.*;
import com.ticket.system.ticket.entity.IdempotencyRecord;
import com.ticket.system.ticket.entity.Ticket;
import com.ticket.system.ticket.entity.TicketStatusHistory;
import com.ticket.system.ticket.enums.TicketStatus;
import com.ticket.system.ticket.repository.IdempotencyRepository;
import com.ticket.system.ticket.repository.TicketRepository;
import com.ticket.system.ticket.repository.TicketStatusHistoryRepository;
import com.ticket.system.user.entity.User;
import com.ticket.system.user.enums.Role;
import com.ticket.system.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDateTime;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;

@Slf4j
@Service
@RequiredArgsConstructor
public class TicketService {

    private final TicketRepository ticketRepository;
    private final UserRepository userRepository;
    private final TicketStatusHistoryRepository historyRepository;
    private final IdempotencyRepository idempotencyRepository;

    @Transactional
    public TicketResponse create(CreateTicketRequest request, String idempotencyKey, CustomUserDetails me) {
        log.debug("Create ticket requested by user {} (idempotencyKey present: {})",
                me.getId(), idempotencyKey != null);

        String key = cleanKey(idempotencyKey, me);
        String hash = hashOf(request);

        if (key != null) {
            Optional<IdempotencyRecord> seen = idempotencyRepository.findByUserIdAndIdemKey(me.getId(), key);
            if (seen.isPresent()) {
                if (!seen.get().getRequestHash().equals(hash)) {
                    log.warn("Idempotency-Key {} reused by user {} with a different payload (original ticket {})",
                            key, me.getId(), seen.get().getTicketId());
                    throw new BadRequestException("This Idempotency-Key was already used with a different request");
                }
                log.info("Idempotent replay of key {} by user {}: returning ticket {}",
                        key, me.getId(), seen.get().getTicketId());
                return TicketResponse.from(findTicket(seen.get().getTicketId()));
            }
            log.debug("Idempotency-Key {} not seen before for user {}", key, me.getId());
        }

        User owner = userRepository.findById(me.getId())
                .orElseThrow(() -> {
                    log.warn("Create ticket failed: authenticated user {} no longer exists", me.getId());
                    return new UnauthorizedException("User no longer exists");
                });

        Ticket ticket = new Ticket();
        ticket.setTitle(request.title().trim());
        ticket.setDescription(request.description().trim());
        ticket.setPriority(request.priority());
        ticket.setStatus(TicketStatus.OPEN);
        ticket.setOwner(owner);

        Ticket saved = ticketRepository.save(ticket);
        historyRepository.save(TicketStatusHistory.of(saved, null, TicketStatus.OPEN, owner, null));

        if (key != null) {
            try {
                // flush now, so the unique constraint is checked here and not at commit time
                idempotencyRepository.saveAndFlush(IdempotencyRecord.of(me.getId(), key, hash, saved.getId()));
            } catch (DataIntegrityViolationException e) {
                // another request with the same key won the race; this transaction rolls back
                log.warn("Idempotency race for key {} by user {}: concurrent request won, rolling back ticket {}",
                        key, me.getId(), saved.getId());
                throw new ConflictException("A request with this Idempotency-Key is already being processed. Retry in a moment.");
            }
        }
        log.info("Ticket {} created by user {} (priority={})", saved.getId(), me.getId(), saved.getPriority());
        return TicketResponse.from(saved);
    }

    private String cleanKey(String key, CustomUserDetails me) {
        if (key == null) return null;
        String k = key.trim();
        if (k.isEmpty() || k.length() > 100) {
            log.warn("Invalid Idempotency-Key from user {}: length={}", me.getId(), k.length());
            throw new BadRequestException("Idempotency-Key must be 1 to 100 characters");
        }
        return k;
    }

    private String hashOf(CreateTicketRequest r) {
        String text = r.title().trim() + "\n" + r.description().trim() + "\n" + r.priority();
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            log.error("SHA-256 algorithm not available", e);
            throw new IllegalStateException(e);
        }
    }

    // Everyone, admins included, sees only the tickets they raised themselves
    @Transactional(readOnly = true)
    public Page<TicketResponse> listMine(TicketStatus status, Pageable pageable, CustomUserDetails me) {
        log.debug("Listing own tickets for user {} (status={}, page={}, size={})",
                me.getId(), status, pageable.getPageNumber(), pageable.getPageSize());
        Page<Ticket> page = (status == null)
                ? ticketRepository.findByOwnerId(me.getId(), pageable)
                : ticketRepository.findByOwnerIdAndStatus(me.getId(), status, pageable);
        log.debug("Found {} tickets for user {} (total={})",
                page.getNumberOfElements(), me.getId(), page.getTotalElements());
        return page.map(TicketResponse::from);
    }

    // Admin only: every ticket from every user
    @Transactional(readOnly = true)
    public Page<TicketResponse> listAll(TicketStatus status, Pageable pageable, CustomUserDetails me) {
        requireAdmin(me, "Only admins can list all tickets");
        log.debug("Admin {} listing all tickets (status={}, page={}, size={})",
                me.getId(), status, pageable.getPageNumber(), pageable.getPageSize());
        Page<Ticket> page = (status == null)
                ? ticketRepository.findAll(pageable)
                : ticketRepository.findByStatus(status, pageable);
        log.debug("Admin {} list returned {} tickets (total={})",
                me.getId(), page.getNumberOfElements(), page.getTotalElements());
        return page.map(TicketResponse::from);
    }

    // 404 if missing, 403 if the ticket is not theirs and they are not an admin
    @Transactional(readOnly = true)
    public TicketResponse get(Long id, CustomUserDetails me) {
        Ticket ticket = findTicket(id);
        if (!isAdmin(me) && !ticket.getOwner().getId().equals(me.getId())) {
            log.warn("User {} denied access to view ticket {}", me.getId(), id);
            throw new ForbiddenException("You can't view this ticket");
        }
        log.debug("Ticket {} fetched by user {}", id, me.getId());
        return TicketResponse.from(ticket);
    }

    // Admin only. Order of checks: 403, then 400 (bad request), then 404, then 409.
    @Transactional
    public TicketResponse updateStatus(Long id, UpdateStatusRequest request, CustomUserDetails me) {
        requireAdmin(me, "Only admins can change a ticket's status");

        TicketStatus next = request.status();
        if (!next.canBeSetByAdmin()) {
            log.warn("Admin {} tried to set ticket {} to disallowed status {}", me.getId(), id, next);
            throw new BadRequestException("Status can only be changed to IN_PROGRESS or CLOSED");
        }
        String note = request.resolutionNote() == null ? "" : request.resolutionNote().trim();
        if (next == TicketStatus.CLOSED && note.isEmpty()) {
            log.warn("Admin {} tried to close ticket {} without a resolution note", me.getId(), id);
            throw new BadRequestException("A resolution note is required when closing a ticket");
        }

        Ticket ticket = findTicket(id);
        TicketStatus current = ticket.getStatus();
        if (!current.canMoveTo(next)) {
            log.warn("Invalid transition for ticket {}: {} -> {} (admin {})", id, current, next, me.getId());
            throw new ConflictException("Cannot move a ticket from " + current + " to " + next);
        }

        ticket.setStatus(next);
        if (next == TicketStatus.CLOSED) {
            ticket.setResolutionNote(note);
            ticket.setClosedAt(LocalDateTime.now());
        }
        historyRepository.save(TicketStatusHistory.of(ticket, current, next,
                userRepository.getReferenceById(me.getId()),
                next == TicketStatus.CLOSED ? note : null));
        log.info("Ticket {} status changed from {} to {} by admin {}", id, current, next, me.getId());
        return TicketResponse.from(ticketRepository.save(ticket));
    }

    private Ticket findTicket(Long id) {
        return ticketRepository.findById(id)
                .orElseThrow(() -> {
                    log.debug("Ticket {} not found", id);
                    return new NotFoundException("Ticket not found");
                });
    }

    private boolean isAdmin(CustomUserDetails me) {
        return me.getRole() == Role.ADMIN;
    }

    private void requireAdmin(CustomUserDetails me, String message) {
        if (!isAdmin(me)) {
            log.warn("Non-admin user {} attempted an admin-only action: {}", me.getId(), message);
            throw new ForbiddenException(message);
        }
    }

    // Owner or admin, and only while the ticket is not closed or withdrawn
    @Transactional
    public TicketResponse update(Long id, UpdateTicketRequest request, CustomUserDetails me) {
        Ticket ticket = findTicket(id);

        if (!isAdmin(me) && !ticket.getOwner().getId().equals(me.getId())) {
            log.warn("User {} denied permission to edit ticket {}", me.getId(), id);
            throw new ForbiddenException("You can't edit this ticket");
        }
        if (!ticket.getStatus().isEditable()) {
            log.warn("User {} tried to edit ticket {} in non-editable status {}",
                    me.getId(), id, ticket.getStatus());
            throw new ConflictException("A closed or withdrawn ticket can't be edited");
        }

        ticket.setTitle(request.title().trim());
        ticket.setDescription(request.description().trim());
        ticket.setPriority(request.priority());
        log.info("Ticket {} edited by user {}", id, me.getId());
        return TicketResponse.from(ticketRepository.save(ticket));
    }

    // Owner only, and only while the ticket is still open
    @Transactional
    public TicketResponse withdraw(Long id, CustomUserDetails me) {
        Ticket ticket = findTicket(id);

        if (!ticket.getOwner().getId().equals(me.getId())) {
            log.warn("User {} denied permission to withdraw ticket {} (not the owner)", me.getId(), id);
            throw new ForbiddenException("Only the ticket owner can withdraw a ticket");
        }
        if (!ticket.getStatus().canMoveTo(TicketStatus.WITHDRAWN)) {
            log.warn("User {} tried to withdraw ticket {} in status {}", me.getId(), id, ticket.getStatus());
            throw new ConflictException("Only an open ticket can be withdrawn");
        }

        TicketStatus current = ticket.getStatus();
        ticket.setStatus(TicketStatus.WITHDRAWN);
        ticket.setWithdrawnAt(LocalDateTime.now());
        historyRepository.save(TicketStatusHistory.of(ticket, current, TicketStatus.WITHDRAWN,
                userRepository.getReferenceById(me.getId()), null));
        log.info("Ticket {} withdrawn by owner {}", id, me.getId());
        return TicketResponse.from(ticketRepository.save(ticket));
    }

    @Transactional(readOnly = true)
    public List<TicketHistoryResponse> history(Long id, CustomUserDetails me) {
        Ticket ticket = findTicket(id);
        if (!isAdmin(me) && !ticket.getOwner().getId().equals(me.getId())) {
            log.warn("User {} denied access to history of ticket {}", me.getId(), id);
            throw new ForbiddenException("You can't view this ticket's history");
        }
        List<TicketHistoryResponse> result =
                historyRepository.findByTicketIdOrderByCreatedAtAscIdAsc(id).stream()
                        .map(TicketHistoryResponse::from)
                        .toList();
        log.debug("History for ticket {} fetched by user {} ({} entries)", id, me.getId(), result.size());
        return result;
    }

    // Owner only, even for admins. Used by the AI assistant tools, which must never reach other users' tickets.
    @Transactional(readOnly = true)
    public TicketResponse getOwn(Long id, CustomUserDetails me) {
        Ticket ticket = findTicket(id);
        if (!ticket.getOwner().getId().equals(me.getId())) {
            log.warn("User {} denied access to non-owned ticket {} through the assistant", me.getId(), id);
            throw new ForbiddenException("You can't view this ticket");
        }
        log.info("Ticket {} fetched (owner-only) by user {}", id, me.getId());
        return TicketResponse.from(ticket);
    }
}