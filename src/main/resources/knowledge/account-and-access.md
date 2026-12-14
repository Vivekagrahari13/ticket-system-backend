# Account Registration, Login and Access

This document describes the account and authentication behavior implemented in the Help Desk application.

## Registration

- A user registers with an email address and password.
- The email address is trimmed and converted to lowercase before it is saved.
- The application rejects an email address that is already registered.
- The password is encoded using the configured password encoder before storage.
- Newly registered accounts receive the `USER` role.

## Login

- A user logs in using an email address and password.
- The email address is trimmed and converted to lowercase before lookup.
- The application verifies the submitted password against the stored encoded password.
- On successful login, the application creates a JWT and sends it in an HTTP cookie.
- The cookie is configured as HttpOnly, uses the application's secure-cookie setting, has `SameSite=Lax`, and uses the root path.
- The cookie lifetime is based on the JWT expiration setting.

## Logout

- Logout sends an expired authentication cookie with the same cookie name and path, clearing the browser's cookie.

## Roles and permissions

The user entity stores a role. New registrations are assigned the `USER` role.

The ticket service contains administrator-only operations, including:

- Listing all tickets across users.
- Changing ticket status.

The ticket service also has owner-scoped operations. The AI assistant's ticket detail tool uses an owner-only check and must not retrieve another user's ticket, including when the authenticated user has an administrator role.

## Privacy and security

- Passwords are stored as encoded values, not as the submitted raw password.
- Authentication and authorization must be enforced by the backend.
- An AI prompt is not an authorization mechanism. Tool methods must continue to call backend services that enforce access rules.

## Information not specified here

This document does not identify the administrators, define password complexity rules, or describe every application-wide authorization rule.
