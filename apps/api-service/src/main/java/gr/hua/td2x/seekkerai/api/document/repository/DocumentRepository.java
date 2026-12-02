package gr.hua.td2x.seekkerai.api.document.repository;

import gr.hua.td2x.seekkerai.api.document.model.Document;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface DocumentRepository extends JpaRepository<Document, UUID> {

    /** "Did this user already upload exactly this file?" */
    Optional<Document> findByUserIdAndSha256(UUID userId, String sha256);

    /** The user's documents, newest first. */
    List<Document> findByUserIdOrderByCreatedAtDesc(UUID userId);

    /** Inserts the document, or does nothing if this user already has the same sha256. Returns 1 if inserted, 0 if not. */
    @Modifying
    @Query(value = """
        INSERT INTO documents (id, user_id, filename, object_key, content_type, file_size, sha256)
        VALUES (:id, :userId, :filename, :objectKey, :contentType, :fileSize, :sha256)
        ON CONFLICT (user_id, sha256) DO NOTHING
        """, nativeQuery = true)
    int insertIfAbsent(@Param("id") UUID id,
                       @Param("userId") UUID userId,
                       @Param("filename") String filename,
                       @Param("objectKey") String objectKey,
                       @Param("contentType") String contentType,
                       @Param("fileSize") long fileSize,
                       @Param("sha256") String sha256);
}
