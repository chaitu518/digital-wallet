CREATE TABLE reconciliation_runs (
    id           BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    started_at   TIMESTAMPTZ NOT NULL DEFAULT now(),
    finished_at  TIMESTAMPTZ,
    status       TEXT NOT NULL,
    issue_count  INT NOT NULL DEFAULT 0,

    CONSTRAINT chk_reconciliation_runs_status CHECK (status IN ('RUNNING', 'PASSED', 'FAILED'))
);

CREATE TABLE reconciliation_issues (
    id          BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    run_id      BIGINT NOT NULL REFERENCES reconciliation_runs(id),
    check_name  TEXT NOT NULL,
    entity_id   BIGINT,
    expected    BIGINT,
    actual      BIGINT
);

CREATE INDEX ix_reconciliation_issues_run ON reconciliation_issues (run_id);

CREATE TABLE job_locks (
    id        BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    job_name  TEXT NOT NULL,

    CONSTRAINT ux_job_locks_job_name UNIQUE (job_name)
);

INSERT INTO job_locks (job_name) VALUES ('reconciliation');