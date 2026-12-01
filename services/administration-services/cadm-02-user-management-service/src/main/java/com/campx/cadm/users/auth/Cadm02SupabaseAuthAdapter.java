package com.campx.cadm.users.auth;

import com.campx.logger.CampXLogger;
import com.campx.logger.CampXLoggerFactory;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * CADM-02-US-014 / US-023 / US-024 Supabase Auth Admin adapter (server-side only).
 * Invite / create / find / deactivate (ban) / reactivate (unban) via Admin API.
 * Session revocation remains NOT_SUPPORTED (Admin signOut requires caller JWT; no approved sessions purge).
 * Credentials from {@code CAMPX_SUPABASE_URL} + {@code CAMPX_SUPABASE_SERVICE_ROLE_KEY} — never logged.
 * DEV default: capture mode (no live Auth HTTP) unless {@code CAMPX_CADM02_AUTH_LIVE=true}.
 */
public class Cadm02SupabaseAuthAdapter {

    private static final CampXLogger logger = CampXLoggerFactory.getLogger(Cadm02SupabaseAuthAdapter.class);
    private static final Pattern UUID_IN_JSON = Pattern.compile(
            "\"id\"\\s*:\\s*\"([0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12})\"");

    private final String baseUrl;
    private final String serviceRoleKey;
    private final boolean liveInviteEnabled;

    public Cadm02SupabaseAuthAdapter() {
        this(System.getenv("CAMPX_SUPABASE_URL"),
                System.getenv("CAMPX_SUPABASE_SERVICE_ROLE_KEY"),
                "true".equalsIgnoreCase(System.getenv("CAMPX_CADM02_AUTH_LIVE")));
    }

    public Cadm02SupabaseAuthAdapter(String baseUrl, String serviceRoleKey, boolean liveInviteEnabled) {
        this.baseUrl = baseUrl == null ? null : baseUrl.trim().replaceAll("/+$", "");
        this.serviceRoleKey = serviceRoleKey == null ? null : serviceRoleKey.trim();
        this.liveInviteEnabled = liveInviteEnabled;
    }

    public boolean isConfigured() {
        return baseUrl != null && !baseUrl.isEmpty()
                && serviceRoleKey != null && !serviceRoleKey.isEmpty();
    }

    /** Truthful capability report for UI (never invent support). */
    public Map<String, Object> capabilities() {
        Map<String, Object> out = new LinkedHashMap<String, Object>();
        out.put("invitation", "SUPPORTED");
        out.put("createUser", "SUPPORTED");
        out.put("findByEmail", "SUPPORTED");
        out.put("resendInvitation", "NOT_SUPPORTED");
        // Platform Admin updateUserById ban_duration / none — verified against Supabase Auth Admin docs.
        out.put("deactivate", "SUPPORTED");
        out.put("reactivate", "SUPPORTED");
        // Admin signOut needs a user JWT; no approved auth.sessions purge contract in CADM-02.
        out.put("sessionRevocation", "NOT_SUPPORTED");
        out.put("tokenRefreshMaxDelay", "NOT_VERIFIED");
        out.put("liveInviteEnabled", Boolean.valueOf(liveInviteEnabled));
        out.put("devDeliveryMode", liveInviteEnabled ? "LIVE_RISK" : "CAPTURED");
        out.put("configured", Boolean.valueOf(isConfigured()));
        out.put("credentialLocation", "server-env-only");
        out.put("deactivateMechanism", "ban_duration");
        out.put("reactivateMechanism", "ban_duration=none");
        out.put("timingNote", "Ban blocks new sign-in and refresh; existing access tokens remain until expiry. Never Immediate.");
        return out;
    }

    public AuthResult invite(String email, String displayName, String idempotencyRef) {
        return inviteOrCreate(email, displayName, idempotencyRef, false);
    }

    /** Admin create fallback (Step 0): same DEV capture rules as invite. */
    public AuthResult createUser(String email, String displayName, String idempotencyRef) {
        return inviteOrCreate(email, displayName, idempotencyRef, true);
    }

    public AuthResult findByEmail(String email, String idempotencyRef) {
        if (email == null || email.trim().isEmpty()) {
            return AuthResult.fail("CADM02_AUTH_VALIDATION", "email is required");
        }
        String normalized = email.trim().toLowerCase();
        if (!liveInviteEnabled) {
            Map<String, Object> data = new LinkedHashMap<String, Object>();
            data.put("found", Boolean.FALSE);
            data.put("lookupMode", "CAPTURED");
            data.put("idempotencyRef", idempotencyRef);
            data.put("emailRefHash", Integer.toHexString(normalized.hashCode()));
            return AuthResult.ok("CADM02_AUTH_CAPTURED", "Find-by-email captured; no live Auth call.", data);
        }
        if (!isConfigured()) {
            return AuthResult.fail("CADM02_AUTH_ADMIN_UNAVAILABLE",
                    "Supabase Auth admin credential is not configured on the service.");
        }
        Map<String, Object> existing = findUserByEmail(normalized);
        Map<String, Object> data = new LinkedHashMap<String, Object>();
        data.put("idempotencyRef", idempotencyRef);
        if (existing == null || existing.get("userId") == null) {
            data.put("found", Boolean.FALSE);
            return AuthResult.ok("CADM02_AUTH_NOT_FOUND", "No Auth user matched the reference.", data);
        }
        data.put("found", Boolean.TRUE);
        data.put("userId", existing.get("userId"));
        return AuthResult.ok("CADM02_AUTH_FOUND", "Auth user located.", data);
    }

    private AuthResult inviteOrCreate(String email, String displayName, String idempotencyRef, boolean adminCreate) {
        if (email == null || email.trim().isEmpty()) {
            return AuthResult.fail("CADM02_AUTH_VALIDATION", "email is required");
        }
        String normalized = email.trim().toLowerCase();
        if (!liveInviteEnabled) {
            logger.info("CADM-02 Auth {} captured (DEV) idem={} configured={}",
                    adminCreate ? "createUser" : "invite",
                    safeIdem(idempotencyRef), Boolean.valueOf(isConfigured()));
            Map<String, Object> data = new LinkedHashMap<String, Object>();
            data.put("invitationStatus", "CAPTURED");
            data.put("notificationDeferred", Boolean.TRUE);
            data.put("idempotencyRef", idempotencyRef);
            data.put("emailRefHash", Integer.toHexString(normalized.hashCode()));
            data.put("path", adminCreate ? "adminCreate" : "invite");
            return AuthResult.ok("CADM02_AUTH_CAPTURED", "Invitation captured; no live email sent.", data);
        }
        if (!isConfigured()) {
            return AuthResult.fail("CADM02_AUTH_ADMIN_UNAVAILABLE",
                    "Supabase Auth admin credential is not configured on the service.");
        }
        try {
            Map<String, Object> existing = findUserByEmail(normalized);
            if (existing != null && existing.get("userId") != null) {
                existing.put("invitationStatus", "LINKED_EXISTING");
                existing.put("idempotencyRef", idempotencyRef);
                existing.put("notificationDeferred", Boolean.TRUE);
                return AuthResult.ok("CADM02_AUTH_LINKED", "Existing Auth user linked.", existing);
            }
            Map<String, Object> created = adminCreate
                    ? createAuthUser(normalized, displayName)
                    : inviteUser(normalized, displayName);
            created.put("invitationStatus", adminCreate ? "CREATED" : "SENT");
            created.put("idempotencyRef", idempotencyRef);
            created.put("notificationDeferred", Boolean.TRUE);
            created.remove("email");
            return AuthResult.ok(adminCreate ? "CADM02_AUTH_CREATED" : "CADM02_AUTH_INVITED",
                    adminCreate ? "Auth user created via Admin API." : "Invitation submitted to Auth Admin.",
                    created);
        } catch (RuntimeException ex) {
            logger.warn("CADM-02 Auth {} failed code-path idem={}",
                    adminCreate ? "createUser" : "invite", safeIdem(idempotencyRef));
            return AuthResult.fail(adminCreate ? "CADM02_AUTH_CREATE_FAILED" : "CADM02_AUTH_INVITE_FAILED",
                    "Invitation could not be completed. Retry with the same reference.");
        }
    }

    public AuthResult resendInvitation(String email, String idempotencyRef) {
        return unsupported("resendInvitation", idempotencyRef);
    }

    /**
     * Deactivate via Auth Admin ban ({@code ban_duration=876000h}).
     * Does not revoke existing access tokens immediately (sessionRevocation NOT_SUPPORTED).
     */
    public AuthResult deactivate(String userId, String idempotencyRef) {
        return banOrUnban(userId, idempotencyRef, true);
    }

    /** Reactivate via Auth Admin unban ({@code ban_duration=none}). */
    public AuthResult reactivate(String userId, String idempotencyRef) {
        return banOrUnban(userId, idempotencyRef, false);
    }

    public AuthResult revokeSessions(String userId, String idempotencyRef) {
        return unsupported("sessionRevocation", idempotencyRef);
    }

    private AuthResult banOrUnban(String userId, String idempotencyRef, boolean ban) {
        if (userId == null || userId.trim().isEmpty()) {
            return AuthResult.fail("CADM02_AUTH_VALIDATION", "userId is required");
        }
        String uid = userId.trim();
        String op = ban ? "deactivate" : "reactivate";
        if (!liveInviteEnabled) {
            logger.info("CADM-02 Auth {} captured (DEV) idem={} configured={}",
                    op, safeIdem(idempotencyRef), Boolean.valueOf(isConfigured()));
            Map<String, Object> data = new LinkedHashMap<String, Object>();
            data.put("operation", op);
            data.put("idempotencyRef", idempotencyRef);
            data.put("userId", uid);
            data.put("banDuration", ban ? "876000h" : "none");
            data.put("sessionRevocation", "NOT_SUPPORTED");
            data.put("timingNote", "Captured Auth lifecycle; no live ban applied. Never Immediate.");
            data.put("path", "CAPTURED");
            return AuthResult.ok(ban ? "CADM02_AUTH_DEACTIVATE_CAPTURED" : "CADM02_AUTH_REACTIVATE_CAPTURED",
                    ban ? "Deactivate captured; no live ban applied."
                            : "Reactivate captured; no live unban applied.",
                    data);
        }
        if (!isConfigured()) {
            return AuthResult.fail("CADM02_AUTH_ADMIN_UNAVAILABLE",
                    "Supabase Auth admin credential is not configured on the service.");
        }
        try {
            String body = ban
                    ? "{\"ban_duration\":\"876000h\"}"
                    : "{\"ban_duration\":\"none\"}";
            HttpResult result = exchange("PUT", baseUrl + "/auth/v1/admin/users/" + uid, body);
            if (result.status >= 200 && result.status < 300) {
                Map<String, Object> data = new LinkedHashMap<String, Object>();
                data.put("operation", op);
                data.put("idempotencyRef", idempotencyRef);
                data.put("userId", uid);
                data.put("banDuration", ban ? "876000h" : "none");
                data.put("sessionRevocation", "NOT_SUPPORTED");
                data.put("timingNote",
                        "Ban blocks new sign-in and token refresh; existing access tokens remain until expiry. Never Immediate.");
                data.put("path", "LIVE");
                return AuthResult.ok(ban ? "CADM02_AUTH_DEACTIVATED" : "CADM02_AUTH_REACTIVATED",
                        ban ? "Auth user banned via Admin API." : "Auth user unbanned via Admin API.",
                        data);
            }
            logger.warn("CADM-02 Auth {} failed status={} idem={}", op, Integer.valueOf(result.status), safeIdem(idempotencyRef));
            return AuthResult.fail(ban ? "CADM02_AUTH_DEACTIVATE_FAILED" : "CADM02_AUTH_REACTIVATE_FAILED",
                    "Authentication lifecycle could not be completed. Retry with the same reference.");
        } catch (RuntimeException ex) {
            logger.warn("CADM-02 Auth {} failed code-path idem={}", op, safeIdem(idempotencyRef));
            return AuthResult.fail(ban ? "CADM02_AUTH_DEACTIVATE_FAILED" : "CADM02_AUTH_REACTIVATE_FAILED",
                    "Authentication lifecycle could not be completed. Retry with the same reference.");
        }
    }

    private AuthResult unsupported(String op, String idempotencyRef) {
        Map<String, Object> data = new LinkedHashMap<String, Object>();
        data.put("operation", op);
        data.put("idempotencyRef", idempotencyRef);
        data.put("capability", "NOT_SUPPORTED");
        return AuthResult.unsupported("CADM02_AUTH_UNSUPPORTED",
                "This authentication operation is not supported by the verified Auth adapter.", data);
    }

    private Map<String, Object> inviteUser(String email, String displayName) {
        String body = "{\"email\":\"" + escape(email) + "\""
                + (displayName == null || displayName.trim().isEmpty()
                ? ""
                : ",\"data\":{\"full_name\":\"" + escape(displayName.trim()) + "\",\"cadm02_invite\":true}")
                + "}";
        HttpResult result = exchange("POST", baseUrl + "/auth/v1/invite", body);
        if (result.status >= 200 && result.status < 300) {
            UUID id = extractUuid(result.body);
            if (id == null) {
                throw new IllegalStateException("invite parse");
            }
            Map<String, Object> out = new LinkedHashMap<String, Object>();
            out.put("userId", id.toString());
            return out;
        }
        throw new IllegalStateException("invite failed status=" + result.status);
    }

    private Map<String, Object> createAuthUser(String email, String displayName) {
        String body = "{\"email\":\"" + escape(email) + "\",\"email_confirm\":false"
                + (displayName == null || displayName.trim().isEmpty()
                ? ""
                : ",\"user_metadata\":{\"full_name\":\"" + escape(displayName.trim()) + "\",\"cadm02_invite\":true}")
                + "}";
        HttpResult result = exchange("POST", baseUrl + "/auth/v1/admin/users", body);
        if (result.status >= 200 && result.status < 300) {
            UUID id = extractUuid(result.body);
            if (id == null) {
                throw new IllegalStateException("create parse");
            }
            Map<String, Object> out = new LinkedHashMap<String, Object>();
            out.put("userId", id.toString());
            return out;
        }
        throw new IllegalStateException("create failed status=" + result.status);
    }

    private Map<String, Object> findUserByEmail(String email) {
        String url = baseUrl + "/auth/v1/admin/users?page=1&per_page=50&email=" + urlEncode(email);
        HttpResult result = exchange("GET", url, null);
        if (result.status < 200 || result.status >= 300) {
            return null;
        }
        if (!result.body.toLowerCase().contains(email.toLowerCase())) {
            return null;
        }
        UUID id = extractUuid(result.body);
        if (id == null) {
            return null;
        }
        Map<String, Object> out = new LinkedHashMap<String, Object>();
        out.put("userId", id.toString());
        return out;
    }

    private HttpResult exchange(String method, String url, String body) {
        HttpURLConnection conn = null;
        try {
            conn = (HttpURLConnection) new URL(url).openConnection();
            conn.setRequestMethod(method);
            conn.setConnectTimeout(15000);
            conn.setReadTimeout(30000);
            conn.setRequestProperty("apikey", serviceRoleKey);
            conn.setRequestProperty("Authorization", "Bearer " + serviceRoleKey);
            conn.setRequestProperty("Content-Type", "application/json");
            if (body != null) {
                conn.setDoOutput(true);
                byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
                conn.setFixedLengthStreamingMode(bytes.length);
                OutputStream os = conn.getOutputStream();
                os.write(bytes);
                os.close();
            }
            int status = conn.getResponseCode();
            InputStream in = status >= 400 ? conn.getErrorStream() : conn.getInputStream();
            String resp = readFully(in);
            return new HttpResult(status, resp == null ? "" : resp);
        } catch (Exception e) {
            logger.warn("CADM-02 Auth HTTP exchange failed method={}", method);
            return new HttpResult(599, "");
        } finally {
            if (conn != null) {
                conn.disconnect();
            }
        }
    }

    private static String readFully(InputStream in) throws Exception {
        if (in == null) return "";
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        byte[] buf = new byte[4096];
        int n;
        while ((n = in.read(buf)) >= 0) {
            if (n > 0) bos.write(buf, 0, n);
        }
        in.close();
        return bos.toString("UTF-8");
    }

    private static UUID extractUuid(String json) {
        if (json == null) return null;
        Matcher m = UUID_IN_JSON.matcher(json);
        if (m.find()) {
            return UUID.fromString(m.group(1));
        }
        return null;
    }

    private static String escape(String s) {
        return s.replace("\\", "\\\\").replace("\"", "\\\"");
    }

    private static String urlEncode(String s) {
        try {
            return java.net.URLEncoder.encode(s, "UTF-8");
        } catch (Exception e) {
            return s;
        }
    }

    private static String safeIdem(String idem) {
        if (idem == null || idem.trim().isEmpty()) return "-";
        String t = idem.trim();
        return t.length() <= 12 ? t : t.substring(0, 12);
    }

    /** Never expose the service role in toString / diagnostics. */
    @Override
    public String toString() {
        return "Cadm02SupabaseAuthAdapter{configured=" + isConfigured()
                + ", liveInviteEnabled=" + liveInviteEnabled
                + ", baseUrlSet=" + (baseUrl != null && !baseUrl.isEmpty())
                + ", keySet=" + (serviceRoleKey != null && !serviceRoleKey.isEmpty()) + "}";
    }

    private static final class HttpResult {
        final int status;
        final String body;

        HttpResult(int status, String body) {
            this.status = status;
            this.body = body;
        }
    }

    public static final class AuthResult {
        public final boolean success;
        public final boolean unsupported;
        public final String code;
        public final String detail;
        public final Map<String, Object> data;

        private AuthResult(boolean success, boolean unsupported, String code, String detail, Map<String, Object> data) {
            this.success = success;
            this.unsupported = unsupported;
            this.code = code;
            this.detail = detail;
            this.data = data == null ? new LinkedHashMap<String, Object>() : data;
        }

        public static AuthResult ok(String code, String detail, Map<String, Object> data) {
            return new AuthResult(true, false, code, detail, data);
        }

        public static AuthResult fail(String code, String detail) {
            return new AuthResult(false, false, code, detail, null);
        }

        public static AuthResult unsupported(String code, String detail, Map<String, Object> data) {
            return new AuthResult(false, true, code, detail, data);
        }
    }
}
