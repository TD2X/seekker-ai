package gr.hua.td2x.seekkerai.api.common.exception;

/** The uploaded file is bigger than the configured limit. Maps to HTTP 413. */
public class FileTooLargeException extends RuntimeException {

    public FileTooLargeException(String message) {
        super(message);
    }
}
