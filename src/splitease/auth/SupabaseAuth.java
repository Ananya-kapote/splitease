package splitease.auth;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import okhttp3.*;

import java.io.IOException;
import java.io.InputStream;
import java.util.Properties;

/**
 * Handles Supabase Auth (email + password) via REST API.
 * No Google OAuth — users can sign up with any email including Gmail.
 */
public class SupabaseAuth {

    private static final MediaType JSON_TYPE = MediaType.get("application/json; charset=utf-8");

    private final String supabaseUrl;
    private final String anonKey;
    private final OkHttpClient http;

    // ── Session state ────────────────────────────────────────
    private String accessToken;
    private AuthUser currentUser;

    public SupabaseAuth() {
        Properties props = loadConfig();
        this.supabaseUrl = props.getProperty("supabase.url", "").trim();
        this.anonKey     = props.getProperty("supabase.key", "").trim();
        this.http        = new OkHttpClient();

        if (supabaseUrl.isEmpty() || anonKey.isEmpty()) {
            System.err.println("[SupabaseAuth] WARNING: config.properties not found or missing keys!");
            System.err.println("  Searched classpath and file system. Make sure config.properties exists.");
        } else {
            System.out.println("[SupabaseAuth] Connected to: " + supabaseUrl);
        }
    }

    private static Properties loadConfig() {
        Properties props = new Properties();

        // 1. Try classpath (works when run via run.ps1 which copies to out/)
        try (InputStream is = SupabaseAuth.class.getClassLoader()
                .getResourceAsStream("config.properties")) {
            if (is != null) { props.load(is); return props; }
        } catch (IOException ignored) {}

        // 2. Fallback: try common file paths (works when run from IDE)
        String[] paths = {
            "properties/config.properties",
            "config.properties",
            "src/config.properties",
            "../properties/config.properties",
            "../config.properties"
        };
        for (String path : paths) {
            java.io.File f = new java.io.File(path);
            if (f.exists()) {
                try (InputStream is = new java.io.FileInputStream(f)) {
                    props.load(is);
                    System.out.println("[SupabaseAuth] Loaded config from: " + f.getAbsolutePath());
                    return props;
                } catch (IOException ignored) {}
            }
        }

        System.err.println("[SupabaseAuth] config.properties NOT FOUND anywhere!");
        return props;
    }

    // ── Sign Up ──────────────────────────────────────────────
    /**
     * Registers a new user. fullName is stored in user_metadata so we can
     * display it instead of the email address.
     *
     * @throws AuthException on failure (e.g. email already registered)
     */
    public AuthUser signUp(String fullName, String email, String password) throws AuthException {
        String body = "{"
            + "\"email\": \"" + escapeJson(email) + "\","
            + "\"password\": \"" + escapeJson(password) + "\","
            + "\"data\": {\"full_name\": \"" + escapeJson(fullName) + "\"}"
            + "}";

        JsonObject resp = post("/auth/v1/signup", body, false);

        // Check for errors — Supabase may use {"error":"..."} or {"msg":"...","error_code":"..."}
        String errorMsg = extractError(resp);
        if (errorMsg != null) {
            throw new AuthException(errorMsg);
        }
        if (!resp.has("access_token")) {
            // Email confirmation required — Supabase returns id but no token
            if (resp.has("id")) {
                throw new AuthException(
                    "Account created! Please check your email to confirm your email, then sign in.");
            }
            throw new AuthException("Sign-up failed. Please try again.");
        }

        return extractSession(resp);
    }

    /**
     * Inserts (or upserts) a row in the public.profiles table so this user
     * can be found by name when others add them to a group.
     */
    public void insertProfile(AuthUser user) {
        if (accessToken == null) return;
        String body = "{\"id\":\"" + user.getId() + "\","
                    + "\"display_name\":\"" + escapeJson(user.getDisplayName()) + "\","
                    + "\"email\":\"" + escapeJson(user.getEmail()) + "\"}";
        try {
            restPost("/rest/v1/profiles", body);
        } catch (Exception e) {
            System.err.println("[SupabaseAuth] insertProfile warning: " + e.getMessage());
        }
    }

    // ── Sign In ──────────────────────────────────────────────
    /**
     * Signs in with email + password.
     *
     * @throws AuthException on invalid credentials
     */
    public AuthUser signIn(String email, String password) throws AuthException {
        String body = "{"
            + "\"email\": \"" + escapeJson(email) + "\","
            + "\"password\": \"" + escapeJson(password) + "\""
            + "}";

        JsonObject resp = post("/auth/v1/token?grant_type=password", body, false);

        String errorMsg = extractError(resp);
        if (errorMsg != null) {
            throw new AuthException(errorMsg);
        }
        if (!resp.has("access_token")) {
            throw new AuthException("Sign-in failed. Please check your credentials.");
        }

        return extractSession(resp);
    }

    // ── Sign Out ─────────────────────────────────────────────
    public void signOut() {
        if (accessToken != null) {
            try {
                Request req = new Request.Builder()
                    .url(supabaseUrl + "/auth/v1/logout")
                    .header("apikey", anonKey)
                    .header("Authorization", "Bearer " + accessToken)
                    .post(RequestBody.create("", JSON_TYPE))
                    .build();
                http.newCall(req).execute().close();
            } catch (IOException ignored) {}
        }
        accessToken = null;
        currentUser = null;
    }

    // ── Getters ──────────────────────────────────────────────
    public AuthUser getCurrentUser() { return currentUser; }
    public String getAccessToken()   { return accessToken; }
    public boolean isLoggedIn()      { return currentUser != null; }

    /** POST to Supabase REST API (not auth API) with the current access token. */
    public void restPost(String path, String bodyStr) throws IOException {
        RequestBody body = RequestBody.create(bodyStr, JSON_TYPE);
        Request req = new Request.Builder()
            .url(supabaseUrl + path)
            .header("apikey", anonKey)
            .header("Authorization", "Bearer " + accessToken)
            .header("Content-Type", "application/json")
            .header("Prefer", "resolution=merge-duplicates")  // upsert
            .post(body)
            .build();
        try (Response response = http.newCall(req).execute()) {
            System.out.println("[SupabaseAuth] REST POST " + path + " → " + response.code());
        }
    }

    // ── Internals ────────────────────────────────────────────
    private AuthUser extractSession(JsonObject resp) throws AuthException {
        accessToken = resp.get("access_token").getAsString();

        JsonObject userObj = resp.has("user") && resp.get("user").isJsonObject()
                ? resp.getAsJsonObject("user") : resp;

        String id    = userObj.get("id").getAsString();
        String email = userObj.get("email").getAsString();
        String name  = "";
        if (userObj.has("user_metadata") && !userObj.get("user_metadata").isJsonNull()) {
            JsonObject meta = userObj.getAsJsonObject("user_metadata");
            if (meta.has("full_name") && !meta.get("full_name").isJsonNull()) {
                name = meta.get("full_name").getAsString();
            }
        }
        currentUser = new AuthUser(id, email, name);
        return currentUser;
    }

    private JsonObject post(String path, String bodyStr, boolean withAuth) throws AuthException {
        RequestBody body = RequestBody.create(bodyStr, JSON_TYPE);
        Request.Builder rb = new Request.Builder()
            .url(supabaseUrl + path)
            .header("apikey", anonKey)
            .header("Content-Type", "application/json")
            .post(body);
        if (withAuth && accessToken != null) {
            rb.header("Authorization", "Bearer " + accessToken);
        }
        try (Response response = http.newCall(rb.build()).execute()) {
            String json = response.body() != null ? response.body().string() : "{}";
            System.out.println("[SupabaseAuth] " + path + " → " + json);
            return JsonParser.parseString(json).getAsJsonObject();
        } catch (IOException e) {
            throw new AuthException("Network error: " + e.getMessage());
        } catch (Exception e) {
            throw new AuthException("Unexpected error: " + e.getMessage());
        }
    }

    /**
     * Extracts an error message from a Supabase response, handling multiple formats:
     *  - {"error": "some string"}
     *  - {"error": {"message": "..."}}
     *  - {"msg": "...", "error_code": "..."}
     *  - {"error_description": "..."}
     * Returns null if no error is found.
     */
    private String extractError(JsonObject resp) {
        // Format 1: {"msg": "...", "error_code": "..."}
        if (resp.has("msg") && !resp.get("msg").isJsonNull()) {
            return resp.get("msg").getAsString();
        }
        // Format 2: {"error_description": "..."}
        if (resp.has("error_description") && !resp.get("error_description").isJsonNull()) {
            return resp.get("error_description").getAsString();
        }
        // Format 3: {"error": "string"} or {"error": {...}}
        if (resp.has("error") && !resp.get("error").isJsonNull()) {
            var errEl = resp.get("error");
            if (errEl.isJsonPrimitive()) {
                return errEl.getAsString();
            } else if (errEl.isJsonObject()) {
                JsonObject errObj = errEl.getAsJsonObject();
                if (errObj.has("message")) return errObj.get("message").getAsString();
                return errObj.toString();
            }
            return errEl.toString();
        }
        return null;
    }

    private static String escapeJson(String s) {
        if (s == null) return "";
        return s.replace("\\", "\\\\").replace("\"", "\\\"");
    }

    // ── Inner exception ──────────────────────────────────────
    public static class AuthException extends Exception {
        public AuthException(String message) { super(message); }
    }
}
