
package gr.hua.td2x.seekkerai.api.document.service;

import gr.hua.td2x.seekkerai.api.common.exception.InvalidUploadException;
import gr.hua.td2x.seekkerai.api.document.model.Document;
import gr.hua.td2x.seekkerai.api.document.port.ObjectStoragePort;
import gr.hua.td2x.seekkerai.api.document.repository.DocumentRepository;
import gr.hua.td2x.seekkerai.api.messaging.model.OutboxEvent;
import gr.hua.td2x.seekkerai.api.messaging.repository.OutboxEventRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import tools.jackson.databind.json.JsonMapper;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class DocumentUploadServiceTest {

    private static final byte[] PDF =
            "%PDF-1.4 test document".getBytes(StandardCharsets.US_ASCII);

    private UUID userId;

    private DocumentRepository documents;
    private OutboxEventRepository outbox;
    private ObjectStoragePort storage;
    private JsonMapper jsonMapper;

    private DocumentUploadService service;

    @BeforeEach
    void setUp() throws Exception {

        userId = UUID.randomUUID();

        documents = mock(DocumentRepository.class);
        outbox = mock(OutboxEventRepository.class);
        storage = mock(ObjectStoragePort.class);
        jsonMapper = mock(JsonMapper.class);

        service = new DocumentUploadService(
                documents,
                outbox,
                storage,
                jsonMapper
        );

        when(documents.findByUserIdAndSha256(any(UUID.class), anyString()))
                .thenReturn(Optional.empty());

        when(storage.exists(anyString()))
                .thenReturn(false);

        when(jsonMapper.writeValueAsString(any()))
                .thenReturn("{}");
    }

    private UploadResult upload(byte[] content, String contentType) {

        return service.upload(
                userId,
                "document.pdf",
                contentType,
                new ByteArrayInputStream(content)
        );
    }

    private Document mockDocument() {

        Document document = mock(Document.class);

        when(document.getId()).thenReturn(UUID.randomUUID());
        when(document.getFilename()).thenReturn("document.pdf");
        when(document.getStatus()).thenReturn("PENDING");

        return document;
    }

    // --------------------------------------------------
    // 1. PDF VALIDATION
    // --------------------------------------------------

    @Test
    void shouldRejectWrongContentType() {

        assertThrows(
                InvalidUploadException.class,
                () -> upload(PDF, "image/png")
        );

        verifyNoInteractions(documents, outbox, storage);
    }

    @Test
    void shouldRejectEmptyFile() {

        assertThrows(
                InvalidUploadException.class,
                () -> upload(new byte[0], "application/pdf")
        );

        verifyNoInteractions(documents, outbox, storage);
    }

    @Test
    void shouldRejectInvalidPdfSignature() {

        byte[] invalidPdf =
                "This is not a PDF".getBytes(StandardCharsets.UTF_8);

        assertThrows(
                InvalidUploadException.class,
                () -> upload(invalidPdf, "application/pdf")
        );

        verifyNoInteractions(documents, outbox, storage);
    }

    @Test
    void shouldAcceptValidPdfSignature() {

        Document document = mockDocument();

        when(documents.insertIfAbsent(
                any(UUID.class),
                eq(userId),
                anyString(),
                anyString(),
                eq("application/pdf"),
                eq((long) PDF.length),
                anyString()
        )).thenReturn(1);

        when(documents.findByUserIdAndSha256(any(UUID.class), anyString()))
                .thenReturn(Optional.empty(), Optional.of(document));

        UploadResult result = upload(PDF, "application/pdf");

        assertTrue(result.created());
        assertEquals(document.getId(), result.documentId());
    }

    // --------------------------------------------------
    // 2. SUCCESSFUL UPLOAD
    // --------------------------------------------------

    @Test
    void shouldUploadFileAndCreateDocumentAndOutboxEvent() {

        Document document = mockDocument();

        when(documents.insertIfAbsent(
                any(UUID.class),
                eq(userId),
                anyString(),
                anyString(),
                eq("application/pdf"),
                eq((long) PDF.length),
                anyString()
        )).thenReturn(1);

        when(documents.findByUserIdAndSha256(any(UUID.class), anyString()))
                .thenReturn(Optional.empty(), Optional.of(document));

        UploadResult result = upload(PDF, "application/pdf");

        assertTrue(result.created());
        assertEquals(document.getId(), result.documentId());
        assertEquals("document.pdf", result.filename());
        assertEquals("PENDING", result.status());

        verify(storage).put(
                startsWith("documents/"),
                any(Path.class),
                eq("application/pdf")
        );

        verify(documents).insertIfAbsent(
                any(UUID.class),
                eq(userId),
                eq("document.pdf"),
                startsWith("documents/"),
                eq("application/pdf"),
                eq((long) PDF.length),
                anyString()
        );

        verify(outbox).save(any(OutboxEvent.class));
    }

    // --------------------------------------------------
    // 3. IDEMPOTENCY / DUPLICATE UPLOAD
    // --------------------------------------------------

    @Test
    void shouldReturnExistingDocumentWhenFileWasAlreadyUploaded() {

        Document existing = mockDocument();

        when(documents.findByUserIdAndSha256(any(UUID.class), anyString()))
                .thenReturn(Optional.of(existing));

        UploadResult result = upload(PDF, "application/pdf");

        assertFalse(result.created());
        assertEquals(existing.getId(), result.documentId());

        verify(documents, never()).insertIfAbsent(
                any(UUID.class),
                any(UUID.class),
                anyString(),
                anyString(),
                anyString(),
                anyLong(),
                anyString()
        );

        verifyNoInteractions(storage, outbox);
    }

    @Test
    void shouldGenerateSameSha256ForIdenticalFiles() {

        Document document = mockDocument();

        when(documents.findByUserIdAndSha256(any(UUID.class), anyString()))
                .thenReturn(Optional.empty(), Optional.of(document));

        when(documents.insertIfAbsent(
                any(UUID.class),
                eq(userId),
                anyString(),
                anyString(),
                eq("application/pdf"),
                anyLong(),
                anyString()
        )).thenReturn(1);

        upload(PDF, "application/pdf");

        verify(documents).insertIfAbsent(
                any(UUID.class),
                eq(userId),
                anyString(),
                anyString(),
                eq("application/pdf"),
                anyLong(),
                anyString()
        );

        String expectedSha256 = sha256(PDF);

        //verify(documents).findByUserIdAndSha256(userId, expectedSha256);
        verify(documents, times(2))
                .findByUserIdAndSha256(userId, expectedSha256);
    }

    // --------------------------------------------------
    // 4. STORAGE DEDUPLICATION
    // --------------------------------------------------

    @Test
    void shouldNotUploadToStorageIfObjectAlreadyExists() {

        Document document = mockDocument();

        when(storage.exists(anyString())).thenReturn(true);

        when(documents.insertIfAbsent(
                any(UUID.class),
                eq(userId),
                anyString(),
                anyString(),
                eq("application/pdf"),
                anyLong(),
                anyString()
        )).thenReturn(1);

        when(documents.findByUserIdAndSha256(any(UUID.class), anyString()))
                .thenReturn(Optional.empty(), Optional.of(document));

        UploadResult result = upload(PDF, "application/pdf");

        assertTrue(result.created());

        verify(storage).exists(anyString());

        verify(storage, never()).put(
                anyString(),
                any(Path.class),
                anyString()
        );

        verify(outbox).save(any(OutboxEvent.class));
    }

    // --------------------------------------------------
    // 5. CONCURRENT UPLOAD / DATABASE RACE CONDITION
    // --------------------------------------------------

    @Test
    void shouldReturnExistingDocumentWhenAnotherRequestInsertedFirst() {

        Document document = mockDocument();

        when(documents.insertIfAbsent(
                any(UUID.class),
                eq(userId),
                anyString(),
                anyString(),
                eq("application/pdf"),
                anyLong(),
                anyString()
        )).thenReturn(0);

        when(documents.findByUserIdAndSha256(any(UUID.class), anyString()))
                .thenReturn(Optional.empty(), Optional.of(document));

        UploadResult result = upload(PDF, "application/pdf");

        assertFalse(result.created());
        assertEquals(document.getId(), result.documentId());

        verify(outbox, never()).save(any(OutboxEvent.class));
    }

    // --------------------------------------------------
    // 6. TEMPORARY FILE CLEANUP
    // --------------------------------------------------

    @Test
    void shouldDeleteTemporaryFileAfterStorageUpload() throws Exception {

        Document document = mockDocument();

        when(documents.insertIfAbsent(
                any(UUID.class),
                eq(userId),
                anyString(),
                anyString(),
                eq("application/pdf"),
                anyLong(),
                anyString()
        )).thenReturn(1);

        when(documents.findByUserIdAndSha256(any(UUID.class), anyString()))
                .thenReturn(Optional.empty(), Optional.of(document));

        org.mockito.ArgumentCaptor<Path> pathCaptor =
                org.mockito.ArgumentCaptor.forClass(Path.class);

        service.upload(
                userId,
                "document.pdf",
                "application/pdf",
                new ByteArrayInputStream(PDF)
        );

        verify(storage).put(
                anyString(),
                pathCaptor.capture(),
                anyString()
        );

        Path temporaryFile = pathCaptor.getValue();

        assertFalse(
                Files.exists(temporaryFile),
                "Temporary file should be deleted after upload"
        );
    }

    // --------------------------------------------------
    // 7. FILENAME SANITIZATION
    // --------------------------------------------------

    @Test
    void shouldRemoveDirectoryPathFromFilename() {

        Document document = mockDocument();

        when(documents.insertIfAbsent(
                any(UUID.class),
                eq(userId),
                eq("report.pdf"),
                anyString(),
                eq("application/pdf"),
                anyLong(),
                anyString()
        )).thenReturn(1);

        when(documents.findByUserIdAndSha256(any(UUID.class), anyString()))
                .thenReturn(Optional.empty(), Optional.of(document));

        service.upload(
                userId,
                "../private/report.pdf",
                "application/pdf",
                new ByteArrayInputStream(PDF)
        );

        verify(documents).insertIfAbsent(
                any(UUID.class),
                eq(userId),
                eq("report.pdf"),
                anyString(),
                eq("application/pdf"),
                anyLong(),
                anyString()
        );
    }

    @Test
    void shouldUseDefaultFilenameWhenFilenameIsBlank() {

        Document document = mockDocument();

        when(documents.insertIfAbsent(
                any(UUID.class),
                eq(userId),
                eq("document.pdf"),
                anyString(),
                eq("application/pdf"),
                anyLong(),
                anyString()
        )).thenReturn(1);

        when(documents.findByUserIdAndSha256(any(UUID.class), anyString()))
                .thenReturn(Optional.empty(), Optional.of(document));

        service.upload(
                userId,
                " ",
                "application/pdf",
                new ByteArrayInputStream(PDF)
        );

        verify(documents).insertIfAbsent(
                any(UUID.class),
                eq(userId),
                eq("document.pdf"),
                anyString(),
                eq("application/pdf"),
                anyLong(),
                anyString()
        );
    }

    @Test
    void shouldLimitFilenameTo255Characters() {

        Document document = mockDocument();

        String longFilename = "a".repeat(300) + ".pdf";

        when(documents.insertIfAbsent(
                any(UUID.class),
                eq(userId),
                anyString(),
                anyString(),
                eq("application/pdf"),
                anyLong(),
                anyString()
        )).thenReturn(1);

        when(documents.findByUserIdAndSha256(any(UUID.class), anyString()))
                .thenReturn(Optional.empty(), Optional.of(document));

        service.upload(
                userId,
                longFilename,
                "application/pdf",
                new ByteArrayInputStream(PDF)
        );

        org.mockito.ArgumentCaptor<String> filenameCaptor =
                org.mockito.ArgumentCaptor.forClass(String.class);

        verify(documents).insertIfAbsent(
                any(UUID.class),
                eq(userId),
                filenameCaptor.capture(),
                anyString(),
                eq("application/pdf"),
                anyLong(),
                anyString()
        );

        assertEquals(255, filenameCaptor.getValue().length());
    }

    // --------------------------------------------------
    // 8. INPUT STREAM ERRORS
    // --------------------------------------------------

    @Test
    void shouldThrowUncheckedIOExceptionWhenReadingFails() {

        InputStream brokenStream = new InputStream() {

            @Override
            public int read() throws IOException {
                throw new IOException("Simulated read failure");
            }
        };

        assertThrows(
                UncheckedIOException.class,
                () -> service.upload(
                        userId,
                        "document.pdf",
                        "application/pdf",
                        brokenStream
                )
        );

        verifyNoInteractions(documents, outbox, storage);
    }

    // --------------------------------------------------
    // TEST HELPER
    // --------------------------------------------------

    private String sha256(byte[] bytes) {

        try {
            return java.util.HexFormat.of().formatHex(
                    java.security.MessageDigest
                            .getInstance("SHA-256")
                            .digest(bytes)
            );
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
