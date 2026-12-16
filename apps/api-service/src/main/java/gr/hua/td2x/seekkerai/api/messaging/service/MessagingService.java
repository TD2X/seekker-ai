package gr.hua.td2x.seekkerai.api.messaging.service;

import gr.hua.td2x.seekkerai.api.messaging.model.OutboxEvent;
import gr.hua.td2x.seekkerai.api.messaging.port.MessagePublisherPort;
import gr.hua.td2x.seekkerai.api.messaging.repository.OutboxEventRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/** The outbox poller: publishes the rows that the upload saved, so a saved document is never left without a message. */
@Service
public class MessagingService {

    private static final Logger log = LoggerFactory.getLogger(MessagingService.class);
    private static final int BATCH_SIZE = 20;

    private final OutboxEventRepository outbox;
    private final MessagePublisherPort publisher;

    public MessagingService(OutboxEventRepository outbox, MessagePublisherPort publisher) {
        this.outbox = outbox;
        this.publisher = publisher;
    }

    @Scheduled(fixedDelayString = "${outbox.poll-interval-ms:2000}")
    @Transactional
    public void publishPending() {
        List<OutboxEvent> batch = outbox.findUnpublishedForUpdate(BATCH_SIZE);
        for (OutboxEvent event : batch) {
            try {
                publisher.publish(event.getId(), event.getPayload());
                event.markPublished();
            } catch (RuntimeException e) {
                event.markFailed(e.getMessage());
                log.warn("Outbox event {} not published (attempt {}): {}", event.getId(), event.getAttempts(), e.getMessage());
                break; // the broker is probably down: do not wait 5 s for each remaining row
            }
        }
    }
}
