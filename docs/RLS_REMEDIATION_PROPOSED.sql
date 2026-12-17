-- ============================================================================
-- SMARTBIZ SUPABASE RLS INVESTIGATION & PROPOSED REMEDIATION
-- STATUS: PROPOSED ONLY - THIS FILE HAS NOT BEEN EXECUTED.
--
-- Safety:
--   * Section 1 is READ-ONLY and is safe to run in the Supabase SQL Editor.
--   * Section 2 is DESTRUCTIVE PRIVILEGE/RLS CONFIGURATION CHANGE.
--     Do NOT run Section 2 without explicit owner approval, a database backup
--     or branch, and completion of Section 1 checks.
--
-- Scope:
--   Static review of Flyway migrations V1-V5 found zero RLS statements and no
--   use of the Supabase Data API (PostgREST/Realtime) in the React frontend.
--   The backend is Spring Boot + JDBC and must remain the only data path.
--
-- Prerequisite:
--   The backend JDBC role must either OWN the public tables or have
--   BYPASSRLS/SUPERUSER (for example Supabase's `postgres` role). If the
--   backend connects with a non-owner role that does not bypass RLS,
--   enabling RLS with no policies will deny backend queries.
-- ============================================================================


-- ============================================================================
-- SECTION 1: READ-ONLY INSPECTION (safe; changes nothing)
-- ============================================================================

-- 1.1 Current SQL editor role and server identity.
SELECT current_user AS session_role, current_database() AS database_name, version();

-- 1.2 Role attributes for backend/API roles. Check Railway backend DB username
--     separately (POSTGRES_USER value only, never share the password).
SELECT rolname, rolsuper, rolbypassrls, rolcanlogin
FROM pg_roles
WHERE rolname IN ('postgres', 'anon', 'authenticated', 'service_role')
   OR rolname = current_user
ORDER BY rolname;

-- 1.3 Table owners and RLS flags in the public schema.
SELECT schemaname, tablename, tableowner, rowsecurity AS rls_enabled, forcerowsecurity AS force_rls
FROM pg_tables
WHERE schemaname = 'public'
ORDER BY tablename;

-- 1.4 Direct table and sequence grants, including PUBLIC defaults.
SELECT c.relname AS object_name,
       CASE c.relkind
         WHEN 'r' THEN 'table'
         WHEN 'p' THEN 'partitioned_table'
         WHEN 'S' THEN 'sequence'
         ELSE c.relkind::text
       END AS object_type,
       CASE WHEN a.grantee = 0 THEN 'PUBLIC' ELSE pg_get_userbyid(a.grantee) END AS grantee,
       a.privilege_type
FROM pg_class c
JOIN pg_namespace n ON n.oid = c.relnamespace
CROSS JOIN LATERAL aclexplode(
    COALESCE(
        c.relacl,
        acldefault(CASE WHEN c.relkind = 'S' THEN 's'::"char" ELSE 'r'::"char" END, c.relowner)
    )
) AS a
WHERE n.nspname = 'public'
  AND c.relkind IN ('r', 'p', 'S')
ORDER BY object_type, object_name, grantee, a.privilege_type;

-- 1.5 Default privileges for objects created later in public.
SELECT pg_get_userbyid(d.defaclrole) AS owner_role,
       n.nspname AS schema_name,
       d.defaclobjtype AS object_type,
       d.defaclacl AS acl
FROM pg_default_acl d
JOIN pg_namespace n ON n.oid = d.defaclnamespace
WHERE n.nspname = 'public'
ORDER BY owner_role, object_type;

-- 1.6 Existing RLS policies (expected: none).
SELECT schemaname, tablename, policyname, roles, cmd, qual, with_check
FROM pg_policies
WHERE schemaname = 'public'
ORDER BY tablename, policyname;

-- 1.7 Confirm backend Flyway history / tables live in public as expected.
SELECT table_schema, table_name
FROM information_schema.tables
WHERE table_schema = 'public'
ORDER BY table_name;


-- ============================================================================
-- SECTION 2: PROPOSED REMEDIATION - DO NOT EXECUTE WITHOUT APPROVAL
-- ============================================================================
-- Goals:
--   1. Enable RLS with NO permissive policies on every public application table.
--      Non-owner roles (anon/authenticated) then get zero rows / write denial.
--   2. Do NOT enable FORCE ROW LEVEL SECURITY: table owners (the backend role)
--      keep normal access without needing policies.
--   3. Revoke Supabase Data API grants from anon/authenticated as defense in depth.
--   4. Keep service_role grants intact for Supabase tooling, or disable the
--      unused Data API in the dashboard instead of exposing it to browsers.
--
-- Notes:
--   * Verify every table listed exists in this environment; the DO block skips
--     missing tables, but review the output of Section 1.3 first.
--   * If new tables are added later, add them to this list or add a reusable
--     migration that enables RLS on all public base tables.
--   * No client-side code calls the Supabase Data API, so disabling the Data
--     API (Project Settings -> API -> Data API) is recommended after approval.
-- ============================================================================

/*
BEGIN;

DO $$
DECLARE
    target_table text;
    app_tables text[] := ARRAY[
        'platform_foundation_info',
        'users',
        'businesses',
        'business_memberships',
        'refresh_tokens',
        'categories',
        'customers',
        'products',
        'invoices',
        'invoice_items',
        'payments',
        'inventory_transactions',
        'expenses',
        'flyway_schema_history'
    ];
BEGIN
    FOREACH target_table IN ARRAY app_tables
    LOOP
        IF EXISTS (
            SELECT 1
            FROM pg_tables
            WHERE schemaname = 'public' AND tablename = target_table
        ) THEN
            EXECUTE format('ALTER TABLE public.%I ENABLE ROW LEVEL SECURITY', target_table);
        END IF;
    END LOOP;
END $$;

-- Defense in depth: remove direct Data API grants for browser-facing roles.
REVOKE ALL ON ALL TABLES IN SCHEMA public FROM anon, authenticated;
REVOKE ALL ON ALL SEQUENCES IN SCHEMA public FROM anon, authenticated;

-- Prevent future objects created by the executing owner role from being granted
-- to anon/authenticated automatically. Repeat as each object-owning role if needed.
ALTER DEFAULT PRIVILEGES IN SCHEMA public REVOKE ALL ON TABLES FROM anon, authenticated;
ALTER DEFAULT PRIVILEGES IN SCHEMA public REVOKE ALL ON SEQUENCES FROM anon, authenticated;

COMMIT;
*/

-- ============================================================================
-- POST-APPROVAL VERIFICATION
-- ============================================================================
-- Read-only checks after Section 2 (run separately, not part of the transaction):
--
--   SELECT schemaname, tablename, tableowner, rowsecurity, forcerowsecurity
--   FROM pg_tables WHERE schemaname = 'public' ORDER BY tablename;
--   -- Expect rowsecurity = true, forcerowsecurity = false for all app tables.
--
--   SELECT table_schema, table_name, privilege_type
--   FROM information_schema.role_table_grants
--   WHERE table_schema = 'public' AND grantee IN ('anon', 'authenticated');
--   -- Expect zero rows.
--
--   SELECT schemaname, tablename, policyname FROM pg_policies WHERE schemaname = 'public';
--   -- Expect zero rows (deny-by-default for non-owners).
--
-- Then verify:
--   * Backend /api/v1/health still reports database UP.
--   * Owner/Admin/Staff login and one authorized read endpoint still work.
--   * A controlled write on a non-production/test environment still works
--     (do not create QA records in production without approval).
--   * Supabase Security Advisor no longer reports RLS disabled on public tables.
-- ============================================================================
