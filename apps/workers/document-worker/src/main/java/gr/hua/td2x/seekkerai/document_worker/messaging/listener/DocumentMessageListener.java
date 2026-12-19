package gr.hua.td2x.seekkerai.document_worker.messaging.listener;

import gr.hua.td2x.seekkerai.document_worker.messaging.model.DocumentProcessingRequestedEvent;
import gr.hua.td2x.seekkerai.document_worker.processing.model.ProcessingJob;
import gr.hua.td2x.seekkerai.document_worker.processing.service.DocumentDownloadService;
import gr.hua.td2x.seekkerai.document_worker.processing.service.ProcessingJobService;

import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.amqp.support.AmqpHeaders;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.retry.RetryContext;
import org.springframework.retry.support.RetrySynchronizationManager;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
public class DocumentMessageListener {

    private final DocumentDownloadService downloadService;
    private final ProcessingJobService jobService;

    public DocumentMessageListener(
            DocumentDownloadService downloadService,
            ProcessingJobService jobService
    ) {
        this.downloadService = downloadService;
        this.jobService = jobService;
    }

    @RabbitListener(queues = "document.processing")
    public void receive(
            DocumentProcessingRequestedEvent event,
            @Header(AmqpHeaders.MESSAGE_ID) String messageId
    ) {
        RetryContext context = RetrySynchronizationManager.getContext();

        int attemptNumber;
        if (context == null) {
            attemptNumber = 1;
        } else {
            attemptNumber = context.getRetryCount() + 1;
        }

        UUID documentId = UUID.fromString(event.documentId());
        UUID rabbitMessageId = UUID.fromString(messageId);



        ProcessingJob job = jobService.startProcessing(
                documentId,
                rabbitMessageId,
                attemptNumber
        );


        if (job == null) {
            return;
        }

        try {
            //downloadService.download(event.objectKey());
            /* TODO OMADARA MOY aggele esy
                text extraction -> chunking
                -> embeddings
                -> save to qdrant

             */
            throw new RuntimeException("TEST PROCESSING FAILURE");

        } catch (RuntimeException e) {
            jobService.failProcessing(
                    job.getId(),
                    e.getMessage(),
                    attemptNumber >= 3

            );
            //TODO implement DLQ aggele mhn to jexaseis, retry

            throw e;
        }
    }
}
