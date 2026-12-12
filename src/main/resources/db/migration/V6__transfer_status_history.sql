CREATE TABLE transfer_status_history (
    id           BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    transfer_id  BIGINT NOT NULL REFERENCES transfers(id),
    old_status   TEXT,                 -- NULL when the transfer is first created
    new_status   TEXT NOT NULL,
    changed_by   TEXT NOT NULL,        -- e.g. 'user:1', 'admin', 'system'
    changed_at   TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX ix_transfer_status_history_transfer ON transfer_status_history (transfer_id);

-- An audit log must never be edited: reuse the guard from Lesson 4
CREATE TRIGGER trg_transfer_status_history_append_only
BEFORE UPDATE OR DELETE ON transfer_status_history
FOR EACH ROW EXECUTE FUNCTION forbid_change();