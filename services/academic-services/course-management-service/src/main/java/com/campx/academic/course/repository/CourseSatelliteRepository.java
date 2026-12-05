package com.campx.academic.course.repository;

import com.campx.academic.course.model.CourseModels.CourseAttendancePolicy;
import com.campx.academic.course.model.CourseModels.CourseBatchOffering;
import com.campx.academic.course.model.CourseModels.CourseDocument;
import com.campx.academic.course.model.CourseModels.CourseEvaluationPolicy;
import com.campx.academic.course.model.CourseModels.CoursePrerequisite;
import com.campx.academic.course.model.CourseModels.CourseVersion;
import com.campx.academic.course.security.UserSecurityContext;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * PostgreSQL persistence for ACD-01 satellite tables {@code acd.course_versions},
 * {@code acd.course_prerequisites}, {@code acd.course_offerings}, and course
 * metadata satellites on {@code acd.courses.metadata}.
 */
public interface CourseSatelliteRepository {

    CourseVersion insertVersion(UserSecurityContext context, CourseVersion version);

    List<CourseVersion> listVersionsByCourse(UserSecurityContext context, String courseId);

    int maxVersionNo(UserSecurityContext context, String courseId);

    void updateVersion(UserSecurityContext context, CourseVersion version);

    CoursePrerequisite insertPrerequisite(UserSecurityContext context, CoursePrerequisite prerequisite);

    List<CoursePrerequisite> listPrerequisitesByCourse(UserSecurityContext context, String courseId);

    List<CoursePrerequisite> listActivePrerequisites(UserSecurityContext context);

    void softDeletePrerequisite(UserSecurityContext context, String prerequisiteRowId);

    Optional<CoursePrerequisite> findPrerequisiteById(UserSecurityContext context, String prerequisiteRowId);

    CourseAttendancePolicy saveAttendancePolicy(UserSecurityContext context, CourseAttendancePolicy policy);

    Optional<CourseAttendancePolicy> getAttendancePolicy(UserSecurityContext context, String courseId);

    CourseEvaluationPolicy saveEvaluationPolicy(UserSecurityContext context, CourseEvaluationPolicy policy);

    Optional<CourseEvaluationPolicy> getEvaluationPolicy(UserSecurityContext context, String courseId);

    CourseDocument addCourseDocument(UserSecurityContext context, CourseDocument document);

    List<CourseDocument> listCourseDocuments(UserSecurityContext context, String courseId);

    void softRemoveCourseDocument(UserSecurityContext context, String courseId, String documentId);

    CourseBatchOffering insertOffering(UserSecurityContext context, UUID collegeId, CourseBatchOffering offering);

    Optional<CourseBatchOffering> findOfferingById(UserSecurityContext context, String offeringId);

    List<CourseBatchOffering> listOfferingsByCourse(UserSecurityContext context, String courseId);

    CourseBatchOffering updateOfferingStatus(UserSecurityContext context, String offeringId, String domainTargetStatus);

    int countActiveOrUpcomingOfferingsByCourse(UserSecurityContext context, String courseId);

    Optional<UUID> resolveUserCollegeId(UserSecurityContext context);
}