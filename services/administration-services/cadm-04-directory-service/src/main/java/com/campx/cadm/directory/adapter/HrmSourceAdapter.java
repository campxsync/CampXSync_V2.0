package com.campx.cadm.directory.adapter;

import com.campx.cadm.directory.security.CollegeScopeGuard;

import java.util.UUID;

/**
 * Fail-closed read adapter for HRM-01 Employee Information (faculty source).
 * Per Step 0 D-5: no HRM-01 runtime service exists in DEV (faculty-service is .gitkeep only).
 * Never queries hrm.employees directly and never fabricates faculty records.
 */
public class HrmSourceAdapter {

    private final boolean runtimeAvailable;

    public HrmSourceAdapter() {
        this(Boolean.parseBoolean(System.getProperty("campx.hrm01.available", "false")));
    }

    public HrmSourceAdapter(boolean runtimeAvailable) {
        this.runtimeAvailable = runtimeAvailable;
    }

    public boolean isRuntimeAvailable() {
        return runtimeAvailable;
    }

    public String searchActiveFacultyRaw(CollegeScopeGuard.Scope scope, String search, int limit) {
        throw new SourceAdapterException("CADM04_HRM_UNAVAILABLE", 503,
                "HRM-01 Employee Information service is not running in this environment. Faculty directory is held fail-closed.");
    }

    public String getFacultyDetailRaw(CollegeScopeGuard.Scope scope, UUID employeeId) {
        throw new SourceAdapterException("CADM04_HRM_UNAVAILABLE", 503,
                "HRM-01 Employee Information service is not running in this environment. Faculty detail is held fail-closed.");
    }
}
