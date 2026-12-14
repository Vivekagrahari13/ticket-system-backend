# Ticket Creation Guide

This document describes the ticket creation behavior implemented in the Help Desk application.

## Creating a ticket

An authenticated user creates a ticket by submitting the ticket creation request to the application's ticket API.

A ticket contains:

- Title
- Description
- Priority
- Owner
- Status

The title and description are trimmed before they are saved.

## Initial ticket status

- Every newly created ticket starts with the `OPEN` status.
- The authenticated user becomes the ticket owner.
- The application creates an initial status-history entry from no previous status to `OPEN`.

## Idempotency

The ticket creation operation supports an optional idempotency key.

- The key is trimmed.
- A supplied key must contain between 1 and 100 characters.
- The key is associated with the authenticated user.
- Repeating the same request with the same key returns the previously created ticket.
- Reusing the same key with a different request payload is rejected.
- Concurrent requests using the same key are protected by a database uniqueness check.

## Editing a ticket

- The ticket owner or an administrator can edit a ticket if its status is editable.
- Closed and withdrawn tickets cannot be edited.
- The title and description are trimmed before saving.

## Information not specified here

This document does not list the allowed priority values, title/description validation limits, or the full request JSON schema. Consult the application's API validation and DTO definitions for those details.
