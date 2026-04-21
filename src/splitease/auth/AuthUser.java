package splitease.auth;

/**
 * Represents the currently authenticated user.
 */
public class AuthUser {
    private final String id;          // Supabase user UUID
    private final String email;
    private final String displayName; // from user_metadata.full_name

    public AuthUser(String id, String email, String displayName) {
        this.id = id;
        this.email = email;
        this.displayName = (displayName != null && !displayName.isBlank())
                           ? displayName
                           : email.split("@")[0]; // fallback to email prefix
    }

    public String getId()          { return id; }
    public String getEmail()       { return email; }
    public String getDisplayName() { return displayName; }

    @Override
    public String toString() { return displayName + " <" + email + ">"; }
}
