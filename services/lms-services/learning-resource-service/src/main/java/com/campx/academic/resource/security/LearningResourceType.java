package com.campx.academic.resource.security;

/**
 * G-AUTH-02 resource-type discriminator for Learning Resources (G-LR-01).
 * This service binds {@link #LEARNING_RESOURCE}; other ACD/LMS resource types must not authorize here.
 */
public enum LearningResourceType {
    LEARNING_RESOURCE
}