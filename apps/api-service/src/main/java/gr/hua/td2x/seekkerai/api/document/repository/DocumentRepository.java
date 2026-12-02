package gr.hua.td2x.seekkerai.api.document.repository;

import gr.hua.td2x.seekkerai.api.document.model.Document;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface DocumentRepository extends JpaRepository<Document, UUID> {

    /** "Did this user already upload exactly this file?" */
    Optional<Document> findByUserIdAndSha256(UUID userId, String sha256);

    /** The user's documents, newest first. */
    List<Document> findByUserIdOrderByCreatedAtDesc(UUID userId);
}
