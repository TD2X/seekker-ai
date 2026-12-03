package gr.hua.td2x.seekkerai.api.document.service;

import gr.hua.td2x.seekkerai.api.document.model.Document;

/**
 * @param document the stored document
 * @param created  true if this call created it, false if the user had already uploaded the same file
 */
public record UploadResult(Document document, boolean created) {
}
