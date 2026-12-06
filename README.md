# HomeSeek – Increments 1, 2 and 3

- **Increment 1:** registration, login/logout, role-based dashboards (Tenant, Owner, Admin).
- **Increment 2:** user profile (view/edit), forgot/reset password (Gmail SMTP), change password, Row Level Security.
- **Increment 3:** listings with rooms, photos and amenities; admin verification; public search and filters; favorites; booking requests with owner approval; tenant-owner messaging; in-app and email notifications; admin user management. Full status per SRS requirement: `docs/Increment-3-Completion-Report.pdf`.

Stack: Spring Boot 3 (Java 17+) · React 18 (Vite) · Supabase PostgreSQL · Gmail SMTP.

**Database schema:** The backend keeps all application tables in the existing PostgreSQL `homeseek` schema. `application.yml` configures Flyway and Hibernate to use that schema; do not change it to `public` or run `supabase/rls.sql` without first reviewing its schema assumptions.

## Prerequisites
- JDK 17+, Maven 3.9+
- Node.js 18+ and npm
- A free Supabase project (https://supabase.com), used as the PostgreSQL database
- A Gmail account with 2-Step Verification, to send password reset emails

## Installation
```bash
cp .env.example .env                 # then fill it in (see below)
openssl rand -base64 48              # paste the output as JWT_SECRET
cd frontend && npm install
```

## Supabase configuration (database only)
1. **Create a project.** Remember the database password you set.
2. **Database connection.** Project Settings → Database → Connection string → *Session pooler* (port 5432). Put the host, user (`postgres.<ref>`) and password in `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`. Do not use the transaction pooler (port 6543): it breaks Flyway migrations.
3. **Start the backend once** (see Run). Flyway creates the tables (`users`, `revoked_tokens`, `password_reset_tokens`).
4. **Row Level Security.** The application uses the `homeseek` schema, which is not currently exposed through the Supabase REST API. The RLS script provides additional database-level restrictions if access is granted to other database roles. Review the schema and permissions before running it.

Supabase Auth is **not** used. Only the Supabase PostgreSQL database is.

## Gmail SMTP configuration (password reset emails)
1. Turn on 2-Step Verification for the Gmail account (Google Account → Security).
2. Create an App Password: Google Account → Security → 2-Step Verification → App passwords. Name it "HomeSeek". Google shows 16 letters.
3. Put the Gmail address in `MAIL_USERNAME` and the 16 letters **without spaces** in `MAIL_APP_PASSWORD` in `.env`.
4. Never commit `.env`. Without these two values the app still runs, and "Forgot password" answers that recovery is not set up.

Gmail sends from the account you log in with, and has daily sending limits (about 500 emails for a normal account): fine for a class project.

## Run
```bash
# Terminal 1 – API on http://localhost:8080
cd backend && mvn spring-boot:run

# Terminal 2 – UI on http://localhost:5173
cd frontend && npm run dev
```
The first Admin is created from `ADMIN_EMAIL` / `ADMIN_PASSWORD`. Admins cannot self-register.

Optional local database instead of Supabase: `docker compose up -d` and set `DB_URL=jdbc:postgresql://localhost:5432/homeseek`, `DB_USERNAME=homeseek`.

## Demo flow (Increment 3)
1. Register an **Owner**, open **My Listings → List a property**, fill the form with one room, submit. It is *Pending* and does not appear in public search. Open the listing's Edit page and upload a JPG/PNG photo.
2. Log in as the **Admin** (`ADMIN_EMAIL` / `ADMIN_PASSWORD` from `.env`), open **Verification Queue**, reject once (a reason is required), then approve after the owner edits. The owner is notified.
3. Without logging in, open **Listings**: search by name or address, filter by barangay, price, room type, amenities, availability; open the details page.
4. Register a **Tenant**: save the listing (Favorites), request a room with a move-in date, message the owner.
5. As the Owner: **Booking Requests → Approve**. The room's free slots drop by one and it becomes *Occupied* at zero; a second approval for a full room is refused. The tenant sees the new status and a notification (and an email when Gmail is configured).
6. As the Admin: **Users** → deactivate an account; that user can no longer log in.

## Demo flow (Increments 1 and 2)
1. Register a Tenant, log in, open **My Profile**, change the name and phone, save, reload: the change persists. Email and role are read-only.
2. Open **Change Password**: a wrong current password is rejected; a correct one replaces the password. Log out and confirm only the new password works.
3. Log out, click **Forgot password?**, enter the email, open the emailed link (valid 30 minutes), set a new password, log in with it. Open the same link again: it is rejected.
4. As a Tenant, `GET /api/admin/dashboard` returns 403, and `/api/profile` only ever returns the caller's own profile.

## API
| Method | Path | Access |
|---|---|---|
| POST | `/api/auth/register`, `/api/auth/login` | public |
| POST | `/api/auth/logout`, GET `/api/auth/me` | authenticated |
| GET/PUT | `/api/profile` | authenticated (own profile only; no id in the URL) |
| POST | `/api/password/change` | authenticated |
| POST | `/api/password/forgot`, `/api/password/reset` | public |
| GET | `/api/tenant/dashboard`, `/api/owner/dashboard`, `/api/admin/dashboard` | that role only |
| GET | `/api/listings` (filters: q, barangay, minPrice, maxPrice, roomType, amenities, availableOnly, sort, page, size), `/api/listings/{id}`, `/api/amenities`, `/api/photos/{name}` | public (approved listings only) |
| GET/POST/PUT/DELETE | `/api/owner/listings`, `/api/owner/listings/{id}/rooms[/{roomId}]`, `/api/owner/listings/{id}/photos[/{photoId}]` | OWNER, own listings only (DELETE on a listing archives it) |
| GET, PATCH | `/api/owner/bookings`, `/api/owner/bookings/{id}/approve`, `/decline` | OWNER, own listings only |
| GET, POST, PATCH | `/api/tenant/bookings`, `/api/tenant/bookings/{id}/cancel` | TENANT |
| GET, PUT, DELETE | `/api/tenant/favorites[/{listingId}]` | TENANT |
| GET, PATCH | `/api/admin/listings?status=`, `/api/admin/listings/{id}/approve`, `/reject` | ADMIN |
| GET, PATCH | `/api/admin/users?q=`, `/api/admin/users/{id}/active` | ADMIN |
| GET, POST | `/api/messages`, `/api/messages/{listingId}/{otherId}` | TENANT and OWNER (a tenant writes to the listing's owner; the owner replies to tenants who wrote first) |
| GET, PATCH | `/api/notifications`, `/unread-count`, `/{id}/read`, `/read-all` | any signed-in user, own notifications only |

## How password recovery works
1. `forgot` creates a random 256-bit token, stores only its SHA-256 hash in `password_reset_tokens`, and emails the link through Gmail SMTP. The answer is the same whether or not the email is registered, and the work runs in the background.
2. The link opens `/reset-password?token=…` (valid 30 minutes, SRS FR-010). The page removes the token from the address bar.
3. `reset` hashes the token, finds the row, marks it used in one atomic update (so it works once), then stores the new BCrypt hash in `users`. Any older link for the account is cancelled.
4. Changing or resetting a password raises the user's `token_version`, so every older login token stops working.
5. Asking again within 60 seconds sends no second email; a newer link replaces the older one.

## Increment 3 design notes
- **Database:** migration `V4__create_listing_booking_messaging_tables.sql` adds amenities, listings, rooms, listing_photos, listing_amenities, favorites, booking_requests, messages, notifications. Increments 1 and 2 tables are untouched. `supabase/rls.sql` has a separate Increment 3 section (RLS on, all API grants removed, no policies: these tables are reachable only through the backend).
- **Search:** `ListingService.search` builds one JPA Specification (status APPROVED, text, barangay, room subquery for price/type/availability, one subquery per chosen amenity); sorting and paging happen in SQL on the denormalized `listings.lowest_rate`.
- **No double booking:** approving a booking locks the room row (`SELECT … FOR UPDATE`), re-checks it has a free slot and that the request is still pending, then takes the slot, all in one transaction.
- **Ownership:** every owner method loads the listing through `ListingService.owned`; another owner's listing id answers 404.
- **Notifications:** the in-app row is saved with the action; the email is sent after the transaction commits, in the background, and the row records SENT or FAILED. Failures are not retried (SRS FR-058 not done).
- **Deviations from the SRS (documented, each with a `ponytail:` comment in the code):** photos are stored on local disk (`UPLOAD_DIR`) instead of Cloudinary; geocoding uses OpenStreetMap Nominatim instead of Google (set `GEOCODING_URL=` to turn it off; the owner can type coordinates); the details-page map is an OpenStreetMap embed (no extra library). Not implemented: AI search (FR-050 to FR-054), email retry (FR-058), FR-026 and FR-027.
- New optional settings: `UPLOAD_DIR` (default `./uploads`, git-ignored), `GEOCODING_URL`.

## Security notes
- Passwords: BCrypt (cost 12); 8–72 characters with a letter and a number. Wrong "current password" guesses are limited to 5 per 15 minutes (in memory, resets on restart).
- RLS (`supabase/rls.sql`): enables row-level security and restricts database permissions on the `homeseek` tables. The schema is not currently exposed through the Supabase REST API. The Spring backend connects as the table owner, which RLS does not restrict, so its own checks (token + role + own-id-only) protect the application API.
- `MAIL_APP_PASSWORD` and `DB_PASSWORD` are secrets: environment only, never committed. Reset tokens are stored hashed, so a database leak cannot be used to reset passwords.
- Not in scope yet: Google sign-in (FR-005), changing the login email.

## Tests
```bash
cd backend && mvn test
```
`AuthFlowTest` (Increment 1), `AccountFlowTest`, `PasswordResetMailerTest` and `PasswordResetCooldownTest` (Increment 2) and `ListingFlowTest` (Increment 3: listing review, search filters, booking and last-slot approval, messaging rules, favorites, notifications, photo upload checks, ownership and role rules, user deactivation) use in-memory H2 and a mocked email sender, so no Supabase or Gmail account is needed to run them.


