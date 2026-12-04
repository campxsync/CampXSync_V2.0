package com.campx.cadm.resources.security;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * In-service sliding-window rate limiter per (collegeId, userId) against scraping (CADM-05-US-029).
 * Note: api-gateway has no built-in rate limiter today; CADM-05 enforces this at service ingress.
 */
public final class Cadm05RateLimiter {

    private final int maxRequestsPerWindow;
    private final long windowMs;
    private final ConcurrentHashMap<String, Deque<Long>> buckets = new ConcurrentHashMap<String, Deque<Long>>();

    public Cadm05RateLimiter() {
        this(Integer.parseInt(System.getProperty("campx.cadm05.rateLimitPerMin", "60")), 60_000L);
    }

    public Cadm05RateLimiter(int maxRequestsPerWindow, long windowMs) {
        this.maxRequestsPerWindow = maxRequestsPerWindow;
        this.windowMs = windowMs;
    }

    public boolean tryAcquire(UUID collegeId, UUID userId) {
        String key = (collegeId == null ? "none" : collegeId.toString()) + ":" + (userId == null ? "anon" : userId.toString());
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
            if (q.size() >= maxRequestsPerWindow) {
                return false;
            }
            q.addLast(Long.valueOf(now));
            return true;
        }
    }
}
