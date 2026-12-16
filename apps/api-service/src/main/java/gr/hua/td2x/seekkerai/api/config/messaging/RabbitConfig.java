package gr.hua.td2x.seekkerai.api.config.messaging;

import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Declares the broker objects (the broker creates them if missing) and turns on @Scheduled for the outbox poller.
 * The worker must declare the SAME queue with the SAME arguments, or RabbitMQ answers PRECONDITION_FAILED.
 */
@Configuration
@EnableScheduling
public class RabbitConfig {

    public static final String EXCHANGE = "seekker.documents";
    public static final String ROUTING_KEY = "document.uploaded";
    public static final String QUEUE = "document.processing";
    public static final String DEAD_LETTER_EXCHANGE = "seekker.documents.dlx";
    public static final String DEAD_LETTER_QUEUE = "document.processing.dlq";

    @Bean
    DirectExchange documentsExchange() {
        return new DirectExchange(EXCHANGE, true, false);
    }

    @Bean
    DirectExchange deadLetterExchange() {
        return new DirectExchange(DEAD_LETTER_EXCHANGE, true, false);
    }

    /** Rejected (not requeued) messages go to the dead-letter exchange instead of being lost. */
    @Bean
    Queue processingQueue() {
        return QueueBuilder.durable(QUEUE)
                .withArgument("x-dead-letter-exchange", DEAD_LETTER_EXCHANGE)
                .withArgument("x-dead-letter-routing-key", DEAD_LETTER_QUEUE)
                .build();
    }

    @Bean
    Queue deadLetterQueue() {
        return QueueBuilder.durable(DEAD_LETTER_QUEUE).build();
    }

    @Bean
    Binding processingBinding() {
        return BindingBuilder.bind(processingQueue()).to(documentsExchange()).with(ROUTING_KEY);
    }

    @Bean
    Binding deadLetterBinding() {
        return BindingBuilder.bind(deadLetterQueue()).to(deadLetterExchange()).with(DEAD_LETTER_QUEUE);
    }
}

