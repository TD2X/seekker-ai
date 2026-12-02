package gr.hua.td2x.seekkerai.api.document.service;

import gr.hua.td2x.seekkerai.api.common.exception.FileTooLargeException;
import gr.hua.td2x.seekkerai.api.common.exception.InvalidUploadException;
import gr.hua.td2x.seekkerai.api.config.upload.UploadProperties;
import gr.hua.td2x.seekkerai.api.document.model.Document;
import gr.hua.td2x.seekkerai.api.document.port.ObjectStoragePort;
import gr.hua.td2x.seekkerai.api.document.repository.DocumentRepository;
import gr.hua.td2x.seekkerai.api.messaging.model.OutboxEvent;
import gr.hua.td2x.seekkerai.api.messaging.repository.OutboxEventRepository;
import gr.hua.td2x.seekkerai.api.user.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.Optional;
import java.util.UUID;

/**
 * Upload of one PDF. The order matters:
 *
 *   1. copy the stream to a temp file while computing SHA-256 (and enforcing the size limit)
 *   2. check it really is a PDF
 *   3. if this user already has the same file -> return it (nothing else happens)
 *   4. put the bytes in S3 under documents/{sha256}.pdf (skipped if the key already exists)
 *   5. in ONE database transaction: insert the document (PENDING) + an outbox event
 *
 * The S3 upload is deliberately OUTSIDE the transaction, so a slow storage never holds a DB connection.
 * If the app crashes after step 4, the S3 object is orphaned but harmless (the key is content-addressed).
 */
@Service
public class DocumentUploadService {

    private static final Logger log = LoggerFactory.getLogger(DocumentUploadService.class);

    static final String PDF_CONTENT_TYPE = "application/pdf";
    static final String EVENT_TYPE = "DocumentUploaded";
    private static final byte[] PDF_MAGIC = "%PDF-".getBytes(StandardCharsets.US_ASCII);

    private final DocumentRepository documents;
    private final OutboxEventRepository outbox;
    private final UserRepository users;
    private final ObjectStoragePort storage;
    private final UploadProperties properties;
    private final TransactionTemplate tx;

    public DocumentUploadService(DocumentRepository documents,
                                 OutboxEventRepository outbox,
                                 UserRepository users,
                                 ObjectStoragePort storage,
                                 UploadProperties properties,
                                 PlatformTransactionManager transactionManager) {
        this.documents = documents;
        this.outbox = outbox;
        this.users = users;
        this.storage = storage;
        this.properties = properties;
        this.tx = new TransactionTemplate(transactionManager);
    }

    public UploadResult upload(UUID userId, String originalFilename, String contentType, InputStream content) {
        if (contentType == null || !PDF_CONTENT_TYPE.equalsIgnoreCase(contentType.trim())) {
            throw new InvalidUploadException("Only PDF files are accepted");
        }

        Path temp = null;
        try {
            temp = Files.createTempFile("upload-", ".pdf");
            Spooled spooled = spool(content, temp);

            if (spooled.size() == 0) {
                throw new InvalidUploadException("The file is empty");
            }
            if (!startsWithPdfMagic(temp)) {
                throw new InvalidUploadException("The file is not a valid PDF");
            }

            Optional<Document> existing = documents.findByUserIdAndSha256(userId, spooled.sha256());
            if (existing.isPresent()) {
                return new UploadResult(existing.get(), false);
            }

            String objectKey = "documents/" + spooled.sha256() + ".pdf";
            if (!storage.exists(objectKey)) {
                storage.put(objectKey, temp, PDF_CONTENT_TYPE);
            }

            try {
                Document saved = persist(userId, cleanFilename(originalFilename), objectKey, spooled);
                return new UploadResult(saved, true);
            } catch (DataIntegrityViolationException e) {
                // Two uploads of the same file raced: the unique (user_id, sha256) rule picked one.
                // If the document now exists, return it; otherwise it was another problem (e.g. unknown user).
                Optional<Document> winner = documents.findByUserIdAndSha256(userId, spooled.sha256());
                if (winner.isPresent()) {
                    return new UploadResult(winner.get(), false);
                }
                throw e;
            }
        } catch (IOException e) {
            throw new UncheckedIOException("Could not process the uploaded file", e);
        } finally {
            deleteQuietly(temp);
        }
    }

    private Document persist(UUID userId, String filename, String objectKey, Spooled spooled) {
        return tx.execute(status -> {
            Document document = Document.create(users.getReferenceById(userId), filename, objectKey,
                    PDF_CONTENT_TYPE, spooled.size(), spooled.sha256());
            documents.saveAndFlush(document);   // flush now, so a duplicate fails inside this transaction
            outbox.save(OutboxEvent.create(document.getId(), EVENT_TYPE, payload(document.getId(), userId, objectKey)));
            return document;
        });
    }

    /** All values are UUIDs or hex/fixed text, so no JSON escaping is needed. Same fields as DocumentProcessingRequestedEvent. */
    private static String payload(UUID documentId, UUID userId, String objectKey) {
        return "{\"documentId\":\"" + documentId + "\",\"userId\":\"" + userId
                + "\",\"objectKey\":\"" + objectKey + "\"}";
    }

    private Spooled spool(InputStream in, Path target) throws IOException {
        long max = properties.maxFileSize().toBytes();
        MessageDigest digest = newSha256();
        byte[] buffer = new byte[8192];
        long total = 0;
        try (InputStream input = in; OutputStream out = Files.newOutputStream(target)) {
            int read;
            while ((read = input.read(buffer)) != -1) {
                total += read;
                if (total > max) {
                    throw new FileTooLargeException("The file is bigger than " + properties.maxFileSize());
                }
                digest.update(buffer, 0, read);
                out.write(buffer, 0, read);
            }
        }
        return new Spooled(total, HexFormat.of().formatHex(digest.digest()));
    }

    private static boolean startsWithPdfMagic(Path file) throws IOException {
        try (InputStream in = Files.newInputStream(file)) {
            return Arrays.equals(in.readNBytes(PDF_MAGIC.length), PDF_MAGIC);
        }
    }

    private static MessageDigest newSha256() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is not available", e);
        }
    }

    /** Keeps only the last path segment and limits the length to the column size (255). */
    private static String cleanFilename(String original) {
        String name = original == null ? "" : original.replace('\\', '/');
        name = name.substring(name.lastIndexOf('/') + 1).trim();
        if (name.isEmpty()) {
            return "document.pdf";
        }
        return name.length() > 255 ? name.substring(0, 255) : name;
    }

    private static void deleteQuietly(Path file) {
        if (file == null) {
            return;
        }
        try {
            Files.deleteIfExists(file);
        } catch (IOException e) {
            log.warn("Could not delete temp file {}", file, e);
        }
    }

    private record Spooled(long size, String sha256) {
    }
}
