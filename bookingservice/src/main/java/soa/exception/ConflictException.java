package soa.exception;

public class ConflictException extends RuntimeException {

    private final Object data;

    public ConflictException(String message) {
        super(message);
        this.data = null;
    }

    public ConflictException(String message, Object data) {
        super(message);
        this.data = data;
    }

    public Object getData() {
        return data;
    }
}
