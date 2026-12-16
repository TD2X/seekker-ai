package gr.hua.td2x.seekkerai.api.messaging.adapter.rabbitmq;

import gr.hua.td2x.seekkerai.api.common.exception.MessagePublishException;
import gr.hua.td2x.seekkerai.api.config.messaging.RabbitConfig;
import gr.hua.td2x.seekkerai.api.messaging.port.MessagePublisherPort;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageDeliveryMode;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/** RabbitMQ implementation of the publisher port. Waits (max 5 s) for the broker's confirm. */
@Component
public class RabbitMqPublisherAdapter implements MessagePublisherPort {

    private static final long CONFIRM_TIMEOUT_SECONDS = 5;

    private final RabbitTemplate rabbit;

    public RabbitMqPublisherAdapter(RabbitTemplate rabbit) {
        this.rabbit = rabbit;
    }

    @Override
    public void publish(UUID messageId, String payload) {
        MessageProperties props = new MessageProperties();
        props.setContentType(MessageProperties.CONTENT_TYPE_JSON);
        props.setMessageId(messageId.toString());
        props.setDeliveryMode(MessageDeliveryMode.PERSISTENT);
        //produce message
        Message message = new Message(payload.getBytes(StandardCharsets.UTF_8), props);

        CorrelationData correlation = new CorrelationData(messageId.toString());
        try {
            rabbit.send(RabbitConfig.EXCHANGE, RabbitConfig.ROUTING_KEY, message, correlation);
            CorrelationData.Confirm confirm = correlation.getFuture().get(CONFIRM_TIMEOUT_SECONDS, TimeUnit.SECONDS);
            if (!confirm.isAck()) {
                throw new MessagePublishException("Broker rejected message " + messageId + ": " + confirm.getReason());
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new MessagePublishException("Interrupted while publishing " + messageId, e);
        } catch (ExecutionException | TimeoutException | AmqpException e) {
            throw new MessagePublishException(
                    "No confirm from broker for message " + messageId + ": " + e, e);
        }
    }
}