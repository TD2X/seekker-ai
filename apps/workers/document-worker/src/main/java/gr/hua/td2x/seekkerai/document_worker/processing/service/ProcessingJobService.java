
package gr.hua.td2x.seekkerai.document_worker.processing.service;

import gr.hua.td2x.seekkerai.document_worker.processing.model.Document;
import gr.hua.td2x.seekkerai.document_worker.processing.model.ProcessingJob;
import gr.hua.td2x.seekkerai.document_worker.processing.repository.DocumentRepository;
import gr.hua.td2x.seekkerai.document_worker.processing.repository.ProcessingJobRepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.util.UUID;

@Service
public class ProcessingJobService {

    private static final int MAX_ATTEMPTS = 3;

    private final DocumentRepository documents;
    private final ProcessingJobRepository jobs;

    public ProcessingJobService(
            DocumentRepository documents,
            ProcessingJobRepository jobs
    ) {

        this.documents = documents;
        this.jobs = jobs;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public ProcessingJob startProcessing(UUID documentId, UUID messageId, int attemptNumber) {

        Document document = documents.findByIdForUpdate(documentId)
                .orElseThrow(() ->
                        new IllegalStateException(
                                "Document not found: " + documentId
                        )
                );

        if ("INDEXED".equals(document.getStatus())) {
            return null;
        }

        UUID idempotencyKey = UUID.nameUUIDFromBytes(
                (messageId + ":" + attemptNumber)
                        .getBytes(StandardCharsets.UTF_8)
        );

        var existingJob = jobs.findByIdempotencyKey(idempotencyKey);

        if (existingJob.isPresent()) {
            return existingJob.get();
        }

        int nextAttempt = jobs.findLastAttemptNumber(documentId) + 1;

        if (attemptNumber != nextAttempt) {
            throw new IllegalStateException(
                    "Unexpected attempt number. Expected: "
                            + nextAttempt + ", received: " + attemptNumber
            );
        }

        ProcessingJob job = new ProcessingJob(
                UUID.randomUUID(),
                document,
                attemptNumber,
                idempotencyKey
        );

        jobs.save(job);

        document.setStatus("PROCESSING");
        document.setUpdatedAt(OffsetDateTime.now());

        return job;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void completeProcessing(UUID jobId) {

        ProcessingJob job = jobs.findById(jobId)
                .orElseThrow(() ->
                        new IllegalStateException(
                                "Processing job not found: " + jobId
                        )
                );

        Document document = documents.findByIdForUpdate(
                job.getDocument().getId()
        ).orElseThrow(() ->
                new IllegalStateException(
                        "Document not found: " + job.getDocument().getId()
                )
        );

        job.markCompleted();

        document.setStatus("INDEXED");
        document.setUpdatedAt(OffsetDateTime.now());
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void failProcessing(UUID jobId, String errorMessage, boolean finalAttempt) {

        ProcessingJob job = jobs.findById(jobId)
                .orElseThrow(() ->
                        new IllegalStateException(
                                "Processing job not found: " + jobId
                        )
                );

        Document document = documents.findByIdForUpdate(
                job.getDocument().getId()
        ).orElseThrow(() ->
                new IllegalStateException(
                        "Document not found: " + job.getDocument().getId()
                )
        );

        job.markFailed(errorMessage);

        if (finalAttempt) {
            document.setStatus("FAILED");
        } else {
            document.setStatus("PROCESSING");
        }

        document.setUpdatedAt(OffsetDateTime.now());
    }
}
