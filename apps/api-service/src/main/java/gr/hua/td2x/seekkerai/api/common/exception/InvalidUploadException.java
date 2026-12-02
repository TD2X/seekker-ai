package gr.hua.td2x.seekkerai.api.common.exception;

/** The uploaded file is not acceptable (empty, not a PDF, wrong content type...). Maps to HTTP 400. */
public class InvalidUploadException extends RuntimeException {

    public InvalidUploadException(String message) {
        super(message);
    }
}
