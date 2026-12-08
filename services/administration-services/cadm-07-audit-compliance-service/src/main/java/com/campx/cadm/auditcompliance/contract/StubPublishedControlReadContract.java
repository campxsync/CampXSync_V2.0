package com.campx.cadm.auditcompliance.contract;

import com.campx.cadm.auditcompliance.fixture.SyntheticFixtureSource;
import com.campx.cadm.auditcompliance.security.CollegeScopeGuard;
import com.campx.cadm.auditcompliance.service.Cadm07DomainService;

import java.util.Collections;
import java.util.Map;

/**
 * Constrained V1 stub for the unpublished college published-control read contract.
 */
public final class StubPublishedControlReadContract implements PublishedControlReadContract {

    private static volatile boolean realPathUnavailable;

    private StubPublishedControlReadContract() {
    }

    public static PublishedControlReadContract create() {
        return new StubPublishedControlReadContract();
    }

    public static void setRealPathUnavailable(boolean unavailable) {
        realPathUnavailable = unavailable;
    }

    public static void resetTestOverrides() {
        realPathUnavailable = false;
    }

    @Override
    public ContractReadResult listControls(CollegeScopeGuard.Scope scope, Map<String, String> filters, boolean syntheticPath) {
        int page = parseInt(filters.get("page"), 1);
        int pageSize = parseInt(filters.get("pageSize"), Cadm07DomainService.DEFAULT_PAGE_SIZE);
        if (syntheticPath) {
            if (!SyntheticFixtureSource.isEnabled()) {
                throw new IllegalStateException("CADM07_FIXTURE_DISABLED: Synthetic verification profile is not enabled.");
            }
            String scenario = filters.get("scenario");
            SyntheticFixtureSource.PagedResult result =
                    SyntheticFixtureSource.listControls(scope, scenario, page, pageSize);
            if (ContractReadResult.STATUS_UNAVAILABLE.equals(result.sourceStatus)) {
                return ContractReadResult.unavailable(Cadm07DomainService.MSG_CHECKLIST_UNAVAILABLE);
            }
            if (ContractReadResult.STATUS_EMPTY.equals(result.sourceStatus)) {
                return ContractReadResult.empty(Cadm07DomainService.MSG_CHECKLIST_EMPTY);
            }
            return ContractReadResult.ok(result.items, result.totalItems, null);
        }
        if (realPathUnavailable) {
            return ContractReadResult.unavailable(Cadm07DomainService.MSG_CHECKLIST_UNAVAILABLE);
        }
        return ContractReadResult.empty(Cadm07DomainService.MSG_CHECKLIST_EMPTY);
    }

    @Override
    public Map<String, Object> getControl(CollegeScopeGuard.Scope scope, String controlId, boolean syntheticPath) {
        if (syntheticPath) {
            if (!SyntheticFixtureSource.isEnabled()) {
                throw new IllegalStateException("CADM07_FIXTURE_DISABLED: Synthetic verification profile is not enabled.");
            }
            return SyntheticFixtureSource.getControl(scope, controlId);
        }
        if (realPathUnavailable) {
            throw new IllegalStateException("CADM07_CONTROL_SOURCE_UNAVAILABLE");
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