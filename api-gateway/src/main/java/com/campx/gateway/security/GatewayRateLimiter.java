package com.campx.gateway.security;

import java.util.ArrayDeque;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * In-memory, per-Gateway-instance sliding-window rate limiter keyed by
 * authenticated user and college-service route group (CADM-01 … CADM-06).
 * <p>
 * Limits are read from configuration (system properties / environment), not
 * hard-coded. Health endpoints are never rate-limited by callers of this class.
 * Because the store is in-process only, each Gateway JVM enforces its own
 * counters (not shared across instances).
 * </p>
 */
public final class GatewayRateLimiter {

    public static final String PROP_ENABLED = "campx.gateway.rateLimit.enabled";
    public static final String PROP_WINDOW_MS = "campx.gateway.rateLimit.windowMs";
    public static final String PROP_DEFAULT = "campx.gateway.rateLimit.defaultPerWindow";
    public static final String PROP_PREFIX = "campx.gateway.rateLimit.";

    public static final String ENV_ENABLED = "CAMPX_GATEWAY_RATE_LIMIT_ENABLED";
    public static final String ENV_WINDOW_MS = "CAMPX_GATEWAY_RATE_LIMIT_WINDOW_MS";
    public static final String ENV_DEFAULT = "CAMPX_GATEWAY_RATE_LIMIT_DEFAULT";

    private static final String[] CADM_GROUPS = {
            "cadm01", "cadm02", "cadm03", "cadm04", "cadm05", "cadm06", "cadm07", "cadm08"
    };

    private final boolean enabled;
    private final long windowMs;
    private final int defaultLimit;
    private final Map<String, Integer> groupLimits;
    private final ConcurrentHashMap<String, Deque<Long>> buckets = new ConcurrentHashMap<String, Deque<Long>>();

    public GatewayRateLimiter() {
        this(loadFromEnvironment());
    }

    public GatewayRateLimiter(Settings settings) {
        this.enabled = settings.enabled;
        this.windowMs = settings.windowMs;
        this.defaultLimit = settings.defaultLimit;
        this.groupLimits = Collections.unmodifiableMap(new HashMap<String, Integer>(settings.groupLimits));
    }

    /**
     * Package-visible constructor for tests with explicit limits.
     */
    public GatewayRateLimiter(boolean enabled, long windowMs, int defaultLimit, Map<String, Integer> groupLimits) {
        this.enabled = enabled;
        this.windowMs = windowMs;
        this.defaultLimit = defaultLimit;
        Map<String, Integer> copy = new HashMap<String, Integer>();
        if (groupLimits != null) {
            copy.putAll(groupLimits);
        }
        this.groupLimits = Collections.unmodifiableMap(copy);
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
        Map<String, Integer> groups = new HashMap<String, Integer>();
        for (int i = 0; i < CADM_GROUPS.length; i++) {
            String group = CADM_GROUPS[i];
            String prop = System.getProperty(PROP_PREFIX + group);
            String env = System.getenv("CAMPX_GATEWAY_RATE_LIMIT_" + group.toUpperCase(Locale.ROOT));
            int limit = parseInt(firstNonBlank(prop, env), defaultLimit);
            groups.put(group, Integer.valueOf(limit));
        }
        return new Settings(enabled, windowMs, defaultLimit, groups);
    }

    /**
     * Maps a request path to a CADM route group, or {@code null} if not rate-limited.
     */
    public static String resolveRouteGroup(String path) {
        if (path == null) {
            return null;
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

    public int getLimit(String routeGroup) {
        if (routeGroup == null) {
            return defaultLimit;
        }
        Integer configured = groupLimits.get(routeGroup);
        return configured != null ? configured.intValue() : defaultLimit;
    }

    /**
     * @return {@code true} if the request may proceed; {@code false} if limited (caller sends 429).
     */
    public boolean tryAcquire(String userId, String routeGroup) {
        if (!enabled || routeGroup == null) {
            return true;
        }
        int limit = getLimit(routeGroup);
        if (limit <= 0) {
            return false;
        }
        String userKey = (userId == null || userId.trim().isEmpty()) ? "anon" : userId.trim();
        String key = userKey + "|" + routeGroup;
        long now = System.currentTimeMillis();
        Deque<Long> q = buckets.computeIfAbsent(key, new java.util.function.Function<String, Deque<Long>>() {
            @Override
            public Deque<Long> apply(String k) {
                return new ArrayDeque<Long>();
            }
        });
        synchronized (q) {
            while (!q.isEmpty() && (now - q.peekFirst().longValue()) >= windowMs) {
                q.pollFirst();
            }
            if (q.size() >= limit) {
                return false;
            }
            q.addLast(Long.valueOf(now));
            return true;
        }
    }

    /**
     * Seconds until the oldest request in the window ages out (for Retry-After).
     */
    public int retryAfterSeconds(String userId, String routeGroup) {
        if (routeGroup == null) {
            return 1;
        }
        String userKey = (userId == null || userId.trim().isEmpty()) ? "anon" : userId.trim();
        String key = userKey + "|" + routeGroup;
        Deque<Long> q = buckets.get(key);
        if (q == null) {
            return 1;
        }
        synchronized (q) {
            if (q.isEmpty()) {
                return 1;
            }
            long oldest = q.peekFirst().longValue();
            long waitMs = windowMs - (System.currentTimeMillis() - oldest);
            if (waitMs <= 0L) {
                return 1;
            }
            int seconds = (int) ((waitMs + 999L) / 1000L);
            return seconds < 1 ? 1 : seconds;
        }
    }

    /** Test helper: clear all counters. */
    public void reset() {
        buckets.clear();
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

    public static final class Settings {
        public final boolean enabled;
        public final long windowMs;
        public final int defaultLimit;
        public final Map<String, Integer> groupLimits;

        public Settings(boolean enabled, long windowMs, int defaultLimit, Map<String, Integer> groupLimits) {
            this.enabled = enabled;
            this.windowMs = windowMs;
            this.defaultLimit = defaultLimit;
            this.groupLimits = groupLimits != null ? groupLimits : new HashMap<String, Integer>();
        }
    }
}
