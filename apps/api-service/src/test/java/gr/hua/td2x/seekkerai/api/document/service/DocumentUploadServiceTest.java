//package gr.hua.td2x.seekkerai.api.document.service;
//
//import gr.hua.td2x.seekkerai.api.common.exception.InvalidUploadException;
//import gr.hua.td2x.seekkerai.api.document.model.Document;
//import gr.hua.td2x.seekkerai.api.document.port.ObjectStoragePort;
//import gr.hua.td2x.seekkerai.api.document.repository.DocumentRepository;
//import gr.hua.td2x.seekkerai.api.messaging.repository.OutboxEventRepository;
//import gr.hua.td2x.seekkerai.api.user.model.User;
//import gr.hua.td2x.seekkerai.api.user.repository.UserRepository;
//import org.junit.jupiter.api.BeforeEach;
//import org.junit.jupiter.api.Test;
//import tools.jackson.databind.json.JsonMapper;


            //TODO TO EVGALA GIATI HTAN PALIO, KSANAFTIAKSTETO (anastasios)


// import java.io.ByteArrayInputStream;
//import java.nio.charset.StandardCharsets;
//import java.nio.file.Path;
//import java.util.Optional;
//import java.util.UUID;
//
//import static org.junit.jupiter.api.Assertions.assertEquals;
//import static org.junit.jupiter.api.Assertions.assertFalse;
//import static org.junit.jupiter.api.Assertions.assertThrows;
//import static org.junit.jupiter.api.Assertions.assertTrue;
//import static org.mockito.ArgumentMatchers.any;
//import static org.mockito.ArgumentMatchers.anyString;
//import static org.mockito.Mockito.mock;
//import static org.mockito.Mockito.never;
//import static org.mockito.Mockito.verify;
//import static org.mockito.Mockito.verifyNoInteractions;
//import static org.mockito.Mockito.when;
//
///** Unit test: no Spring, no database, no network. Database, queue and S3 are replaced by mocks. */
//class DocumentUploadServiceTest {
//
//    private static final byte[] PDF = "%PDF-1.4 hello".getBytes(StandardCharsets.US_ASCII);
//
//    private final UUID userId = UUID.randomUUID();
//    private DocumentRepository documents;
//    private OutboxEventRepository outbox;
//    private ObjectStoragePort storage;
//    private DocumentUploadService service;
//
//    @BeforeEach
//    @BeforeEach
//    void setUp() {
//        documents = mock(DocumentRepository.class);
//        outbox = mock(OutboxEventRepository.class);
//        storage = mock(ObjectStoragePort.class);
//
//        JsonMapper jsonMapper = mock(JsonMapper.class);
//
//        when(documents.findByUserIdAndSha256(any(), anyString()))
//                .thenReturn(Optional.empty());
//
//        service = new DocumentUploadService(
//                documents,
//                outbox,
//                storage,
//                jsonMapper
//        );
//    }
//
//    private UploadResult upload(byte[] bytes, String contentType) {
//        return service.upload(userId, "paper.pdf", contentType, new ByteArrayInputStream(bytes));
//    }
//
//    @Test
//    void firstUploadSavesFileDocumentAndOutboxRow() {
//        UploadResult result = upload(PDF, "application/pdf");
//
//        assertTrue(result.created());
//        assertEquals("PENDING", result.document().getStatus());
//        assertTrue(result.document().getObjectKey().startsWith("documents/"));
//        verify(storage).put(anyString(), any(Path.class), anyString());
//        verify(documents).save(any(Document.class));
//        verify(outbox).save(any());
//    }
//
//    @Test
//    void sameFileAgainReturnsTheOldDocumentAndSavesNothing() {
//        Document old = Document.create(mock(User.class), "old.pdf", "k", "application/pdf", 1L, "x");
//        when(documents.findByUserIdAndSha256(any(), anyString())).thenReturn(Optional.of(old));
//
//        UploadResult result = upload(PDF, "application/pdf");
//
//        assertFalse(result.created());
//        assertEquals(old, result.document());
//        verifyNoInteractions(storage, outbox);
//        verify(documents, never()).save(any());
//    }
//
//    @Test
//    void fileAlreadyInStorageIsNotUploadedAgain() {
//        when(storage.exists(anyString())).thenReturn(true);
//
//        upload(PDF, "application/pdf");
//
//        verify(storage, never()).put(anyString(), any(Path.class), anyString());
//        verify(documents).save(any(Document.class));
//    }
//
//    @Test
//    void aFileThatIsNotAPdfIsRejected() {
//        assertThrows(InvalidUploadException.class,
//                () -> upload("just text".getBytes(StandardCharsets.UTF_8), "application/pdf"));
//        verifyNoInteractions(storage, outbox);
//    }
//
//    @Test
//    void anEmptyFileIsRejected() {
//        assertThrows(InvalidUploadException.class, () -> upload(new byte[0], "application/pdf"));
//    }
//
//    @Test
//    void aWrongContentTypeIsRejected() {
//        assertThrows(InvalidUploadException.class, () -> upload(PDF, "image/png"));
//    }
//}
