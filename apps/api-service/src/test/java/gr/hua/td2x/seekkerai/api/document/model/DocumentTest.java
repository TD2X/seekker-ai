
package gr.hua.td2x.seekkerai.api.document.model;

import gr.hua.td2x.seekkerai.api.user.model.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;

class DocumentTest {

    private Document document;

    @BeforeEach
    void setUp() {
        User user = mock(User.class);

        document = Document.create(
                user,
                "test.pdf",
                "documents/test.pdf",
                "application/pdf",
                1024L,
                "a".repeat(64)
        );
    }

    // -----------------------------------------
    // DOCUMENT CHUNKS
    // -----------------------------------------

    @Test
    void shouldAddChunkToDocument() {

        DocumentChunk chunk = new DocumentChunk();
        document.addChunk(chunk);

        assertEquals(1, document.getChunks().size());
        assertTrue(document.getChunks().contains(chunk));
    }

    @Test
    void shouldSetDocumentReferenceWhenAddingChunk() {

        DocumentChunk chunk = new DocumentChunk();

        document.addChunk(chunk);

        assertSame(document, chunk.getDocument());
    }

    @Test
    void shouldNotAddSameChunkTwice() {

        DocumentChunk chunk = new DocumentChunk();

        document.addChunk(chunk);
        document.addChunk(chunk);

        assertEquals(1, document.getChunks().size());
    }

    @Test
    void shouldRejectNullChunk() {

        assertThrows(
                IllegalArgumentException.class,
                () -> document.addChunk(null)
        );

        assertTrue(document.getChunks().isEmpty());
    }

    // -----------------------------------------
    // PROCESSING JOBS
    // -----------------------------------------

    @Test
    void shouldAddProcessingJobToDocument() {

        ProcessingJob job = new ProcessingJob();

        document.addProcessingJob(job);

        assertEquals(1, document.getProcessingJobs().size());
        assertTrue(document.getProcessingJobs().contains(job));
    }

    @Test
    void shouldSetDocumentReferenceWhenAddingProcessingJob() {

        ProcessingJob job = new ProcessingJob();

        document.addProcessingJob(job);

        assertSame(document, job.getDocument());
    }

    @Test
    void shouldNotAddSameProcessingJobTwice() {

        ProcessingJob job = new ProcessingJob();

        document.addProcessingJob(job);
        document.addProcessingJob(job);

        assertEquals(1, document.getProcessingJobs().size());
    }

    @Test
    void shouldRejectNullProcessingJob() {

        assertThrows(
                IllegalArgumentException.class,
                () -> document.addProcessingJob(null)
        );

        assertTrue(document.getProcessingJobs().isEmpty());
    }
}
