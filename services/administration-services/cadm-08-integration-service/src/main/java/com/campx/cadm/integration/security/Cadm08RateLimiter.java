package com.campx.cadm.integration.security;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * In-service sliding-window rate limiter (US-028, CO-15).
 * Defence-in-depth: API Gateway also rate-limits CADM-08 route group in-memory per instance.
 */
public final class Cadm08RateLimiter {

    private final int maxRequestsPerWindow;
    private final long windowMs;
    private final Map<String, Deque<Long>> buckets = new ConcurrentHashMap<String, Deque<Long>>();

    public Cadm08RateLimiter() {
        this(60, 60_000L);
    }

    public Cadm08RateLimiter(int maxRequestsPerWindow, long windowMs) {
        this.maxRequestsPerWindow = Math.max(1, maxRequestsPerWindow);
        this.windowMs = Math.max(1000L, windowMs);
    }

    public boolean tryAcquire(UUID collegeId, UUID userId) {
        String key = (collegeId == null ? "none" : collegeId.toString()) + ":" + (userId == null ? "anon" : userId.toString());
        long now = System.currentTimeMillis();
        Deque<Long> q = buckets.computeIfAbsent(key, k -> new ArrayDeque<Long>());
        synchronized (q) {
            while (!q.isEmpty() && (now - q.peekFirst().longValue()) >= windowMs) {
                q.pollFirst();
            }
            if (q.size() >= maxRequestsPerWindow) {
                return false;
            }
            q.addLast(Long.valueOf(now));
            return true;
        }
    }

    public void reset() {
        buckets.clear();
    }
}
