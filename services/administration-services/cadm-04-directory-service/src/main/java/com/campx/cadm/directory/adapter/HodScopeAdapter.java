package com.campx.cadm.directory.adapter;

import com.campx.cadm.directory.assignment.HodAssignmentException;
import com.campx.cadm.directory.assignment.HodDepartmentAssignment;
import com.campx.cadm.directory.assignment.HodDepartmentAssignmentRepository;
import com.campx.cadm.directory.security.CollegeScopeGuard;

import java.util.Collections;
import java.util.List;
import java.util.UUID;

/**
 * CADM-04 HOD department-scope adapter.
 * <p>
 * F2: CADM-04 owns the authoritative HOD→department mapping (existing
 * {@code core.departments.head_employee_id} columns). Directory and external
 * consumers resolve through this adapter — ACD must not invent a duplicate mapping.
 * Fail closed on missing, inactive, or ambiguous assignments.
 */
public class HodScopeAdapter {

    private final HodDepartmentAssignmentRepository repository;

    public HodScopeAdapter() {
        this(new HodDepartmentAssignmentRepository());
    }

    public HodScopeAdapter(HodDepartmentAssignmentRepository repository) {
        this.repository = repository != null ? repository : new HodDepartmentAssignmentRepository();
    }

    /**
     * Legacy constructor retained for tests that previously stubbed the ACD-01 HTTP client.
     * The baseUrl/timeout are ignored; resolution is local via CADM-04 repository.
     */
    public HodScopeAdapter(String baseUrl, int timeoutMs) {
        this(new HodDepartmentAssignmentRepository());
    }

    public List<UUID> resolveHodDepartments(CollegeScopeGuard.Scope scope) {
        HodDepartmentAssignment assignment = resolveAssignment(scope);
        if (!assignment.isResolvedExactlyOne() && assignment.getActiveDepartmentIds().isEmpty()) {
            throw new SourceAdapterException(
                    new HodAssignmentException(assignment.getResolution()).getErrorCode(),
                    403,
                    new HodAssignmentException(assignment.getResolution()).getMessage());
        }
        if (assignment.getResolution() == HodDepartmentAssignment.Resolution.AMBIGUOUS) {
            throw new SourceAdapterException("CADM04_HOD_SCOPE_AMBIGUOUS", 403,
                    "Head of Department assignment is ambiguous. Directory access fails closed.");
        }
        if (assignment.getActiveDepartmentIds().isEmpty()) {
            throw new SourceAdapterException("CADM04_HOD_SCOPE_UNRESOLVED", 403,
                    "Head of Department scope could not be resolved. Directory access fails closed.");
        }
        return assignment.getActiveDepartmentIds();
    }

    public HodDepartmentAssignment resolveAssignment(CollegeScopeGuard.Scope scope) {
        if (scope == null) {
            throw new SourceAdapterException("CADM04_HOD_SCOPE_MISSING", 403,
                    "Head of Department assignment could not be resolved. Access fails closed.");
        }
        try {
            return repository.resolve(scope.tenantId, scope.collegeId, scope.userId);
        } catch (HodAssignmentException ex) {
            throw new SourceAdapterException(ex.getErrorCode(), ex.getHttpStatus(), ex.getMessage());
        }
    }

    /** Test helper — parse department IDs from legacy JSON payloads. */
    public static List<UUID> parseDepartmentIds(String json) {
        if (json == null || json.trim().isEmpty()) {
            return Collections.emptyList();
        }
        java.util.regex.Matcher arr = java.util.regex.Pattern
                .compile("\"departmentIds\"\\s*:\\s*\\[([^\\]]*)\\]")
                .matcher(json);
        if (!arr.find()) {
            return Collections.emptyList();
        }
        java.util.regex.Matcher m = java.util.regex.Pattern
                .compile("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}")
                .matcher(arr.group(1));
        java.util.List<UUID> ids = new java.util.ArrayList<UUID>();
        while (m.find()) {
            ids.add(UUID.fromString(m.group()));
        }
        return Collections.unmodifiableList(ids);
    }
}
