package gr.hua.td2x.seekkerai.api.document.service;

import java.time.OffsetDateTime;
import java.util.UUID;

/** One row of "My PDFs". Only the fields the UI needs (never the entity, never the object key). */
public record DocumentSummary(
        UUID id,
        String filename,
        String status,
        long fileSize,
        OffsetDateTime createdAt
) {}