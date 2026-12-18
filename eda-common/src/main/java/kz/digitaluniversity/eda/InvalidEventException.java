package kz.digitaluniversity.eda;
/** Permanent contract/business rejection; preserve the payload in a DLT. */
public class InvalidEventException extends IllegalArgumentException {
    public InvalidEventException(String message) { super(message); }
    public InvalidEventException(String message, Throwable cause) { super(message, cause); }
}
