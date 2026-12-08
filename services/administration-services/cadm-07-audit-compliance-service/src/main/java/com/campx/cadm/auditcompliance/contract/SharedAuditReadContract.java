package com.campx.cadm.auditcompliance.contract;

import com.campx.cadm.auditcompliance.security.CollegeScopeGuard;

import java.util.Map;

public interface SharedAuditReadContract {

    ContractReadResult search(CollegeScopeGuard.Scope scope, Map<String, String> filters, boolean syntheticPath);

    Map<String, Object> getEvent(CollegeScopeGuard.Scope scope, String eventId, boolean syntheticPath);
}