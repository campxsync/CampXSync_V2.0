package com.campx.cadm.auditcompliance.contract;

import com.campx.cadm.auditcompliance.security.CollegeScopeGuard;

import java.util.Map;

public interface PublishedControlReadContract {

    ContractReadResult listControls(CollegeScopeGuard.Scope scope, Map<String, String> filters, boolean syntheticPath);

    Map<String, Object> getControl(CollegeScopeGuard.Scope scope, String controlId, boolean syntheticPath);
}