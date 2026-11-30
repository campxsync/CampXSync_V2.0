package com.campx.cadm.profile.delegation;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * CADM-01-US-007 — read IADM-02 effective college configuration for desk states.
 */
public interface EffectiveConfigClient {
    /**
     * @return map with keys settings (List), profileFields (List), available (Boolean),
     *         reason (String). Never null.
     */
    Map<String, Object> readEffectiveConfig(UUID tenantId, UUID collegeId, UUID userId, String role);

    /** No-op / unavailable client used when IADM cannot be reached. */
    final class Unavailable implements EffectiveConfigClient {
        @Override
        public Map<String, Object> readEffectiveConfig(UUID tenantId, UUID collegeId, UUID userId, String role) {
            java.util.LinkedHashMap<String, Object> out = new java.util.LinkedHashMap<String, Object>();
            out.put("available", Boolean.FALSE);
            out.put("reason", "IADM-02 effective-college-config unavailable");
            out.put("settings", java.util.Collections.<Map<String, Object>>emptyList());
            out.put("profileFields", java.util.Collections.<Map<String, Object>>emptyList());
            return out;
        }
    }
}
