package com.campx.cadm.auditcompliance.contract;

import com.campx.cadm.auditcompliance.fixture.SyntheticFixtureSource;
import com.campx.cadm.auditcompliance.security.CollegeScopeGuard;
import com.campx.cadm.auditcompliance.service.Cadm07DomainService;

import java.util.Collections;
import java.util.Map;

/**
 * Constrained V1 stub for the unpublished college shared-audit read contract.
 * Real paths return empty or unavailable only; fixtures are served on synthetic paths.
 */
public final class StubSharedAuditReadContract implements SharedAuditReadContract {

    private static volatile boolean realPathUnavailable;

    private StubSharedAuditReadContract() {
    }

    public static SharedAuditReadContract create() {
        return new StubSharedAuditReadContract();
    }

    public static void setRealPathUnavailable(boolean unavailable) {
        realPathUnavailable = unavailable;
    }

    public static void resetTestOverrides() {
        realPathUnavailable = false;
    }

    @Override
    public ContractReadResult search(CollegeScopeGuard.Scope scope, Map<String, String> filters, boolean syntheticPath) {
        int page = parseInt(filters.get("page"), 1);
        int pageSize = parseInt(filters.get("pageSize"), Cadm07DomainService.DEFAULT_PAGE_SIZE);
        if (syntheticPath) {
            if (!SyntheticFixtureSource.isEnabled()) {
                throw new IllegalStateException("CADM07_FIXTURE_DISABLED: Synthetic verification profile is not enabled.");
            }
            String scenario = filters.get("scenario");
            SyntheticFixtureSource.PagedResult result =
                    SyntheticFixtureSource.searchAuditEvents(scope, scenario, page, pageSize);
            if (ContractReadResult.STATUS_UNAVAILABLE.equals(result.sourceStatus)) {
                return ContractReadResult.unavailable(Cadm07DomainService.MSG_AUDIT_UNAVAILABLE);
            }
            if (ContractReadResult.STATUS_EMPTY.equals(result.sourceStatus)) {
                return ContractReadResult.empty(Cadm07DomainService.MSG_AUDIT_EMPTY);
            }
            return ContractReadResult.ok(result.items, result.totalItems, null);
        }
        if (realPathUnavailable) {
            return ContractReadResult.unavailable(Cadm07DomainService.MSG_AUDIT_UNAVAILABLE);
        }
        return ContractReadResult.empty(Cadm07DomainService.MSG_AUDIT_EMPTY);
    }

    @Override
    public Map<String, Object> getEvent(CollegeScopeGuard.Scope scope, String eventId, boolean syntheticPath) {
        if (syntheticPath) {
            if (!SyntheticFixtureSource.isEnabled()) {
                throw new IllegalStateException("CADM07_FIXTURE_DISABLED: Synthetic verification profile is not enabled.");
            }
            return SyntheticFixtureSource.getAuditEvent(scope, eventId);
        }
        if (realPathUnavailable) {
            throw new IllegalStateException("CADM07_AUDIT_SOURCE_UNAVAILABLE");
        }
        return Collections.emptyMap();
    }

    private static int parseInt(String raw, int defaultVal) {
        if (raw == null || raw.trim().isEmpty()) return defaultVal;
        try {
            return Integer.parseInt(raw.trim());
        } catch (NumberFormatException e) {
            return defaultVal;
        }
    }
}