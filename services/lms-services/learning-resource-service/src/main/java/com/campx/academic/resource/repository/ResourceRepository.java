package com.campx.academic.resource.repository;

import com.campx.academic.resource.model.ResourceModels.CreateResourceRequest;
import com.campx.academic.resource.model.ResourceModels.LearningResource;
import com.campx.academic.resource.security.UserSecurityContext;

import java.util.List;
import java.util.Optional;

public interface ResourceRepository {
    LearningResource create(UserSecurityContext context, CreateResourceRequest request);
    Optional<LearningResource> findById(UserSecurityContext context, String resourceId);
    List<LearningResource> listByTenant(UserSecurityContext context, String statusFilter, int limit);
    LearningResource updateStatus(UserSecurityContext context, String resourceId, String newStatus);
    LearningResource softArchive(UserSecurityContext context, String resourceId);
}