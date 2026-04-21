package splitease.controller;

import com.google.gson.*;
import okhttp3.*;
import splitease.auth.AuthUser;
import splitease.model.*;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;

/**
 * Supabase REST client — reads and writes groups/expenses for the logged-in user.
 * Uses the schema with: groups, group_members, expenses, expense_members, settlements.
 * Row Level Security ensures each user only sees their own data.
 */
public class SupabaseClient {

    private static final MediaType JSON_TYPE = MediaType.get("application/json; charset=utf-8");

    private final String supabaseUrl;
    private final String anonKey;
    private final OkHttpClient http = new OkHttpClient();
    private final String accessToken;
    private final AuthUser user;

    public SupabaseClient(AuthUser user, String accessToken) {
        this.user        = user;
        this.accessToken = accessToken;

        Properties props = loadConfig();
        this.supabaseUrl = props.getProperty("supabase.url", "").trim();
        this.anonKey     = props.getProperty("supabase.key", "").trim();

        if (supabaseUrl.isEmpty() || anonKey.isEmpty()) {
            System.err.println("[SupabaseClient] WARNING: config.properties not found or missing keys!");
        } else {
            System.out.println("[SupabaseClient] Ready — " + supabaseUrl);
        }
    }

    private static Properties loadConfig() {
        Properties props = new Properties();

        // 1. Try classpath first (works when run via run.ps1)
        try (InputStream is = SupabaseClient.class.getClassLoader()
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
                    return props;
                } catch (IOException ignored) {}
            }
        }
        return props;
    }

    // ── Groups ───────────────────────────────────────────────

    /**
     * Fetches all groups created by the logged-in user, with members and expenses.
     */
    public List<Group> fetchGroups() {
        List<Group> result = new ArrayList<>();
        try {
            // Fetch groups where this user is the creator OR a linked member
            // We do two queries and merge (Supabase REST doesn't support UNION directly)
            java.util.Set<String> seen = new java.util.HashSet<>();

            // 1. Groups created by this user
            JsonArray created = getArray("/rest/v1/groups?select=*&created_by=eq."
                    + user.getId() + "&order=created_at");
            // 2. Groups where this user is a member
            JsonArray memberOf = getArray("/rest/v1/groups?select=*&id=in."
                    + getMemberGroupIds() + "&order=created_at");

            // Merge, deduplicating by id
            JsonArray rows = new JsonArray();
            for (JsonElement el : created)  {
                String id = el.getAsJsonObject().get("id").getAsString();
                if (seen.add(id)) rows.add(el);
            }
            for (JsonElement el : memberOf) {
                String id = el.getAsJsonObject().get("id").getAsString();
                if (seen.add(id)) rows.add(el);
            }

            for (JsonElement el : rows) {
                JsonObject obj  = el.getAsJsonObject();
                String id       = obj.get("id").getAsString();
                String name     = obj.get("name").getAsString();
                String color    = obj.has("color") && !obj.get("color").isJsonNull()
                                  ? obj.get("color").getAsString() : "#378ADD";

                List<String>  members     = fetchMemberNames(id);
                List<Expense> expenses    = fetchExpenses(id, members);  // pass members as fallback
                List<DebtTransaction> stl = fetchSettlements(id);

                Group g = new Group(id, name, members, color);
                for (Expense exp : expenses) g.addExpense(exp);
                for (DebtTransaction s : stl) g.addSettlement(s);
                result.add(g);
            }
        } catch (Exception e) {
            System.err.println("[SupabaseClient] fetchGroups error: " + e.getMessage());
        }
        return result;
    }

    /**
     * Returns a Postgres array literal of group IDs where the current user
     * is a linked member, e.g. "(uuid1,uuid2)" or "(00000000-...)" if none.
     */
    private String getMemberGroupIds() {
        try {
            JsonArray rows = getArray("/rest/v1/group_members?select=group_id&user_id=eq." + user.getId());
            if (rows.size() == 0) return "(00000000-0000-0000-0000-000000000000)";
            StringBuilder sb = new StringBuilder("(");
            for (int i = 0; i < rows.size(); i++) {
                if (i > 0) sb.append(",");
                sb.append(rows.get(i).getAsJsonObject().get("group_id").getAsString());
            }
            sb.append(")");
            return sb.toString();
        } catch (Exception e) {
            return "(00000000-0000-0000-0000-000000000000)";
        }
    }

    /**
     * Claims any unlinked group_member rows whose display_name matches the
     * current user's name. Uses a SECURITY DEFINER RPC function to bypass RLS
     * (a direct PATCH can't see user_id=null rows due to SELECT policies).
     */
    public void linkCurrentUser() {
        try {
            // Call the Postgres function: link_me_to_groups()
            // It runs as the DB owner and uses auth.uid() internally.
            post("/rest/v1/rpc/link_me_to_groups", "{}");
            System.out.println("[SupabaseClient] linkCurrentUser RPC done for: " + user.getDisplayName());
        } catch (Exception e) {
            System.err.println("[SupabaseClient] linkCurrentUser warning: " + e.getMessage());
        }
    }

    /**
     * Creates a new group. The creator (logged-in user) is automatically added as the first member.
     * Returns the new group's UUID.
     */
    public String createGroup(String name, List<String> members, String color) throws Exception {
        // 1. Insert group row
        String groupBody = "{\"name\":\"" + esc(name) + "\","
                         + "\"color\":\"" + esc(color) + "\","
                         + "\"created_by\":\"" + user.getId() + "\"}";

        String groupResp = post("/rest/v1/groups", groupBody);
        JsonArray groupArr = JsonParser.parseString(groupResp).getAsJsonArray();
        if (groupArr.size() == 0) throw new Exception("Failed to create group.");
        String groupId = groupArr.get(0).getAsJsonObject().get("id").getAsString();

        // 2. Insert each member into group_members
        //    Current user gets user_id set; others are name-only (user_id = null)
        for (String memberName : members) {
            boolean isSelf = memberName.equalsIgnoreCase(user.getDisplayName());
            String memberBody;
            if (isSelf) {
                memberBody = "{\"group_id\":\"" + groupId + "\","
                           + "\"user_id\":\"" + user.getId() + "\","
                           + "\"display_name\":\"" + esc(memberName) + "\"}";
            } else {
                memberBody = "{\"group_id\":\"" + groupId + "\","
                           + "\"display_name\":\"" + esc(memberName) + "\"}";
            }
            post("/rest/v1/group_members", memberBody);
        }

        return groupId;
    }

    /**
     * Saves an expense + its per-member splits to Supabase.
     */
    public void createExpense(String groupId, String desc, double amount,
                              String paidBy, List<String> splitMembers, String category) throws Exception {
        // Determine if paidBy is the current user
        boolean paidBySelf     = paidBy.equalsIgnoreCase(user.getDisplayName());
        String  paidByUserId   = paidBySelf ? "\"" + user.getId() + "\"" : "null";
        double  sharePerPerson = amount / splitMembers.size();
        // Round to 2 decimal places
        sharePerPerson = Math.round(sharePerPerson * 100.0) / 100.0;

        // 1. Insert expense
        String expBody = "{\"group_id\":\"" + groupId + "\","
                       + "\"description\":\"" + esc(desc.isBlank() ? "Untitled Expense" : desc) + "\","
                       + "\"amount\":" + amount + ","
                       + "\"paid_by_user_id\":" + paidByUserId + ","
                       + "\"paid_by_name\":\"" + esc(paidBy) + "\","
                       + "\"category\":\"" + esc(category) + "\","
                       + "\"split_type\":\"equal\"}";

        String expResp = post("/rest/v1/expenses", expBody);
        JsonArray expArr = JsonParser.parseString(expResp).getAsJsonArray();
        if (expArr.size() == 0) throw new Exception("Failed to create expense.");
        String expenseId = expArr.get(0).getAsJsonObject().get("id").getAsString();

        // 2. Insert one expense_member row per split member
        for (String memberName : splitMembers) {
            boolean isSelf = memberName.equalsIgnoreCase(user.getDisplayName());
            String userId  = isSelf ? "\"" + user.getId() + "\"" : "null";
            String emBody  = "{\"expense_id\":\"" + expenseId + "\","
                           + "\"user_id\":" + userId + ","
                           + "\"display_name\":\"" + esc(memberName) + "\","
                           + "\"share_amount\":" + sharePerPerson + "}";
            post("/rest/v1/expense_members", emBody);
        }
    }

    /**
     * Records a settlement via the settle_debt RPC function.
     * Uses SECURITY DEFINER to bypass RLS so any group member can settle.
     */
    public void recordSettlement(String groupId, String from, String to, double amount) throws Exception {
        boolean fromIsSelf = from.equalsIgnoreCase(user.getDisplayName());
        boolean toIsSelf   = to.equalsIgnoreCase(user.getDisplayName());

        // Build the RPC call body — parameter names match the function signature
        String body = "{\"p_group_id\":\"" + groupId + "\","
                    + "\"p_from_user_id\":" + (fromIsSelf ? "\"" + user.getId() + "\"" : "null") + ","
                    + "\"p_from_name\":\"" + esc(from) + "\","
                    + "\"p_to_user_id\":" + (toIsSelf ? "\"" + user.getId() + "\"" : "null") + ","
                    + "\"p_to_name\":\"" + esc(to) + "\","
                    + "\"p_amount\":" + amount + "}";
        post("/rest/v1/rpc/settle_debt", body);
    }

    /**
     * Deletes a group and all related data (members, expenses, settlements).
     * Deletes child rows first to avoid foreign key violations.
     */
    public void deleteGroup(String groupId) throws Exception {
        // 1. Delete expense_members for all expenses in this group
        JsonArray expenses = getArray("/rest/v1/expenses?select=id&group_id=eq." + groupId);
        for (JsonElement el : expenses) {
            String expId = el.getAsJsonObject().get("id").getAsString();
            delete("/rest/v1/expense_members?expense_id=eq." + expId);
        }
        // 2. Delete expenses
        delete("/rest/v1/expenses?group_id=eq." + groupId);
        // 3. Delete group_members
        delete("/rest/v1/group_members?group_id=eq." + groupId);
        // 4. Delete settlements
        delete("/rest/v1/settlements?group_id=eq." + groupId);
        // 5. Delete the group itself
        delete("/rest/v1/groups?id=eq." + groupId);
        System.out.println("[SupabaseClient] Deleted group " + groupId);
    }

    // ── Private helpers ──────────────────────────────────────

    /** Returns the display_name strings for all members of a group. */
    private List<String> fetchMemberNames(String groupId) {
        List<String> names = new ArrayList<>();
        try {
            JsonArray rows = getArray(
                "/rest/v1/group_members?select=display_name&group_id=eq." + groupId);
            for (JsonElement el : rows)
                names.add(el.getAsJsonObject().get("display_name").getAsString());
        } catch (Exception e) {
            System.err.println("[SupabaseClient] fetchMemberNames error: " + e.getMessage());
        }
        return names;
    }

    /**
     * Fetches expenses for a group, reconstructing split members from expense_members.
     * If expense_members rows are missing (e.g. created before RLS was fixed),
     * falls back to the group's full member list so stats still calculate correctly.
     */
    private List<Expense> fetchExpenses(String groupId, List<String> groupMembers) {
        List<Expense> expenses = new ArrayList<>();
        try {
            JsonArray rows = getArray(
                "/rest/v1/expenses?select=*&group_id=eq." + groupId + "&order=created_at");
            for (JsonElement el : rows) {
                JsonObject obj  = el.getAsJsonObject();
                String expId    = obj.get("id").getAsString();
                String desc     = obj.has("description") && !obj.get("description").isJsonNull()
                                  ? obj.get("description").getAsString() : "Untitled Expense";
                double amount   = obj.get("amount").getAsDouble();
                String paidBy   = obj.get("paid_by_name").getAsString();
                String category = obj.has("category") && !obj.get("category").isJsonNull()
                                  ? obj.get("category").getAsString() : "Other";

                // Try to get the exact split members; fall back to all group members
                List<String> splitMembers = fetchExpenseMemberNames(expId);
                if (splitMembers.isEmpty()) {
                    splitMembers = groupMembers;  // fallback: treat as split among everyone
                    System.out.println("[SupabaseClient] No expense_members for " + expId
                            + ", falling back to group members: " + groupMembers);
                }

                expenses.add(new Expense(desc, amount, paidBy,
                        new EqualSplit(), splitMembers, category));
            }
        } catch (Exception e) {
            System.err.println("[SupabaseClient] fetchExpenses error: " + e.getMessage());
        }
        return expenses;
    }

    /** Returns display_name list for members of a specific expense. */
    private List<String> fetchExpenseMemberNames(String expenseId) {
        List<String> names = new ArrayList<>();
        try {
            JsonArray rows = getArray(
                "/rest/v1/expense_members?select=display_name&expense_id=eq." + expenseId);
            for (JsonElement el : rows) {
                JsonObject obj = el.getAsJsonObject();
                if (obj.has("display_name") && !obj.get("display_name").isJsonNull())
                    names.add(obj.get("display_name").getAsString());
            }
        } catch (Exception e) {
            System.err.println("[SupabaseClient] fetchExpenseMemberNames error: " + e.getMessage());
        }
        return names;
    }

    /** Fetches all settlements for a group. */
    private List<DebtTransaction> fetchSettlements(String groupId) {
        List<DebtTransaction> list = new ArrayList<>();
        try {
            JsonArray rows = getArray(
                "/rest/v1/settlements?select=from_name,to_name,amount&group_id=eq." + groupId);
            for (JsonElement el : rows) {
                JsonObject obj = el.getAsJsonObject();
                String from   = obj.get("from_name").getAsString();
                String to     = obj.get("to_name").getAsString();
                double amount = obj.get("amount").getAsDouble();
                list.add(new DebtTransaction(from, to, amount));
            }
        } catch (Exception e) {
            System.err.println("[SupabaseClient] fetchSettlements error: " + e.getMessage());
        }
        return list;
    }

    // ── HTTP helpers ─────────────────────────────────────────

    private JsonArray getArray(String path) throws IOException {
        Request req = authRequest().url(supabaseUrl + path).get().build();
        try (Response resp = http.newCall(req).execute()) {
            String json = resp.body() != null ? resp.body().string() : "[]";
            JsonElement el = JsonParser.parseString(json);
            return el.isJsonArray() ? el.getAsJsonArray() : new JsonArray();
        }
    }

    private String post(String path, String bodyStr) throws IOException {
        RequestBody rb = RequestBody.create(bodyStr, JSON_TYPE);
        Request req = authRequest()
            .url(supabaseUrl + path)
            .header("Prefer", "return=representation")
            .post(rb).build();
        try (Response resp = http.newCall(req).execute()) {
            String json = resp.body() != null ? resp.body().string() : "[]";
            System.out.println("[SupabaseClient] POST " + path + " → " + resp.code() + ": " + json);
            if (!resp.isSuccessful()) {
                throw new IOException("Supabase error (" + resp.code() + "): " + json);
            }
            return json;
        }
    }

    private void delete(String path) throws IOException {
        Request req = authRequest().url(supabaseUrl + path).delete().build();
        try (Response resp = http.newCall(req).execute()) {
            String json = resp.body() != null ? resp.body().string() : "";
            System.out.println("[SupabaseClient] DELETE " + path + " → " + resp.code());
            if (!resp.isSuccessful()) {
                throw new IOException("Supabase delete error (" + resp.code() + "): " + json);
            }
        }
    }

    private void patch(String path, String bodyStr) throws IOException {
        RequestBody rb = RequestBody.create(bodyStr, JSON_TYPE);
        Request req = authRequest()
            .url(supabaseUrl + path)
            .patch(rb).build();
        try (Response resp = http.newCall(req).execute()) {
            System.out.println("[SupabaseClient] PATCH " + path + " → " + resp.code());
            if (!resp.isSuccessful()) {
                String json = resp.body() != null ? resp.body().string() : "";
                throw new IOException("Supabase patch error (" + resp.code() + "): " + json);
            }
        }
    }

    private Request.Builder authRequest() {
        return new Request.Builder()
            .header("apikey", anonKey)
            .header("Authorization", "Bearer " + accessToken)
            .header("Content-Type", "application/json");
    }

    private static String esc(String s) {
        if (s == null) return "";
        return s.replace("\\", "\\\\").replace("\"", "\\\"");
    }
}
