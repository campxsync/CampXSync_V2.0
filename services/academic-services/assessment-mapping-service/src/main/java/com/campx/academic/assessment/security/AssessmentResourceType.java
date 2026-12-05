package com.campx.academic.assessment.security;

/**
 * G-AUTH-02 resource-type discriminator for the shared {@code acd09.*} family.
 * Assessment Mapping binds {@link #ASSESSMENT}; Timetable/Calendar must not satisfy this service.
 */
public enum AssessmentResourceType {
    ASSESSMENT,
    TIMETABLE,
    CALENDAR
}
