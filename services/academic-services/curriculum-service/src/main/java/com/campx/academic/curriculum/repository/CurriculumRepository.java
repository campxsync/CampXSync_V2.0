package com.campx.academic.curriculum.repository;

import com.campx.academic.curriculum.model.CurriculumModels.Curriculum;
import com.campx.academic.curriculum.model.CurriculumModels.CurriculumSubject;
import com.campx.academic.curriculum.model.CurriculumModels.CurriculumVersion;
import com.campx.academic.curriculum.security.UserSecurityContext;

import java.util.List;
import java.util.Optional;

/**
 * Persistence port for ACD-02 curricula / versions / subject mappings.
 */
public interface CurriculumRepository {

    Curriculum createCurriculum(UserSecurityContext context, Curriculum curriculum);

    Optional<Curriculum> findById(UserSecurityContext context, String curriculumId);

    List<Curriculum> listByTenant(UserSecurityContext context, String statusFilter, int limit);

    Curriculum updateStatus(UserSecurityContext context, String curriculumId, String newStatus);

    CurriculumVersion createVersion(UserSecurityContext context, String curriculumId,
                                    CurriculumVersion version);

    List<CurriculumVersion> listVersions(UserSecurityContext context, String curriculumId);

    CurriculumSubject addSubject(UserSecurityContext context, String versionId,
                                 CurriculumSubject subject);

    List<CurriculumSubject> listSubjects(UserSecurityContext context, String versionId);
}
