package gr.hua.td2x.seekkerai.document_worker.messaging.listener;

import gr.hua.td2x.seekkerai.document_worker.messaging.model.DocumentProcessingRequestedEvent;
import gr.hua.td2x.seekkerai.document_worker.processing.service.DocumentDownloadService;

import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

@Component
public class DocumentMessageListener {

    private final DocumentDownloadService downloadService;

    public DocumentMessageListener(DocumentDownloadService downloadService) {
        this.downloadService = downloadService;
    }

    @RabbitListener(queues = "document.processing")
    public void receive(DocumentProcessingRequestedEvent event) {

        downloadService.download(event.objectKey());
       // update postgres PROCESSING to prosesing job

    }
}