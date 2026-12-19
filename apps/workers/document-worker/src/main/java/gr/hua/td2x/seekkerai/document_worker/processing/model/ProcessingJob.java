
package gr.hua.td2x.seekkerai.document_worker.processing.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(
        name = "processing_jobs",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uq_processing_jobs_document_attempt",
                        columnNames = {"document_id", "attempt_number"}
                )
        }
)
public class ProcessingJob {

    @Id
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "document_id", nullable = false)
    private Document document;

    @Column(name = "attempt_number", nullable = false)
    private Integer attemptNumber;

    @Column(nullable = false, length = 30)
    private String status;

    @Column(name = "idempotency_key", nullable = false)
    private UUID idempotencyKey;

    @Column(name = "started_at", nullable = false)
    private OffsetDateTime startedAt;

    @Column(name = "completed_at")
    private OffsetDateTime completedAt;

    @Column(name = "error_message", columnDefinition = "text")
    private String errorMessage;

    protected ProcessingJob() {
        // Required by JPA
    }

    public ProcessingJob(
            UUID id,
            Document document,
            Integer attemptNumber,
            UUID idempotencyKey
    ) {
        this.id = id;
        this.document = document;
        this.attemptNumber = attemptNumber;
        this.idempotencyKey = idempotencyKey;
        this.status = "PROCESSING";
        this.startedAt = OffsetDateTime.now();
    }

    public UUID getId() {
        return id;
    }

    public Document getDocument() {
        return document;
    }

    public Integer getAttemptNumber() {
        return attemptNumber;
    }

    public String getStatus() {
        return status;
    }

    public UUID getIdempotencyKey() {
        return idempotencyKey;
    }

    public OffsetDateTime getStartedAt() {
        return startedAt;
    }

    public OffsetDateTime getCompletedAt() {
        return completedAt;
    }

    public String getErrorMessage() {
        return errorMessage;
    }

    public void markCompleted() {
        this.status = "COMPLETED";
        this.completedAt = OffsetDateTime.now();
        this.errorMessage = null;
    }

    public void markFailed(String errorMessage) {
        this.status = "FAILED";
        this.completedAt = OffsetDateTime.now();
        this.errorMessage = errorMessage;
    }
}
