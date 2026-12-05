package com.campx.academic.assessment.repository;

import com.campx.academic.assessment.model.AssessmentModels.AssessmentComponent;
import com.campx.academic.assessment.model.AssessmentModels.AssessmentStructure;
import com.campx.academic.assessment.security.UserSecurityContext;

import java.util.List;
import java.util.Optional;

public interface AssessmentRepository {
    AssessmentStructure createStructure(UserSecurityContext context, AssessmentStructure structure);
    Optional<AssessmentStructure> findById(UserSecurityContext context, String structureId);
    List<AssessmentStructure> listByTenant(UserSecurityContext context, String statusFilter, int limit);
    AssessmentStructure updateStatus(UserSecurityContext context, String structureId, String newStatus);
    AssessmentComponent addComponent(UserSecurityContext context, String structureId, AssessmentComponent component);
    List<AssessmentComponent> listComponents(UserSecurityContext context, String structureId);
}
