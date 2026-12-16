package gr.hua.td2x.seekkerai.api.messaging.port;

import java.util.UUID;

/** Sends one already-serialized message to the broker. Returns only after the broker confirmed it. */
public interface MessagePublisherPort {

    /**
     * @param messageId stable id (the outbox row id): consumers use it to detect duplicate deliveries
     * @param payload   JSON text
     * @throws gr.hua.td2x.seekkerai.api.common.exception.MessagePublishException if not confirmed
     */
    void publish(UUID messageId, String payload);
}