
package gr.hua.td2x.seekkerai.document_worker.processing.service;

import gr.hua.td2x.seekkerai.document_worker.processing.model.Document;
import gr.hua.td2x.seekkerai.document_worker.processing.model.ProcessingJob;
import gr.hua.td2x.seekkerai.document_worker.processing.repository.DocumentRepository;
import gr.hua.td2x.seekkerai.document_worker.processing.repository.ProcessingJobRepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.UUID;

@Service
public class ProcessingJobService {

    private final DocumentRepository documents;
    private final ProcessingJobRepository jobs;

    public ProcessingJobService(
            DocumentRepository documents,
            ProcessingJobRepository jobs
    ) {
        this.documents = documents;
        this.jobs = jobs;
    }

    @Transactional
    public ProcessingJob startProcessing(
            UUID documentId,
            UUID messageId
    ) {

        // 1. Lock the document row
        Document document = documents.findByIdForUpdate(documentId)
                .orElseThrow(() ->
                        new IllegalStateException(
                                "Document not found: " + documentId
                        )
                );

        // 2. Check whether this message was already processed
        var existingJob = jobs.findByIdempotencyKey(messageId);

        if (existingJob.isPresent()) {
            return existingJob.get();
        }

        // 3. Do not process an already indexed document
        if ("INDEXED".equals(document.getStatus())) {
            return null;
        }

        // 4. Calculate next attempt number
        int nextAttempt =
                jobs.findLastAttemptNumber(documentId) + 1;

        // 5. Create processing job
        ProcessingJob job = new ProcessingJob(
                UUID.randomUUID(),
                document,
                nextAttempt,
                messageId
        );

        jobs.save(job);

        // 6. Update document status
        document.setStatus("PROCESSING");
        document.setUpdatedAt(OffsetDateTime.now());

        return job;
    }

    @Transactional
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

    @Transactional
    public void failProcessing(UUID jobId, String errorMessage) {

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

        // Final document failure will be decided by the retry policy.
        document.setUpdatedAt(OffsetDateTime.now());
    }
}
