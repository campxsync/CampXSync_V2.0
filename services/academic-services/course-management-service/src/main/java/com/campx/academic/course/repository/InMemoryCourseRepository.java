package com.campx.academic.course.repository;

import com.campx.academic.course.exception.CourseCodeConflictException;
import com.campx.academic.course.model.CourseModels.Course;
import com.campx.academic.course.security.UserSecurityContext;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * In-memory fallback implementation of {@link CourseRepository}.
 */
public class InMemoryCourseRepository implements CourseRepository {

    private final Map<String, Course> store = new ConcurrentHashMap<>();
    /** Test-only HOD scope map: key = tenantId|collegeId|userId → department UUIDs. */
    private final Map<String, List<UUID>> hodScopeByActor = new ConcurrentHashMap<>();

    @Override
    public Course createCourse(UserSecurityContext context, Course course) {
        if (course.getCourseCode() == null || course.getCourseCode().trim().isEmpty()) {
            throw new IllegalArgumentException("Course code is required");
        }
        String code = course.getCourseCode().trim().toUpperCase(Locale.ROOT);
        for (Course existing : store.values()) {
            if (existing.getCourseCode().equalsIgnoreCase(code)) {
                if (context == null || context.getTenantId() == null
                        || Objects.equals(existing.getTenantId(), context.getTenantId().toString())) {
                    throw new CourseCodeConflictException(code);
                }
            }
        }
        if (course.getId() == null || course.getId().trim().isEmpty()) {
            course.setId(UUID.randomUUID().toString());
        }
        if (course.getStatus() == null) {
            course.setStatus("DRAFT");
        }
        if (context != null && context.getTenantId() != null) {
            course.setTenantId(context.getTenantId().toString());
        }
        store.put(course.getId(), course);
        return course;
    }

    @Override
    public Optional<Course> findById(UserSecurityContext context, String id) {
        Course c = store.get(id);
        if (c != null && context != null && context.getTenantId() != null
                && c.getTenantId() != null && !context.getTenantId().toString().equals(c.getTenantId())) {
            return Optional.empty(); // tenant isolation
        }
        return Optional.ofNullable(c);
    }

    @Override
    public Optional<Course> findByCode(UserSecurityContext context, String code) {
        for (Course c : store.values()) {
            if (c.getCourseCode().equalsIgnoreCase(code)) {
                if (context != null && context.getTenantId() != null
                        && c.getTenantId() != null && !context.getTenantId().toString().equals(c.getTenantId())) {
                    continue; // tenant isolation
                }
                return Optional.of(c);
            }
        }
        return Optional.empty();
    }

    @Override
    public List<Course> listCourses(UserSecurityContext context, String departmentId) {
        List<Course> result = new ArrayList<>();
        for (Course c : store.values()) {
            if ("RETIRED".equals(c.getStatus())) continue;
            if (context != null && context.getTenantId() != null
                    && c.getTenantId() != null && !context.getTenantId().toString().equals(c.getTenantId())) {
                continue; // tenant isolation
            }
            if (departmentId != null && !departmentId.trim().isEmpty() && !departmentId.equals(c.getDepartmentId())) {
                continue;
            }
            result.add(c);
        }
        return result;
    }

    @Override
    public void updateCourse(UserSecurityContext context, Course course) {
        if (course != null && course.getId() != null) {
            store.put(course.getId(), course);
        }
    }

    @Override
    public void updateStatus(UserSecurityContext context, String courseId, String status) {
        if (courseId != null && status != null) {
            Course c = store.get(courseId);
            if (c != null) {
                c.setStatus(status);
                c.setUpdatedAt(System.currentTimeMillis());
            }
        }
    }

    @Override
    public void deleteCourse(UserSecurityContext context, String id) {
        if (id != null) {
            store.remove(id);
        }
    }

    /** Test helper: seed HOD department ids for an actor (unit tests only). */
    public void seedHodDepartments(UUID tenantId, UUID collegeId, UUID userId, List<UUID> departmentIds) {
        if (tenantId == null || collegeId == null || userId == null) {
            return;
        }
        String key = tenantId + "|" + collegeId + "|" + userId;
        if (departmentIds == null || departmentIds.isEmpty()) {
            hodScopeByActor.remove(key);
        } else {
            hodScopeByActor.put(key, new ArrayList<>(departmentIds));
        }
    }

    @Override
    public List<UUID> listHodDepartmentIds(UserSecurityContext context, UUID collegeId) {
        if (context == null || context.getTenantId() == null || context.getUserId() == null || collegeId == null) {
            return Collections.emptyList();
        }
        String key = context.getTenantId() + "|" + collegeId + "|" + context.getUserId();
        List<UUID> seeded = hodScopeByActor.get(key);
        return seeded == null ? Collections.<UUID>emptyList() : new ArrayList<>(seeded);
    }

    @Override
    public boolean isActiveDepartment(UserSecurityContext context, String departmentId) {
        return departmentId != null && !departmentId.trim().isEmpty();
    }

    @Override
    public long countCourses(UserSecurityContext context) {
        if (context == null || context.getTenantId() == null) {
            return store.size();
        }
        String tenant = context.getTenantId().toString();
        long n = 0L;
        for (Course c : store.values()) {
            if (c.getTenantId() == null || tenant.equals(c.getTenantId())) {
                n++;
            }
        }
        return n;
    }
}
