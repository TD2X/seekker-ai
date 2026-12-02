package gr.hua.td2x.seekkerai.api.common.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

/** The uploaded file is not acceptable (empty, not a PDF...). Spring turns it into HTTP 400 by itself. */
@ResponseStatus(HttpStatus.BAD_REQUEST)
public class InvalidUploadException extends RuntimeException {

    public InvalidUploadException(String message) {
        super(message);
    }
}
