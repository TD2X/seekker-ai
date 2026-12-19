package gr.hua.td2x.seekkerai.document_worker.messaging.model;

public record DocumentProcessingRequestedEvent(
        String documentId,
        String userId,
        String objectKey
) {
}