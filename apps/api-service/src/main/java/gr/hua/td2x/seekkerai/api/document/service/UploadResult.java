package gr.hua.td2x.seekkerai.api.document.service;
import java.util.UUID;
/**
 * @param document the stored document
 * @param created  true if this call created it, false if the user had already uploaded the same file
 */
public record UploadResult(
        UUID documentId,
        String filename,
        String status,
        boolean created
) {}
