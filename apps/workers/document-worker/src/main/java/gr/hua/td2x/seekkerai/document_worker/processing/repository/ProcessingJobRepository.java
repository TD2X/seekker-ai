
package gr.hua.td2x.seekkerai.document_worker.processing.repository;

import gr.hua.td2x.seekkerai.document_worker.processing.model.ProcessingJob;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface ProcessingJobRepository
        extends JpaRepository<ProcessingJob, UUID> {

    Optional<ProcessingJob> findByIdempotencyKey(UUID idempotencyKey);

    @Query("""
        SELECT COALESCE(MAX(j.attemptNumber), 0)
        FROM ProcessingJob j
        WHERE j.document.id = :documentId
        """)
    int findLastAttemptNumber(
            @Param("documentId") UUID documentId
    );
}
