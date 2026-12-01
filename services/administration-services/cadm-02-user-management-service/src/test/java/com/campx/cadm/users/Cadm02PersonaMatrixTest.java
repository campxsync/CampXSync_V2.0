package com.campx.cadm.users;

import com.campx.cadm.users.security.Cadm02PermissionDeniedException;
import com.campx.cadm.users.security.Cadm02PermissionMatrix;
import com.campx.cadm.users.security.CollegeScopeGuard;
import com.campx.cadm.users.service.Cadm02DomainService;
import org.junit.Assert;
import org.junit.Test;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * CADM-02-US-035 — offline persona matrix for list/details/create/edit/deactivate/reactivate/history.
 * Runtime DB grants remain authoritative; this matrix encodes expected actor posture.
 */
public class Cadm02PersonaMatrixTest {

    private static final UUID USER = UUID.fromString("dddddddd-dddd-dddd-dddd-dddddddddddd");
    private static final UUID TENANT = UUID.fromString("eeeeeeee-eeee-eeee-eeee-eeeeeeeeeeee");
    private static final UUID COLLEGE = UUID.fromString("ffffffff-ffff-ffff-ffff-ffffffffffff");
    private static final UUID OTHER = UUID.fromString("aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee");

    private enum Expect { ALLOW, DENY }

    @Test
    public void personaMatrixMatchesExpectedAllowDeny() {
        List<String> actors = Arrays.asList("R04", "R05", "R08", "R31", "R03", "R28", "STUDENT");
        List<String> actions = Arrays.asList(
                "list", "details", "create", "edit", "deactivate", "reactivate", "history");

        Map<String, Map<String, Expect>> expected = new LinkedHashMap<String, Map<String, Expect>>();
        expected.put("R04", cell(Expect.ALLOW, Expect.ALLOW, Expect.ALLOW, Expect.ALLOW, Expect.ALLOW, Expect.ALLOW, Expect.ALLOW));
        expected.put("R05", cell(Expect.ALLOW, Expect.ALLOW, Expect.DENY, Expect.DENY, Expect.DENY, Expect.DENY, Expect.DENY));
        expected.put("R08", cell(Expect.ALLOW, Expect.ALLOW, Expect.DENY, Expect.DENY, Expect.DENY, Expect.DENY, Expect.DENY));
        expected.put("R31", cell(Expect.ALLOW, Expect.ALLOW, Expect.DENY, Expect.DENY, Expect.DENY, Expect.DENY, Expect.DENY));
        expected.put("R03", cell(Expect.DENY, Expect.DENY, Expect.DENY, Expect.DENY, Expect.DENY, Expect.DENY, Expect.DENY));
        expected.put("R28", cell(Expect.DENY, Expect.DENY, Expect.DENY, Expect.DENY, Expect.DENY, Expect.DENY, Expect.DENY));
        expected.put("STUDENT", cell(Expect.DENY, Expect.DENY, Expect.DENY, Expect.DENY, Expect.DENY, Expect.DENY, Expect.DENY));

        StringBuilder mismatches = new StringBuilder();
        for (String actor : actors) {
            for (String action : actions) {
                Expect want = expected.get(actor).get(action);
                Expect got = evaluate(actor, action);
                if (want != got) {
                    mismatches.append(actor).append('/').append(action)
                            .append(" expected=").append(want).append(" actual=").append(got).append('\n');
                }
            }
        }
        Assert.assertEquals(mismatches.toString(), 0, mismatches.length());
    }

    @Test
    public void forgedCollegeAndUnsignedPathCoveredByExistingGuards() {
        try {
            CollegeScopeGuard.resolve(USER.toString(), TENANT.toString(), COLLEGE.toString(), "R04",
                    OTHER.toString(), true);
            Assert.fail("forged college must refuse");
        } catch (CollegeScopeGuard.ScopeException ex) {
            Assert.assertEquals("CADM02_SCOPE_VIOLATION", ex.getCode());
        }
        Assert.assertFalse(Cadm02PermissionMatrix.canView("STUDENT"));
        Assert.assertFalse(Cadm02PermissionMatrix.canManage("R28"));
        Assert.assertFalse(Cadm02PermissionMatrix.canViewHistory("R31"));
        Assert.assertTrue(Cadm02PermissionMatrix.canViewHistory("R04"));
    }

    private static Expect evaluate(String role, String action) {
        if ("R03".equals(role) || "INSTITUTION_ADMIN".equals(role)) {
            try {
                CollegeScopeGuard.resolve(USER.toString(), TENANT.toString(), COLLEGE.toString(), role, null, true);
                return Expect.ALLOW;
            } catch (CollegeScopeGuard.ScopeException ex) {
                return Expect.DENY;
            }
        }
        if (!Cadm02PermissionMatrix.canView(role) && !"history".equals(action)) {
            // R28 / STUDENT have no view key
            if ("list".equals(action) || "details".equals(action)) return Expect.DENY;
        }
        if ("list".equals(action) || "details".equals(action)) {
            return Cadm02PermissionMatrix.canView(role) ? Expect.ALLOW : Expect.DENY;
        }
        if ("history".equals(action)) {
            return Cadm02PermissionMatrix.canViewHistory(role) ? Expect.ALLOW : Expect.DENY;
        }
        // Mutations: offline posture from matrix; live DB grant re-checked at runtime (US-032).
        if (Cadm02PermissionMatrix.canManage(role)) {
            return Expect.ALLOW;
        }
        Cadm02DomainService service = new Cadm02DomainService();
        CollegeScopeGuard.Scope scope = new CollegeScopeGuard.Scope(USER, TENANT, COLLEGE, role);
        try {
            service.requireManagePermission(scope, action);
            return Expect.ALLOW;
        } catch (Cadm02PermissionDeniedException denied) {
            return Expect.DENY;
        }
    }

    private static Map<String, Expect> cell(Expect list, Expect details, Expect create, Expect edit,
                                            Expect deactivate, Expect reactivate, Expect history) {
        Map<String, Expect> m = new LinkedHashMap<String, Expect>();
        m.put("list", list);
        m.put("details", details);
        m.put("create", create);
        m.put("edit", edit);
        m.put("deactivate", deactivate);
        m.put("reactivate", reactivate);
        m.put("history", history);
        return m;
    }
}
