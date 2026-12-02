package gr.hua.td2x.seekkerai.api.document.service;

import gr.hua.td2x.seekkerai.api.common.exception.FileTooLargeException;
import gr.hua.td2x.seekkerai.api.common.exception.InvalidUploadException;
import gr.hua.td2x.seekkerai.api.common.exception.StorageUnavailableException;
import gr.hua.td2x.seekkerai.api.config.upload.UploadProperties;
import gr.hua.td2x.seekkerai.api.document.model.Document;
import gr.hua.td2x.seekkerai.api.document.port.ObjectStoragePort;
import gr.hua.td2x.seekkerai.api.document.repository.DocumentRepository;
import gr.hua.td2x.seekkerai.api.messaging.model.OutboxEvent;
import gr.hua.td2x.seekkerai.api.messaging.repository.OutboxEventRepository;
import gr.hua.td2x.seekkerai.api.user.model.User;
import gr.hua.td2x.seekkerai.api.user.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.util.unit.DataSize;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** Unit test of the upload logic. No Spring, no database, no network: everything external is a mock. */
class DocumentUploadServiceTest {

    private static final byte[] PDF = "%PDF-1.4 hello".getBytes(StandardCharsets.US_ASCII);

    private final UUID userId = UUID.randomUUID();

    private DocumentRepository documents;
    private OutboxEventRepository outbox;
    private UserRepository users;
    private ObjectStoragePort storage;
    private DocumentUploadService service;

    @BeforeEach
    void setUp() {
        documents = mock(DocumentRepository.class);
        outbox = mock(OutboxEventRepository.class);
        users = mock(UserRepository.class);
        storage = mock(ObjectStoragePort.class);
        when(users.getReferenceById(userId)).thenReturn(mock(User.class));
        service = serviceWithLimit(DataSize.ofMegabytes(20));
    }

    private DocumentUploadService serviceWithLimit(DataSize limit) {
        return new DocumentUploadService(documents, outbox, users, storage,
                new UploadProperties(limit), mock(PlatformTransactionManager.class));
    }

    private static String sha256(byte[] bytes) throws Exception {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
    }

    private UploadResult upload(byte[] bytes) {
        return service.upload(userId, "paper.pdf", "application/pdf", new ByteArrayInputStream(bytes));
    }

    @Test
    void firstUploadStoresFileSavesDocumentAndOutboxEvent() throws Exception {
        when(documents.findByUserIdAndSha256(any(), anyString())).thenReturn(Optional.empty());
        when(storage.exists(anyString())).thenReturn(false);

        UploadResult result = upload(PDF);

        String expectedKey = "documents/" + sha256(PDF) + ".pdf";
        assertTrue(result.created());
        assertEquals("PENDING", result.document().getStatus());
        assertEquals(expectedKey, result.document().getObjectKey());
        assertEquals(sha256(PDF), result.document().getSha256());
        assertEquals((long) PDF.length, result.document().getFileSize());
        assertEquals("paper.pdf", result.document().getFilename());

        verify(storage).put(any(String.class), any(Path.class), any(String.class));
        verify(documents).saveAndFlush(any(Document.class));

        ArgumentCaptor<OutboxEvent> event = ArgumentCaptor.forClass(OutboxEvent.class);
        verify(outbox).save(event.capture());
        assertEquals("DocumentUploaded", event.getValue().getEventType());
        assertEquals(result.document().getId(), event.getValue().getAggregateId());
        assertTrue(event.getValue().getPayload().contains(result.document().getId().toString()));
        assertTrue(event.getValue().getPayload().contains(expectedKey));
    }

    @Test
    void sameFileAgainReturnsTheExistingDocumentAndDoesNothingElse() throws Exception {
        Document existing = Document.create(mock(User.class), "old.pdf", "k", "application/pdf", 1L, sha256(PDF));
        when(documents.findByUserIdAndSha256(userId, sha256(PDF))).thenReturn(Optional.of(existing));

        UploadResult result = upload(PDF);

        assertFalse(result.created());
        assertSame(existing, result.document());
        verifyNoInteractions(storage, outbox);
        verify(documents, never()).saveAndFlush(any());
    }

    @Test
    void objectAlreadyInStorageIsNotUploadedAgain() {
        when(documents.findByUserIdAndSha256(any(), anyString())).thenReturn(Optional.empty());
        when(storage.exists(anyString())).thenReturn(true);   // e.g. another user uploaded the same bytes

        UploadResult result = upload(PDF);

        assertTrue(result.created());
        verify(storage, never()).put(any(String.class), any(Path.class), any(String.class));
        verify(documents).saveAndFlush(any(Document.class));
    }

    @Test
    void raceOnTheUniqueRuleReturnsTheWinnerInsteadOfFailing() throws Exception {
        Document winner = Document.create(mock(User.class), "w.pdf", "k", "application/pdf", 1L, sha256(PDF));
        when(documents.findByUserIdAndSha256(any(), anyString()))
                .thenReturn(Optional.empty(), Optional.of(winner));
        when(documents.saveAndFlush(any())).thenThrow(new DataIntegrityViolationException("duplicate"));

        UploadResult result = upload(PDF);

        assertFalse(result.created());
        assertSame(winner, result.document());
        verify(outbox, never()).save(any());
    }

    @Test
    void integrityErrorWithoutAWinnerIsNotHidden() {
        when(documents.findByUserIdAndSha256(any(), anyString())).thenReturn(Optional.empty());
        when(documents.saveAndFlush(any())).thenThrow(new DataIntegrityViolationException("unknown user"));

        assertThrows(DataIntegrityViolationException.class, () -> upload(PDF));
    }

    @Test
    void storageFailureStopsBeforeAnythingIsSaved() {
        when(documents.findByUserIdAndSha256(any(), anyString())).thenReturn(Optional.empty());
        when(storage.exists(anyString())).thenReturn(false);
        doThrow(new StorageUnavailableException("s3 down", null))
                .when(storage).put(any(String.class), any(Path.class), any(String.class));

        assertThrows(StorageUnavailableException.class, () -> upload(PDF));
        verify(documents, never()).saveAndFlush(any());
        verify(outbox, never()).save(any());
    }

    @Test
    void aFileThatIsNotAPdfIsRejected() {
        assertThrows(InvalidUploadException.class, () -> upload("just text".getBytes(StandardCharsets.UTF_8)));
        verifyNoInteractions(storage, outbox);
    }

    @Test
    void anEmptyFileIsRejected() {
        assertThrows(InvalidUploadException.class, () -> upload(new byte[0]));
        verifyNoInteractions(storage, outbox);
    }

    @Test
    void aWrongContentTypeIsRejected() {
        assertThrows(InvalidUploadException.class, () ->
                service.upload(userId, "a.png", "image/png", new ByteArrayInputStream(PDF)));
        verifyNoInteractions(storage, outbox);
    }

    @Test
    void aFileOverTheLimitIsRejected() {
        DocumentUploadService small = serviceWithLimit(DataSize.ofBytes(5));

        assertThrows(FileTooLargeException.class, () ->
                small.upload(userId, "big.pdf", "application/pdf", new ByteArrayInputStream(PDF)));
        verifyNoInteractions(storage, outbox);
    }

    @Test
    void thePathPartOfTheFilenameIsRemoved() {
        when(documents.findByUserIdAndSha256(any(), anyString())).thenReturn(Optional.empty());

        UploadResult result = service.upload(userId, "C:\\docs\\..\\evil/paper.pdf", "application/pdf",
                new ByteArrayInputStream(PDF));

        assertEquals("paper.pdf", result.document().getFilename());
        assertNotNull(result.document().getId());
        verify(documents, times(1)).saveAndFlush(any());
    }
}
