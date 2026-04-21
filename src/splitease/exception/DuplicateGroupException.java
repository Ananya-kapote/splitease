package splitease.exception;

public class DuplicateGroupException extends Exception {
    public DuplicateGroupException(String name) {
        super("Group '" + name + "' already exists.");
    }
}
