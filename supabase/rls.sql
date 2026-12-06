-- HomeSeek Row Level Security on Supabase (Increment 2: profile data, Increment 3: listing/booking/messaging tables).
-- Run once in the Supabase SQL Editor AFTER the backend has started for the first time (Flyway creates the tables).
-- Safe to run again.
--
-- Why: HomeSeek application tables are stored in the "homeseek" schema, which is not currently exposed through the Supabase REST API (PostgREST). The
-- backend connects directly to PostgreSQL as the table owner ("postgres"), which is not affected by
-- these rules, so the application keeps working. RLS provides an additional database-level protection layer if access is later granted to other database roles:
--   * if the schema is later exposed with the required grants, sensitive tables remain protected by RLS,
--   * if Supabase Auth is used with matching JWT email claims, users can access only their own profile row and edit only full_name and phone.

ALTER TABLE homeseek.users          ENABLE ROW LEVEL SECURITY;
ALTER TABLE homeseek.revoked_tokens ENABLE ROW LEVEL SECURITY;
ALTER TABLE homeseek.password_reset_tokens ENABLE ROW LEVEL SECURITY;
ALTER TABLE homeseek.flyway_schema_history ENABLE ROW LEVEL SECURITY;

-- Start from nothing, then grant only what the profile needs (column-level, so password_hash/role/is_active stay hidden).
REVOKE ALL ON homeseek.users, homeseek.revoked_tokens, homeseek.password_reset_tokens, homeseek.flyway_schema_history FROM anon, authenticated;
GRANT SELECT (user_id, email, full_name, phone, role, created_at) ON homeseek.users TO authenticated;
GRANT UPDATE (full_name, phone)                                    ON homeseek.users TO authenticated;

DROP POLICY IF EXISTS users_select_own ON homeseek.users;
CREATE POLICY users_select_own ON homeseek.users
    FOR SELECT TO authenticated
    USING (lower(email) = lower(auth.jwt() ->> 'email'));

DROP POLICY IF EXISTS users_update_own ON homeseek.users;
CREATE POLICY users_update_own ON homeseek.users
    FOR UPDATE TO authenticated
    USING      (lower(email) = lower(auth.jwt() ->> 'email'))
    WITH CHECK (lower(email) = lower(auth.jwt() ->> 'email'));

-- No policies on revoked_tokens, password_reset_tokens or flyway_schema_history: with RLS on, the REST API sees nothing there.
-- No INSERT or DELETE policy on users: accounts are created and removed only by the backend.

-- ===== Increment 3 =====
-- Listings, rooms, photos, bookings, messages, favorites and notifications are read and written ONLY through the HomeSeek
-- backend (which enforces roles and ownership). So: RLS on, every Supabase API grant removed, and no policies at all.
-- The REST API (anon / authenticated) therefore sees nothing in these tables, including messages and booking details.
-- The backend connects as the table owner and is not affected.
ALTER TABLE homeseek.amenities         ENABLE ROW LEVEL SECURITY;
ALTER TABLE homeseek.listings          ENABLE ROW LEVEL SECURITY;
ALTER TABLE homeseek.rooms             ENABLE ROW LEVEL SECURITY;
ALTER TABLE homeseek.listing_photos    ENABLE ROW LEVEL SECURITY;
ALTER TABLE homeseek.listing_amenities ENABLE ROW LEVEL SECURITY;
ALTER TABLE homeseek.favorites         ENABLE ROW LEVEL SECURITY;
ALTER TABLE homeseek.booking_requests  ENABLE ROW LEVEL SECURITY;
ALTER TABLE homeseek.messages          ENABLE ROW LEVEL SECURITY;
ALTER TABLE homeseek.notifications     ENABLE ROW LEVEL SECURITY;

REVOKE ALL ON homeseek.amenities, homeseek.listings, homeseek.rooms, homeseek.listing_photos, homeseek.listing_amenities,
              homeseek.favorites, homeseek.booking_requests, homeseek.messages, homeseek.notifications FROM anon, authenticated;



