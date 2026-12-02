package gr.hua.td2x.seekkerai.api.document;

import gr.hua.td2x.seekkerai.api.document.model.Document;
import gr.hua.td2x.seekkerai.api.messaging.model.OutboxEvent;
import gr.hua.td2x.seekkerai.api.user.model.User;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.mock;

/** Plain unit test: no Spring, no database, no network. */
class DocumentFactoryTest {

    @Test
    void newDocumentIsPendingWithIdAndTimestamps() {
        User user = mock(User.class);

        Document d = Document.create(user, "a.pdf", "documents/x.pdf", "application/pdf", 10L, "a".repeat(64));

        assertNotNull(d.getId());
        assertEquals("PENDING", d.getStatus());
        assertEquals("a".repeat(64), d.getSha256());
        assertEquals(10L, d.getFileSize());
        assertEquals(user, d.getUser());
        assertNotNull(d.getCreatedAt());
        assertEquals(d.getCreatedAt(), d.getUpdatedAt());
    }

    @Test
    void twoDocumentsGetDifferentIds() {
        User user = mock(User.class);
        Document a = Document.create(user, "a.pdf", "k", "application/pdf", 1L, "a".repeat(64));
        Document b = Document.create(user, "a.pdf", "k", "application/pdf", 1L, "a".repeat(64));
        assertNotEquals(a.getId(), b.getId());
    }

    @Test
    void newOutboxEventIsUnpublished() {
        UUID document = UUID.randomUUID();

        OutboxEvent e = OutboxEvent.create(document, "DocumentUploaded", "{}");

        assertNotNull(e.getId());
        assertEquals(document, e.getAggregateId());
        assertEquals("DocumentUploaded", e.getEventType());
        assertEquals(0, e.getAttempts());
        assertNull(e.getPublishedAt());
        assertNotNull(e.getCreatedAt());
    }
}
