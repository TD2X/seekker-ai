-- V6: what the PDF upload needs.
--   1) documents.sha256        : SHA-256 of the file bytes, to detect "the same file again"
--   2) outbox_events           : transactional outbox, so a saved document is never lost before it is queued

-- 1) Same user + same bytes = the same document (a second upload returns the first one).
--    Different users may upload identical bytes: each gets their own row, and they share one object in S3.
--    The column is nullable so rows created before this migration stay valid (NULLs never collide).
ALTER TABLE documents
    ADD COLUMN sha256 VARCHAR(64);

ALTER TABLE documents
    ADD CONSTRAINT chk_documents_sha256_format
        CHECK (sha256 IS NULL OR sha256 ~ '^[0-9a-f]{64}$');

ALTER TABLE documents
    ADD CONSTRAINT uq_documents_user_sha256
        UNIQUE (user_id, sha256);

-- 2) Outbox: written in the SAME transaction as the document. A background poller later publishes
--    the unpublished rows to RabbitMQ and sets published_at. If the app crashes in between, nothing is lost.
CREATE TABLE outbox_events (
                               id UUID PRIMARY KEY,
                               aggregate_id UUID NOT NULL,
                               event_type VARCHAR(100) NOT NULL,
                               payload TEXT NOT NULL,
                               created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
                               published_at TIMESTAMPTZ,
                               attempts INTEGER NOT NULL DEFAULT 0,
                               last_error TEXT,

                               CONSTRAINT fk_outbox_events_document
                                   FOREIGN KEY (aggregate_id)
                                       REFERENCES documents(id)
                                       ON DELETE CASCADE,

                               CONSTRAINT chk_outbox_events_attempts
                                   CHECK (attempts >= 0)
);

-- The poller only looks at unpublished rows, oldest first.
CREATE INDEX idx_outbox_events_unpublished
    ON outbox_events(created_at)
    WHERE published_at IS NULL;
