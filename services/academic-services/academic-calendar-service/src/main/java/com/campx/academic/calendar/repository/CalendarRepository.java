package com.campx.academic.calendar.repository;

import com.campx.academic.calendar.model.CalendarModels.*;
import com.campx.academic.calendar.security.UserSecurityContext;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CalendarRepository {

    AcademicCalendar createCalendar(UserSecurityContext context, CreateCalendarRequest request,
                                    UUID collegeId, UUID academicYearId);

    Optional<AcademicCalendar> findById(UserSecurityContext context, String calendarId);

    List<AcademicCalendar> listCalendars(UserSecurityContext context, UUID collegeId, UUID academicYearId,
                                         CalendarStatus statusFilter, int limit);

    AcademicCalendar updateCalendar(UserSecurityContext context, String calendarId, UpdateCalendarRequest request);

    AcademicCalendar updateStatus(UserSecurityContext context, String calendarId, CalendarStatus domainStatus,
                                  boolean setPublishedTimestamp);

    CalendarTerm createTerm(UserSecurityContext context, String calendarId, AddTermRequest request);

    List<CalendarTerm> listTerms(UserSecurityContext context, String calendarId);

    CalendarEvent createEvent(UserSecurityContext context, String calendarId, AddEventRequest request);

    List<CalendarEvent> listEvents(UserSecurityContext context, String calendarId);

    void upsertWorkingDay(UserSecurityContext context, String calendarId, short dayOfWeek,
                          boolean isWorking, boolean isHalfDay);
}