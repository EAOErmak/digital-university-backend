package kz.digitaluniversity.eda;
/** Another independently consumed topic may not have reached this enrollment yet. */
public class PrerequisiteNotReadyException extends RuntimeException {
    public PrerequisiteNotReadyException(String message) { super(message); }
}
