-- Phase 1 Flyway Foundation Migration
-- Confirms Flyway pipeline readiness prior to Phase 2 domain tables.
CREATE TABLE IF NOT EXISTS platform_foundation_info (
    id SMALLINT PRIMARY KEY,
    platform_name VARCHAR(100) NOT NULL,
    phase VARCHAR(32) NOT NULL,
    initialized_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);

INSERT INTO platform_foundation_info (id, platform_name, phase)
SELECT 1, 'SmartBiz', 'PHASE_1_FOUNDATION'
WHERE NOT EXISTS (SELECT 1 FROM platform_foundation_info WHERE id = 1);
