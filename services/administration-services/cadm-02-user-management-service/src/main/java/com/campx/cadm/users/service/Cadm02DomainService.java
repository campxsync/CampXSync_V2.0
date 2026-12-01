package com.campx.cadm.users.service;

import com.campx.cadm.users.security.CollegeScopeGuard;
import com.campx.cadm.users.security.GatewayHmacVerifier;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * CADM-02 domain service. US-007 delivers health + gateway ownership;
 * US-008 enforces identity-derived college scope.
 */
public class Cadm02DomainService {

    public Map<String, Object> health() {
        Map<String, Object> out = new LinkedHashMap<String, Object>();
        out.put("status", "UP");
        out.put("service", "cadm-02-user-management-service");
        out.put("port", Integer.valueOf(8108));
        out.put("prefix", "/api/v1/cadm/02");
        return out;
    }

    public CollegeScopeGuard.Scope requireScope(
            GatewayHmacVerifier.VerificationResult auth,
            String clientClaimedCollegeId,
            boolean handoverCompleted) {
        return CollegeScopeGuard.resolve(
                auth.getUserId(),
                auth.getTenantId(),
                auth.getCollegeId(),
                auth.getUserRole(),
                clientClaimedCollegeId,
                handoverCompleted);
    }

    public Map<String, Object> overview(CollegeScopeGuard.Scope scope) {
        Map<String, Object> out = new LinkedHashMap<String, Object>();
        out.put("service", "cadm-02-user-management-service");
        out.put("collegeId", scope.collegeId.toString());
        out.put("tenantId", scope.tenantId == null ? null : scope.tenantId.toString());
        out.put("contextSource", "verified identity and authoritative records");
        out.put("roleAssignmentAvailable", Boolean.FALSE);
        out.put("roleAssignmentMessage", "Role assignment is not available yet.");
        out.put("items", Collections.emptyList());
        return out;
    }

    public Map<String, Object> listUsers(CollegeScopeGuard.Scope scope) {
        Map<String, Object> out = new LinkedHashMap<String, Object>();
        out.put("collegeId", scope.collegeId.toString());
        out.put("items", Collections.emptyList());
        return out;
    }

    public Map<String, Object> history(CollegeScopeGuard.Scope scope) {
        Map<String, Object> out = new LinkedHashMap<String, Object>();
        out.put("collegeId", scope.collegeId.toString());
        out.put("items", Collections.emptyList());
        return out;
    }
}
