package splitease.exception;

public class InsufficientMembersException extends Exception {
    public InsufficientMembersException() {
        super("A group must have at least 2 members.");
    }
}
