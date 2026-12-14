package com.campx.gateway.security;

import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * In-memory, per-Gateway-instance token-bucket rate limiter.
 * <p>
 * Keys are {@code tenant|user|routeGroup} using only Gateway-verified identity
 * (never a client-supplied header). Idle buckets expire and are evicted so memory
 * stays bounded. Because the store is in-process only, each Gateway JVM enforces
 * its own counters (not shared across instances) — documented limitation.
 * </p>
 * <p>
 * Data-movement groups ({@code acd01-bulk}, {@code cadm08-import},
 * {@code cadm08-export}, {@code cadm08-connection-test}) fail closed if state
 * cannot be evaluated. Non-data-movement groups (legacy CADM-01…CADM-08 desk
 * traffic) fail open on evaluation errors so ordinary screens stay available.
 * </p>
 */
public final class GatewayRateLimiter {

    public static final String PROP_ENABLED = "campx.gateway.rateLimit.enabled";
    public static final String PROP_WINDOW_MS = "campx.gateway.rateLimit.windowMs";
    public static final String PROP_DEFAULT = "campx.gateway.rateLimit.defaultPerWindow";
    public static final String PROP_PREFIX = "campx.gateway.rateLimit.";
    public static final String PROP_IDLE_TTL_MS = "campx.gateway.rateLimit.idleTtlMs";
    public static final String PROP_MAX_KEYS = "campx.gateway.rateLimit.maxKeys";

    public static final String ENV_ENABLED = "CAMPX_GATEWAY_RATE_LIMIT_ENABLED";
    public static final String ENV_WINDOW_MS = "CAMPX_GATEWAY_RATE_LIMIT_WINDOW_MS";
    public static final String ENV_DEFAULT = "CAMPX_GATEWAY_RATE_LIMIT_DEFAULT";
    public static final String ENV_IDLE_TTL_MS = "CAMPX_GATEWAY_RATE_LIMIT_IDLE_TTL_MS";
    public static final String ENV_MAX_KEYS = "CAMPX_GATEWAY_RATE_LIMIT_MAX_KEYS";

    /** Legacy college-desk groups (unchanged path mapping; not newly limited by Prompt 6). */
    private static final String[] LEGACY_CADM_GROUPS = {
            "cadm01", "cadm02", "cadm03", "cadm04", "cadm05", "cadm06", "cadm07", "cadm08"
    };

    /** Data-movement groups introduced / hardened for Prompt 6. */
    public static final String GROUP_ACD01_BULK = "acd01-bulk";
    public static final String GROUP_CADM08_IMPORT = "cadm08-import";
    public static final String GROUP_CADM08_EXPORT = "cadm08-export";
    public static final String GROUP_CADM08_CONNECTION_TEST = "cadm08-connection-test";
    public static final String GROUP_TIMETABLE_BULK = "timetable-bulk";
    public static final String GROUP_HRM02_BULK = "hrm02-bulk";
    public static final String GROUP_HRM03_BULK = "hrm03-bulk";
    public static final String GROUP_HRM05 = "hrm05";
    public static final String GROUP_HRM06_PUBLIC = "hrm06-public";
    public static final String GROUP_HRM06_INTERNAL = "hrm06-internal";
    public static final String GROUP_HRM07 = "hrm07";
    public static final String GROUP_HRM07_VERIFY = "hrm07-verify";
    public static final String GROUP_HRM08 = "hrm08";
    public static final String GROUP_HRM08_EXPORT = "hrm08-export";

    private static final String[] DATA_MOVEMENT_GROUPS = {
            GROUP_ACD01_BULK, GROUP_CADM08_IMPORT, GROUP_CADM08_EXPORT, GROUP_CADM08_CONNECTION_TEST, GROUP_TIMETABLE_BULK, GROUP_HRM02_BULK, GROUP_HRM03_BULK, GROUP_HRM05, GROUP_HRM06_PUBLIC, GROUP_HRM06_INTERNAL, GROUP_HRM07, GROUP_HRM07_VERIFY, GROUP_HRM08, GROUP_HRM08_EXPORT
    };

    private final boolean enabled;
    private final long windowMs;
    private final int defaultLimit;
    private final long idleTtlMs;
    private final int maxKeys;
    private final Map<String, GroupSpec> groups;
    private final ConcurrentHashMap<String, TokenBucket> buckets = new ConcurrentHashMap<String, TokenBucket>();

    public GatewayRateLimiter() {
        this(loadFromEnvironment());
    }

    public GatewayRateLimiter(Settings settings) {
        this.enabled = settings.enabled;
        this.windowMs = settings.windowMs;
        this.defaultLimit = settings.defaultLimit;
        this.idleTtlMs = settings.idleTtlMs;
        this.maxKeys = settings.maxKeys;
        this.groups = Collections.unmodifiableMap(new HashMap<String, GroupSpec>(settings.groups));
    }

    /**
     * Backward-compatible constructor used by existing CADM-05/CADM-06 tests.
     * Maps each integer limit to a token bucket with {@code burst = limit} and
     * refill rate {@code limit} tokens per {@code windowMs}.
     */
    public GatewayRateLimiter(boolean enabled, long windowMs, int defaultLimit, Map<String, Integer> groupLimits) {
        this(fromLegacyLimits(enabled, windowMs, defaultLimit, groupLimits, 300_000L, 10_000));
    }

    public static Settings loadFromEnvironment() {
        boolean enabled = parseBoolean(firstNonBlank(
                System.getProperty(PROP_ENABLED),
                System.getenv(ENV_ENABLED)), true);
        long windowMs = parseLong(firstNonBlank(
                System.getProperty(PROP_WINDOW_MS),
                System.getenv(ENV_WINDOW_MS)), 60_000L);
        int defaultLimit = parseInt(firstNonBlank(
                System.getProperty(PROP_DEFAULT),
                System.getenv(ENV_DEFAULT)), 120);
        long idleTtlMs = parseLong(firstNonBlank(
                System.getProperty(PROP_IDLE_TTL_MS),
                System.getenv(ENV_IDLE_TTL_MS)), 300_000L);
        int maxKeys = parseInt(firstNonBlank(
                System.getProperty(PROP_MAX_KEYS),
                System.getenv(ENV_MAX_KEYS)), 10_000);

        Map<String, GroupSpec> groups = new HashMap<String, GroupSpec>();

        for (int i = 0; i < LEGACY_CADM_GROUPS.length; i++) {
            String group = LEGACY_CADM_GROUPS[i];
            int limit = readIntProp(group, defaultLimit);
            groups.put(group, GroupSpec.legacy(group, limit, windowMs));
        }

        // Agent defaults for data-movement (pending owner confirmation) — see defaults report.
        // acd01-bulk: measured ~6.4 s / 25-row validate under 10_000 ms Gateway course timeout →
        // conservatively 6 requests / minute, burst 2.
        groups.put(GROUP_ACD01_BULK, readDataMovementGroup(
                GROUP_ACD01_BULK, 6, 2, windowMs));
        groups.put(GROUP_CADM08_IMPORT, readDataMovementGroup(
                GROUP_CADM08_IMPORT, 10, 3, windowMs));
        groups.put(GROUP_CADM08_EXPORT, readDataMovementGroup(
                GROUP_CADM08_EXPORT, 10, 3, windowMs));
        groups.put(GROUP_CADM08_CONNECTION_TEST, readDataMovementGroup(
                GROUP_CADM08_CONNECTION_TEST, 20, 5, windowMs));
        groups.put(GROUP_TIMETABLE_BULK, readDataMovementGroup(
                GROUP_TIMETABLE_BULK, 10, 3, windowMs));
        groups.put(GROUP_HRM02_BULK, readDataMovementGroup(
                GROUP_HRM02_BULK, 10, 3, windowMs));
        groups.put(GROUP_HRM05, readDataMovementGroup(
                GROUP_HRM05, 60, 20, windowMs));
        groups.put(GROUP_HRM06_PUBLIC, readDataMovementGroup(
                GROUP_HRM06_PUBLIC, 30, 10, windowMs));
        groups.put(GROUP_HRM06_INTERNAL, readDataMovementGroup(
                GROUP_HRM06_INTERNAL, 60, 20, windowMs));
        groups.put(GROUP_HRM07, readDataMovementGroup(
                GROUP_HRM07, 60, 20, windowMs));
        // Owner-locked Step 0 Decision #3: 15 req/min, burst 5, keyed per client IP
        groups.put(GROUP_HRM07_VERIFY, readDataMovementGroup(
                GROUP_HRM07_VERIFY, 15, 5, windowMs));
        // Owner-locked G0 Decision #5: hrm08 = 60 req/min (burst 20), hrm08-export = 10 req/min (burst 3)
        groups.put(GROUP_HRM08, readDataMovementGroup(
                GROUP_HRM08, 60, 20, windowMs));
        groups.put(GROUP_HRM08_EXPORT, readDataMovementGroup(
                GROUP_HRM08_EXPORT, 10, 3, windowMs));

        return new Settings(enabled, windowMs, defaultLimit, idleTtlMs, maxKeys, groups);
    }

    private static Settings fromLegacyLimits(
            boolean enabled, long windowMs, int defaultLimit,
            Map<String, Integer> groupLimits, long idleTtlMs, int maxKeys) {
        Map<String, GroupSpec> groups = new HashMap<String, GroupSpec>();
        if (groupLimits != null) {
            for (Map.Entry<String, Integer> e : groupLimits.entrySet()) {
                int limit = e.getValue() != null ? e.getValue().intValue() : defaultLimit;
                groups.put(e.getKey(), GroupSpec.legacy(e.getKey(), limit, windowMs));
            }
        }
        return new Settings(enabled, windowMs, defaultLimit, idleTtlMs, maxKeys, groups);
    }

    private static GroupSpec readDataMovementGroup(
            String name, int defaultRatePerMinute, int defaultBurst, long windowMs) {
        int ratePerMinute = readIntProp(name, defaultRatePerMinute);
        int burst = readIntProp(name + ".burst", defaultBurst);
        boolean dataMovement = parseBoolean(firstNonBlank(
                System.getProperty(PROP_PREFIX + name + ".dataMovement"),
                System.getenv(envKey(name + "_DATA_MOVEMENT"))), true);
        return GroupSpec.dataMovement(name, ratePerMinute, burst, windowMs, dataMovement);
    }

    private static int readIntProp(String groupOrSuffix, int fallback) {
        String prop = System.getProperty(PROP_PREFIX + groupOrSuffix);
        String env = System.getenv(envKey(groupOrSuffix));
        return parseInt(firstNonBlank(prop, env), fallback);
    }

    private static String envKey(String groupOrSuffix) {
        return "CAMPX_GATEWAY_RATE_LIMIT_"
                + groupOrSuffix.toUpperCase(Locale.ROOT).replace('-', '_').replace('.', '_');
    }

    /**
     * Maps a request path to a rate-limit route group, or {@code null} if unlimited.
     * Data-movement paths are matched before legacy CADM-08 desk prefix.
     */
    public static String resolveRouteGroup(String path) {
        if (path == null) {
            return null;
        }
        if (path.startsWith("/api/v1/courses/bulk/")
                || path.startsWith("/api/v1/academics/courses/bulk/")) {
            return GROUP_ACD01_BULK;
        }
        if (path.equals("/api/v1/cadm/08/fixture/import")
                || path.startsWith("/api/v1/cadm/08/fixture/import/")
                || path.equals("/api/v1/cadm/08/intake/validate")
                || path.startsWith("/api/v1/cadm/08/intake/validate/")) {
            return GROUP_CADM08_IMPORT;
        }
        if (path.equals("/api/v1/cadm/08/export")
                || path.startsWith("/api/v1/cadm/08/export/")
                || path.equals("/api/v1/cadm/08/export/status")
                || path.startsWith("/api/v1/cadm/08/export/status/")) {
            // /export/status is under /export/ prefix — covered by startsWith("/export/")
            return GROUP_CADM08_EXPORT;
        }
        if (path.equals("/api/v1/cadm/08/connector/test")
                || path.startsWith("/api/v1/cadm/08/connector/test/")) {
            return GROUP_CADM08_CONNECTION_TEST;
        }
        if ((path.startsWith("/api/v1/timetables/") || path.startsWith("/api/v1/academics/timetables/"))
                && path.contains("/entries/bulk")) {
            return GROUP_TIMETABLE_BULK;
        }
        if (path.startsWith("/api/v1/hrm/02/")
                && (path.contains(":bulk") || path.contains("opening-import") || path.contains(":batch"))) {
            return GROUP_HRM02_BULK;
        }
        if (path.startsWith("/api/v1/hrm/03/")
                && (path.contains(":bulk") || path.contains(":batch") || path.contains("/daily-records/generate") || path.contains("/reconciliation/run") || path.contains("/summaries/rebuild"))) {
            return GROUP_HRM03_BULK;
        }
        if (path.equals("/api/v1/hrm/05") || path.startsWith("/api/v1/hrm/05/")) {
            return GROUP_HRM05;
        }
        if (path.startsWith("/api/v1/hrm/06/public/") || path.startsWith("/api/v1/hrm/06/candidate/")) {
            return GROUP_HRM06_PUBLIC;
        }
        if (path.equals("/api/v1/hrm/06") || path.startsWith("/api/v1/hrm/06/")) {
            return GROUP_HRM06_INTERNAL;
        }
        if (path.equals("/api/v1/hrm/07/public/verify-letter") || path.startsWith("/api/v1/hrm/07/public/verify-letter/")) {
            return GROUP_HRM07_VERIFY;
        }
        if (path.equals("/api/v1/hrm/07") || path.startsWith("/api/v1/hrm/07/")) {
            return GROUP_HRM07;
        }
        if (path.startsWith("/api/v1/hrm/08/exports")
                || path.startsWith("/api/v1/hrm/08/statutory")
                || (path.startsWith("/api/v1/hrm/08/reports/") && path.contains("/export"))) {
            return GROUP_HRM08_EXPORT;
        }
        if (path.equals("/api/v1/hrm/08") || path.startsWith("/api/v1/hrm/08/")) {
            return GROUP_HRM08;
        }
        if (path.startsWith("/api/v1/cadm/01")) {
            return "cadm01";
        }
        if (path.startsWith("/api/v1/cadm/02")) {
            return "cadm02";
        }
        if (path.startsWith("/api/v1/cadm/03")) {
            return "cadm03";
        }
        if (path.startsWith("/api/v1/cadm/04")) {
            return "cadm04";
        }
        if (path.startsWith("/api/v1/cadm/05")) {
            return "cadm05";
        }
        if (path.startsWith("/api/v1/cadm/06")) {
            return "cadm06";
        }
        if (path.startsWith("/api/v1/cadm/07")) {
            return "cadm07";
        }
        if (path.startsWith("/api/v1/cadm/08")) {
            return "cadm08";
        }
        return null;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public long getWindowMs() {
        return windowMs;
    }

    public long getIdleTtlMs() {
        return idleTtlMs;
    }

    public int getMaxKeys() {
        return maxKeys;
    }

    public GroupSpec getGroup(String routeGroup) {
        if (routeGroup == null) {
            return null;
        }
        return groups.get(routeGroup);
    }

    /** Operator view: configured group names and whether each is data-movement. */
    public Map<String, Object> describeActiveGroups() {
        Map<String, Object> out = new LinkedHashMap<String, Object>();
        out.put("enabled", Boolean.valueOf(enabled));
        out.put("idleTtlMs", Long.valueOf(idleTtlMs));
        out.put("maxKeys", Integer.valueOf(maxKeys));
        out.put("bucketCount", Integer.valueOf(buckets.size()));
        Map<String, Object> groupMap = new LinkedHashMap<String, Object>();
        for (Map.Entry<String, GroupSpec> e : groups.entrySet()) {
            GroupSpec g = e.getValue();
            Map<String, Object> row = new LinkedHashMap<String, Object>();
            row.put("ratePerMinute", Integer.valueOf(g.ratePerMinute));
            row.put("burst", Integer.valueOf(g.burst));
            row.put("dataMovement", Boolean.valueOf(g.dataMovement));
            groupMap.put(e.getKey(), row);
        }
        out.put("groups", groupMap);
        return out;
    }

    /**
     * @return limit used for Retry-After / observability (burst capacity for the group).
     */
    public int getLimit(String routeGroup) {
        GroupSpec spec = resolveSpec(routeGroup);
        if (spec == null) {
            return defaultLimit;
        }
        return spec.burst;
    }

    /**
     * Backward-compatible acquire (tenant treated as empty → shared tenant bucket key {@code -}).
     */
    public boolean tryAcquire(String userId, String routeGroup) {
        return tryAcquire("-", userId, routeGroup).allowed;
    }

    /**
     * Attempt to consume one token for the verified tenant + user + route group.
     */
    public AcquireResult tryAcquire(String tenantId, String userId, String routeGroup) {
        if (!enabled || routeGroup == null) {
            return AcquireResult.allow(1);
        }
        GroupSpec resolved = resolveSpec(routeGroup);
        boolean dataMovement = isDataMovementGroupName(routeGroup)
                || (resolved != null && resolved.dataMovement);
        try {
            final GroupSpec spec;
            if (resolved == null) {
                if (dataMovement) {
                    return AcquireResult.deny(1, "missing_group_config");
                }
                spec = GroupSpec.legacy(routeGroup, defaultLimit, windowMs);
            } else {
                spec = resolved;
            }
            if (spec.burst <= 0 || spec.ratePerMinute < 0) {
                if (dataMovement) {
                    return AcquireResult.deny(1, "invalid_group_config");
                }
                return AcquireResult.allow(1);
            }
            if (spec.ratePerMinute == 0 && dataMovement) {
                return AcquireResult.deny(1, "zero_rate");
            }

            evictIfNeeded();

            final int burst = spec.burst;
            String key = bucketKey(tenantId, userId, routeGroup);
            TokenBucket bucket = buckets.computeIfAbsent(key, new java.util.function.Function<String, TokenBucket>() {
                @Override
                public TokenBucket apply(String k) {
                    return new TokenBucket(burst);
                }
            });
            long nowNanos = System.nanoTime();
            long nowMs = System.currentTimeMillis();
            synchronized (bucket) {
                bucket.refill(spec.tokensPerSecond(), spec.burst, nowNanos);
                bucket.lastAccessMs = nowMs;
                if (bucket.tokens >= 1.0d) {
                    bucket.tokens -= 1.0d;
                    int retry = computeRetryAfterSeconds(bucket, spec);
                    return AcquireResult.allow(retry);
                }
                int retry = computeRetryAfterSeconds(bucket, spec);
                return AcquireResult.deny(retry, "exhausted");
            }
        } catch (RuntimeException ex) {
            if (dataMovement) {
                return AcquireResult.deny(1, "evaluation_error");
            }
            return AcquireResult.allow(1);
        }
    }

    public int retryAfterSeconds(String userId, String routeGroup) {
        return retryAfterSeconds("-", userId, routeGroup);
    }

    public int retryAfterSeconds(String tenantId, String userId, String routeGroup) {
        if (routeGroup == null) {
            return 1;
        }
        GroupSpec spec = resolveSpec(routeGroup);
        if (spec == null) {
            return 1;
        }
        TokenBucket bucket = buckets.get(bucketKey(tenantId, userId, routeGroup));
        if (bucket == null) {
            return 1;
        }
        synchronized (bucket) {
            return computeRetryAfterSeconds(bucket, spec);
        }
    }

    /** Test helper: clear all counters. */
    public void reset() {
        buckets.clear();
    }

    /** Visible for tests: current live bucket count after eviction. */
    public int liveBucketCount() {
        evictIfNeeded();
        return buckets.size();
    }

    /** Force-mark a bucket idle for eviction tests. */
    void markIdleForTest(String tenantId, String userId, String routeGroup, long lastAccessMs) {
        TokenBucket bucket = buckets.get(bucketKey(tenantId, userId, routeGroup));
        if (bucket != null) {
            synchronized (bucket) {
                bucket.lastAccessMs = lastAccessMs;
            }
        }
    }

    private GroupSpec resolveSpec(String routeGroup) {
        if (routeGroup == null) {
            return null;
        }
        return groups.get(routeGroup);
    }

    private static boolean isDataMovementGroupName(String routeGroup) {
        for (int i = 0; i < DATA_MOVEMENT_GROUPS.length; i++) {
            if (DATA_MOVEMENT_GROUPS[i].equals(routeGroup)) {
                return true;
            }
        }
        return false;
    }

    private static String bucketKey(String tenantId, String userId, String routeGroup) {
        String tenant = (tenantId == null || tenantId.trim().isEmpty()) ? "-" : tenantId.trim();
        String user = (userId == null || userId.trim().isEmpty()) ? "anon" : userId.trim();
        return tenant + "|" + user + "|" + routeGroup;
    }

    private static int computeRetryAfterSeconds(TokenBucket bucket, GroupSpec spec) {
        if (bucket.tokens >= 1.0d) {
            return 1;
        }
        double deficit = 1.0d - bucket.tokens;
        double tps = spec.tokensPerSecond();
        if (tps <= 0.0d) {
            return Math.max(1, (int) (spec.windowMs / 1000L));
        }
        double waitSec = deficit / tps;
        int seconds = (int) Math.ceil(waitSec);
        return seconds < 1 ? 1 : seconds;
    }

    private void evictIfNeeded() {
        long now = System.currentTimeMillis();
        if (idleTtlMs > 0L) {
            Iterator<Map.Entry<String, TokenBucket>> it = buckets.entrySet().iterator();
            while (it.hasNext()) {
                Map.Entry<String, TokenBucket> e = it.next();
                TokenBucket b = e.getValue();
                long last;
                synchronized (b) {
                    last = b.lastAccessMs;
                }
                if (now - last >= idleTtlMs) {
                    it.remove();
                }
            }
        }
        if (maxKeys > 0 && buckets.size() > maxKeys) {
            // Evict oldest-access keys until under cap.
            while (buckets.size() > maxKeys) {
                String oldestKey = null;
                long oldestAccess = Long.MAX_VALUE;
                for (Map.Entry<String, TokenBucket> e : buckets.entrySet()) {
                    long last;
                    synchronized (e.getValue()) {
                        last = e.getValue().lastAccessMs;
                    }
                    if (last < oldestAccess) {
                        oldestAccess = last;
                        oldestKey = e.getKey();
                    }
                }
                if (oldestKey == null) {
                    break;
                }
                buckets.remove(oldestKey);
            }
        }
    }

    private static String firstNonBlank(String a, String b) {
        if (a != null && !a.trim().isEmpty()) {
            return a.trim();
        }
        if (b != null && !b.trim().isEmpty()) {
            return b.trim();
        }
        return null;
    }

    private static boolean parseBoolean(String raw, boolean fallback) {
        if (raw == null) {
            return fallback;
        }
        return "true".equalsIgnoreCase(raw) || "1".equals(raw) || "yes".equalsIgnoreCase(raw);
    }

    private static int parseInt(String raw, int fallback) {
        if (raw == null) {
            return fallback;
        }
        try {
            return Integer.parseInt(raw.trim());
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    private static long parseLong(String raw, long fallback) {
        if (raw == null) {
            return fallback;
        }
        try {
            return Long.parseLong(raw.trim());
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    public static final class GroupSpec {
        public final String name;
        public final int ratePerMinute;
        public final int burst;
        public final boolean dataMovement;
        public final long windowMs;

        private GroupSpec(String name, int ratePerMinute, int burst, boolean dataMovement, long windowMs) {
            this.name = name;
            this.ratePerMinute = ratePerMinute;
            this.burst = burst;
            this.dataMovement = dataMovement;
            this.windowMs = windowMs > 0L ? windowMs : 60_000L;
        }

        static GroupSpec legacy(String name, int limitPerWindow, long windowMs) {
            // Treat window limit as both burst and per-window rate (same as prior sliding window).
            int safe = Math.max(0, limitPerWindow);
            double perMinute = windowMs <= 0L ? safe : (safe * 60_000.0d / (double) windowMs);
            int ratePerMinute = (int) Math.max(0, Math.round(perMinute));
            if (ratePerMinute == 0 && safe > 0) {
                ratePerMinute = 1;
            }
            return new GroupSpec(name, ratePerMinute, safe, false, windowMs);
        }

        static GroupSpec dataMovement(
                String name, int ratePerMinute, int burst, long windowMs, boolean dataMovement) {
            return new GroupSpec(name, Math.max(0, ratePerMinute), Math.max(0, burst), dataMovement, windowMs);
        }

        double tokensPerSecond() {
            return ratePerMinute / 60.0d;
        }
    }

    public static final class AcquireResult {
        public final boolean allowed;
        public final int retryAfterSeconds;
        public final String reason;

        private AcquireResult(boolean allowed, int retryAfterSeconds, String reason) {
            this.allowed = allowed;
            this.retryAfterSeconds = retryAfterSeconds < 1 ? 1 : retryAfterSeconds;
            this.reason = reason;
        }

        static AcquireResult allow(int retryAfterSeconds) {
            return new AcquireResult(true, retryAfterSeconds, "ok");
        }

        static AcquireResult deny(int retryAfterSeconds, String reason) {
            return new AcquireResult(false, retryAfterSeconds, reason);
        }
    }

    public static final class Settings {
        public final boolean enabled;
        public final long windowMs;
        public final int defaultLimit;
        public final long idleTtlMs;
        public final int maxKeys;
        public final Map<String, GroupSpec> groups;

        public Settings(
                boolean enabled,
                long windowMs,
                int defaultLimit,
                long idleTtlMs,
                int maxKeys,
                Map<String, GroupSpec> groups) {
            this.enabled = enabled;
            this.windowMs = windowMs;
            this.defaultLimit = defaultLimit;
            this.idleTtlMs = idleTtlMs;
            this.maxKeys = maxKeys;
            this.groups = groups != null ? groups : new HashMap<String, GroupSpec>();
        }

    }

    private static final class TokenBucket {
        private double tokens;
        private long lastRefillNanos;
        private long lastAccessMs;

        TokenBucket(int burst) {
            this.tokens = Math.max(0, burst);
            this.lastRefillNanos = System.nanoTime();
            this.lastAccessMs = System.currentTimeMillis();
        }

        void refill(double tokensPerSecond, int burst, long nowNanos) {
            if (tokensPerSecond <= 0.0d) {
                lastRefillNanos = nowNanos;
                return;
            }
            double elapsedSec = (nowNanos - lastRefillNanos) / 1_000_000_000.0d;
            if (elapsedSec > 0.0d) {
                tokens = Math.min((double) burst, tokens + elapsedSec * tokensPerSecond);
                lastRefillNanos = nowNanos;
            }
        }
    }
}
