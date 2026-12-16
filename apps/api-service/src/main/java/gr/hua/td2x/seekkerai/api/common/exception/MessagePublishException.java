package gr.hua.td2x.seekkerai.api.common.exception;

public class MessagePublishException extends RuntimeException {

    public MessagePublishException(String message, Throwable cause) {
        super(message, cause);
    }

    public MessagePublishException(String message) {
        super(message);
    }
}