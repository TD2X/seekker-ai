package gr.hua.td2x.seekkerai.api.document.service;

import gr.hua.td2x.seekkerai.api.document.repository.DocumentRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
public class GetDocumentsService {

    private final DocumentRepository documents;

    public GetDocumentsService(DocumentRepository documents) {
        this.documents = documents;
    }

    /** The documents of ONE user, newest first. The userId comes from the JWT, so nobody sees foreign PDFs. */
    @Transactional(readOnly = true)
    public List<DocumentSummary> listForUser(UUID userId) {
        return documents.findByUserIdOrderByCreatedAtDesc(userId).stream()
                .map(d -> new DocumentSummary(
                        d.getId(), d.getFilename(), d.getStatus(), d.getFileSize(), d.getCreatedAt()))
                .toList();
    }
}