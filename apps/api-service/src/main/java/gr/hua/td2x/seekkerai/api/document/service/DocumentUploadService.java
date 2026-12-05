package gr.hua.td2x.seekkerai.api.document.service;

import gr.hua.td2x.seekkerai.api.common.exception.InvalidUploadException;
import gr.hua.td2x.seekkerai.api.document.model.Document;
import gr.hua.td2x.seekkerai.api.document.port.ObjectStoragePort;
import gr.hua.td2x.seekkerai.api.document.repository.DocumentRepository;
import gr.hua.td2x.seekkerai.api.messaging.model.OutboxEvent;
import gr.hua.td2x.seekkerai.api.messaging.repository.OutboxEventRepository;
import gr.hua.td2x.seekkerai.api.user.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import gr.hua.td2x.seekkerai.api.messaging.model.DocumentProcessingRequestedEvent;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Optional;
import java.util.UUID;

/**
 * Uploads one PDF. Read the method "upload" from top to bottom: it has 5 numbered steps.
 * (The maximum file size is not checked here: Spring rejects big files earlier, see application.yaml.)
 */
@Service
public class DocumentUploadService {

    private final DocumentRepository documents;
    private final OutboxEventRepository outbox;
    private final ObjectStoragePort storage;
    private final JsonMapper jsonMapper;

    public DocumentUploadService(DocumentRepository documents,
                                 OutboxEventRepository outbox,
                                 ObjectStoragePort storage,
                                 JsonMapper jsonMapper) {
        this.documents = documents;
        this.outbox = outbox;
        this.storage = storage;
        this.jsonMapper = jsonMapper;
    }

    // @Transactional = the document row and the outbox row are saved together, or not at all.
    @Transactional
    public UploadResult upload(UUID userId, String filename, String contentType, InputStream content) {

        // 1. CHECK that it is really a PDF
        if (!"application/pdf".equalsIgnoreCase(contentType)) {
            throw new InvalidUploadException("Only PDF files are accepted");
        }
        byte[] bytes = readAll(content);
        if (bytes.length == 0) {
            throw new InvalidUploadException("The file is empty");
        }
        if (!new String(bytes, 0, Math.min(5, bytes.length), StandardCharsets.US_ASCII).equals("%PDF-")) {
            throw new InvalidUploadException("The file is not a valid PDF");
        }

        // 2. FINGERPRINT: the SHA-256 of the bytes. Same bytes = same fingerprint, whatever the file name.
        String sha256 = sha256(bytes);

        // 3. DUPLICATE? If this user already uploaded the same file, return it and stop.
        Optional<Document> existing = documents.findByUserIdAndSha256(userId, sha256);
        if (existing.isPresent()) {
            Document document = existing.get();
            return new UploadResult(
                    document.getId(),
                    document.getFilename(),
                    document.getStatus(),
                    false
            );
        }

        // 4. STORAGE: save the bytes in S3. The key contains the fingerprint, so the same file is stored only once.
        String objectKey = "documents/" + sha256 + ".pdf";
        if (!storage.exists(objectKey)) {
            putInStorage(objectKey, bytes);
        }

        // 5. DATABASE: insert the document only if it does not exist yet, then the outbox row.
        //Both run in the same @Transactional, so they are saved together or not at all.
        int inserted = documents.insertIfAbsent(UUID.randomUUID(), userId, cleanName(filename),
                objectKey, "application/pdf", bytes.length, sha256);

        Document document = documents.findByUserIdAndSha256(userId, sha256).orElseThrow();
        if (inserted == 0) {
            // another request saved the same file a moment ago: return that one
            return new UploadResult(
                    document.getId(),
                    document.getFilename(),
                    document.getStatus(),
                    false
            );
        }

        String message = jsonMapper.writeValueAsString(new DocumentProcessingRequestedEvent(
                document.getId().toString(), userId.toString(), objectKey));
        outbox.save(OutboxEvent.create(document.getId(), "DocumentUploaded", message));

        return new UploadResult(
                document.getId(),
                document.getFilename(),
                document.getStatus(),
                true
        );
    }

    // ---- small helpers ----

    private byte[] readAll(InputStream in) {
        try (in) {
            return in.readAllBytes();
        } catch (IOException e) {
            throw new UncheckedIOException("Could not read the uploaded file", e);
        }
    }

    private String sha256(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    /** The storage port wants a file on disk, so we write a temporary one and delete it afterwards. */
    private void putInStorage(String objectKey, byte[] bytes) {
        Path temp = null;
        try {
            temp = Files.createTempFile("upload-", ".pdf");
            Files.write(temp, bytes);
            storage.put(objectKey, temp, "application/pdf");
        } catch (IOException e) {
            throw new UncheckedIOException("Could not prepare the file for storage", e);
        } finally {
            try {
                if (temp != null) {
                    Files.deleteIfExists(temp);
                }
            } catch (IOException ignored) {
                // a leftover temp file is not worth failing the upload
            }
        }
    }

    /** Keeps only the file name (no folders) and at most 255 characters (the column size). */
    private String cleanName(String filename) {
        if (filename == null || filename.isBlank()) {
            return "document.pdf";
        }
        String name = filename.substring(Math.max(filename.lastIndexOf('/'), filename.lastIndexOf('\\')) + 1).trim();
        if (name.isEmpty()) {
            return "document.pdf";
        }
        return name.length() > 255 ? name.substring(0, 255) : name;
    }
}
