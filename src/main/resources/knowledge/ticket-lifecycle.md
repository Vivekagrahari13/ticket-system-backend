# Ticket Lifecycle

This document describes the ticket statuses and lifecycle rules implemented in the Help Desk application.

## OPEN

- A newly created ticket starts with the `OPEN` status.
- A ticket owner can withdraw their ticket while it is `OPEN`.
- An open ticket can be edited while its status is editable.

## IN_PROGRESS

- An administrator can move an eligible ticket to `IN_PROGRESS`.
- The application validates whether the current status is allowed to transition to the requested status.

## CLOSED

- An administrator can move an eligible ticket to `CLOSED`.
- A resolution note is required when an administrator closes a ticket.
- The application records the closing timestamp.
- A closed ticket cannot be edited.

## WITHDRAWN

- Only the ticket owner can withdraw their ticket.
- A ticket can be withdrawn only while it is `OPEN`.
- The application records the withdrawal timestamp.
- A withdrawn ticket cannot be edited.

## Status history

- The application records ticket status changes in the ticket status history.
- A history entry records the previous status, new status, user who made the change, optional note, and creation timestamp.
- Ticket history is returned in chronological order.

## Important limitation

This document does not define service-level agreement (SLA) targets or exact resolution times. Do not infer or invent those values.