package com.campx.academic.curriculum.security;

/**
 * G-AUTH-02 resource-type discriminator for the shared {@code acd03.*} family.
 * Course Management binds {@link #COURSE}; Curriculum Management binds {@link #CURRICULUM}.
 */
public enum ResourceType {
    COURSE,
    CURRICULUM
}
