package com.campx.academic.calendar.security;

/**
 * G-AUTH-02 resource-type discriminator for Academic Calendar permission families.
 * Calendar roots/events/working days bind {@link #CALENDAR} ({@code acd01.*});
 * term planning binds {@link #TERM} ({@code acd09.*}).
 */
public enum CalendarResourceType {
    CALENDAR,
    TERM,
    COURSE
}