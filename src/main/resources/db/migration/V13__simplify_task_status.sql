-- Add status fields directly to task (replace task_assignee complexity)
ALTER TABLE task
    ADD COLUMN IF NOT EXISTS accepted BOOLEAN DEFAULT false,
    ADD COLUMN IF NOT EXISTS accepted_at TIMESTAMP,
    ADD COLUMN IF NOT EXISTS closed BOOLEAN DEFAULT false,
    ADD COLUMN IF NOT EXISTS closed_at TIMESTAMP,
    ADD COLUMN IF NOT EXISTS closed_by_initiator BOOLEAN DEFAULT false,
    ADD COLUMN IF NOT EXISTS comment TEXT;

-- Set accepted=true, closed=true for FAST_CLOSE tasks
UPDATE task SET accepted = true, closed = true WHERE task_type = 'FAST_CLOSE';

-- Drop task_assignee table and related indexes
DROP INDEX IF EXISTS idx_task_assignee_task;
DROP INDEX IF EXISTS idx_task_assignee_implementer;
DROP INDEX IF EXISTS idx_task_assignee_closed;
DROP INDEX IF EXISTS idx_task_assignee_accepted;
DROP TABLE IF EXISTS task_assignee;
