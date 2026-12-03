package gr.hua.td2x.seekkerai.api.messaging.repository;

import gr.hua.td2x.seekkerai.api.messaging.model.OutboxEvent;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface OutboxEventRepository extends JpaRepository<OutboxEvent, UUID> {

    List<OutboxEvent> findByAggregateId(UUID aggregateId);
}
