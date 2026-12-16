package gr.hua.td2x.seekkerai.api.messaging.repository;

import gr.hua.td2x.seekkerai.api.messaging.model.OutboxEvent;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface OutboxEventRepository extends JpaRepository<OutboxEvent, UUID> {
    /**
     * Oldest unpublished rows, locked for this transaction. SKIP LOCKED: if a second API instance runs the poller
     * at the same time, it skips these rows instead of waiting or publishing them twice.
     */
    @Query(value = """
        SELECT * FROM outbox_events
        WHERE published_at IS NULL
        ORDER BY created_at
        LIMIT :limit
        FOR UPDATE SKIP LOCKED
        """, nativeQuery = true)
    List<OutboxEvent> findUnpublishedForUpdate(@Param("limit") int limit);
}
