package com.campx.gateway.config;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Configuration for the CampXSync API Gateway.
 * <p>
 * Registers route dispatch prefixes to downstream microservices
 * as specified in the CampXSync API Gateway Architecture Documentation:
 * <ul>
 *   <li><b>Platform Tier (ADM-01)</b>: Institute Admin Service on port 8081</li>
 *   <li><b>College Tier (ADM-02)</b>: College Admin Service on port 8082</li>
 *   <li><b>Academic Tier (ACD-01)</b>: Course Management Service on port 8083</li>
 *   <li><b>Academic Tier (ACD-02)</b>: Curriculum Management Service on port 8084</li>
 *   <li><b>Academic Tier (ACD-03)</b>: Subject Management Service on port 8085</li>
 *   <li><b>Academic Tier (ACD-04)</b>: Batch Management Service on port 8086</li>
 *   <li><b>Academic Tier (ACD-05)</b>: Timetable Management Service on port 8087</li>
 *   <li><b>Academic Tier (ACD-06)</b>: Attendance Management Service on port 8088</li>
 *   <li><b>Academic Tier (ACD-07)</b>: Academic Calendar Service on port 8089</li>
 *   <li><b>Academic Tier (ACD-08)</b>: Learning Resource Service on port 8090</li>
 *   <li><b>Academic Tier (ACD-09)</b>: Assessment Mapping Service on port 8091</li>
 *   <li><b>Academic Tier (ACD-10)</b>: Reporting & Analytics Service on port 8092</li>
 *   <li><b>Student Tier (STU-01)</b>: Student Service on port 8093</li>
     *   <li><b>Student Tier (STM-02)</b>: Admissions & Application Management Service on port 8094</li>
     *   <li><b>Student Tier (STM-03)</b>: Enrolment & Registration Service on port 8095</li>
     *   <li><b>Student Tier (STM-04)</b>: Student Lifecycle Management Service on port 8096</li>
 * </ul>
 * </p>
 *
 * @author CampX Platform Engineering Team
 * @version 2.0.0
 * @since 2.0.0
 */
public class GatewayConfig {

    /**
     * Listening port for the API Gateway HTTP server. Defaults to 8080.
     */
    private int port = 8080;

    /**
     * In-memory route table mapping URL path prefixes to target base URLs.
     */
    private final Map<String, String> routeTable = new LinkedHashMap<>();

    /**
     * Initializes default route table entries mapping client ingress paths
     * to downstream microservices across Platform, College, and Academic tiers.
     */
    public GatewayConfig() {
        // Core V2.0 / V3.0 User Story Ingress Routes
        // Path C — longest-prefix wins; register specific IAM routes before /api/v1/admin
        // IADM-01 Institute & Tenant Lifecycle (port 8099) — before legacy /api/v1/admin catch-all
        routeTable.put("/api/v1/iadm/01", "http://localhost:8099/api/v1/iadm/01");
        // IADM-02 Platform Configuration (port 8100) — before legacy /api/v1/admin catch-all
        routeTable.put("/api/v1/iadm/02", "http://localhost:8100/api/v1/iadm/02");
        // IADM-03 Identity & Access Governance (port 8101) — before legacy /api/v1/admin catch-all
        routeTable.put("/api/v1/iadm/03", "http://localhost:8101/api/v1/iadm/03");
        // IADM-04 Subscription, Billing & Entitlements (port 8102) — before legacy /api/v1/admin catch-all
        routeTable.put("/api/v1/iadm/04", "http://localhost:8102/api/v1/iadm/04");
        // IADM-05 Data Governance & Privacy (port 8103) — before legacy /api/v1/admin catch-all
        routeTable.put("/api/v1/iadm/05", "http://localhost:8103/api/v1/iadm/05");
        // IADM-06 Platform Analytics & Usage Insights (port 8104) — before legacy /api/v1/admin catch-all
        routeTable.put("/api/v1/iadm/06", "http://localhost:8104/api/v1/iadm/06");
        // IADM-07 Security & Compliance Governance (port 8105) — before legacy /api/v1/admin catch-all
        routeTable.put("/api/v1/iadm/07", "http://localhost:8105/api/v1/iadm/07");
        // IADM-08 Audit, Health & Operations Oversight (port 8106) — before legacy /api/v1/admin catch-all
        routeTable.put("/api/v1/iadm/08", "http://localhost:8106/api/v1/iadm/08");
        // CADM-01 College Profile & Configuration (port 8107) — separate service, read-only until delegation contract exists
        routeTable.put("/api/v1/cadm/01", "http://localhost:8107/api/v1/cadm/01");
        // CADM-02 User Management (port 8108) — separate service; legacy /college-admin/users not retired
        routeTable.put("/api/v1/cadm/02", "http://localhost:8108/api/v1/cadm/02");
        // CADM-03 Roles & Access (port 8109) — separate service; mutations scaffolded as 501
        routeTable.put("/api/v1/cadm/03", "http://localhost:8109/api/v1/cadm/03");
        // CADM-04 Student & Faculty Administrative Directory (port 8110) — separate service
        routeTable.put("/api/v1/cadm/04", "http://localhost:8110/api/v1/cadm/04");
        // CADM-05 Campus Resources & Operations (port 8111) — read-only V1 window
        routeTable.put("/api/v1/cadm/05", "http://localhost:8111/api/v1/cadm/05");
        // CADM-06 Reporting & Analytics (port 8112) — constrained V1 reporting framework
        routeTable.put("/api/v1/cadm/06", "http://localhost:8112/api/v1/cadm/06");
        // CADM-07 Audit & Compliance (port 8113) — constrained V1 framework (fixture/real-source HELD)
        routeTable.put("/api/v1/cadm/07", "http://localhost:8113/api/v1/cadm/07");
        // CADM-08 Integration & Data Sync (port 8114) — empty catalogue + isolated fixture + guards
        routeTable.put("/api/v1/cadm/08", "http://localhost:8114/api/v1/cadm/08");
        // HRM-01 Employee Information Service (port 8115) — authoritative employee master
        routeTable.put("/api/v1/hrm/01", "http://localhost:8115/api/v1/hrm/01");
        // HRM-02 Leave Management Service (port 8116) — authoritative leave lifecycle & balances
        routeTable.put("/api/v1/hrm/02", "http://localhost:8116/api/v1/hrm/02");
        // HRM-03 Attendance Management Service (port 8117) — authoritative attendance & punch ledger
        routeTable.put("/api/v1/hrm/03", "http://localhost:8117/api/v1/hrm/03");
        // HRM-04 Performance Management Service (port 8118) — authoritative appraisals, KRAs, calibration & snapshots
        routeTable.put("/api/v1/hrm/04", "http://localhost:8118/api/v1/hrm/04");
        // HRM-05 Payroll Fixation Service (port 8119) — authoritative pay grades, salary fixations, statutory profiles & sealed FIN-06 batches
        routeTable.put("/api/v1/hrm/05", "http://localhost:8119/api/v1/hrm/05");
        // HRM-06 Recruitment & Onboarding Service (port 8120) — requisitions, postings, ATS, interviews, offers, onboarding & Day-1 handoffs
        routeTable.put("/api/v1/hrm/06", "http://localhost:8120/api/v1/hrm/06");
        // HRM-07 Exit Management Service (port 8121) — separations, IST notice/buyout, clearances, E3 interviews, IAM revocation & FnF raw inputs
        routeTable.put("/api/v1/hrm/07", "http://localhost:8121/api/v1/hrm/07");
        // HRM-08 HR Analytics & Reports Service (port 8122) — read-only HR analytics, k-anonymized dashboards, statutory packs & governed exports
        routeTable.put("/api/v1/hrm/08", "http://localhost:8122/api/v1/hrm/08");
        routeTable.put("/api/v1/admin/internal/delegations",
                "http://localhost:8081/api/v1/admin/internal/delegations");
        routeTable.put("/api/v1/admin/internal/roles",
                "http://localhost:8081/api/v1/admin/internal/roles");
        // IADM-02 cutover: retire monolith platform configuration + global policies (410 Gone).
        // Longer prefixes beat /api/v1/admin catch-all.
        routeTable.put("/api/v1/admin/configuration", "gone://iadm02-cutover-configuration");
        routeTable.put("/api/v1/admin/policies", "gone://iadm02-cutover-policies");
        // IADM-04 S5 cutover: retire monolith billing + usage routes (410 Gone). plat.* tables kept.
        routeTable.put("/api/v1/admin/billing", "gone://iadm04-cutover-billing");
        routeTable.put("/api/v1/admin/usage", "gone://iadm04-cutover-usage");
        routeTable.put("/api/v1/admin", "http://localhost:8081/api/v1/admin");
        routeTable.put("/api/v1/user/preferences", "http://localhost:8081/api/v1/user/preferences");
        routeTable.put("/api/v1/user", "http://localhost:8081/api/v1/user");
        routeTable.put("/api/v1/college-admin", "http://localhost:8082/api/v1/college-admin");
        // Academic Tier -> Course Management Service (Port 8083)
        // Explicit bulk paths (CADM-08 first destination) before general /api/v1/courses prefix.
        // Rate-limit group: acd01-bulk (data-movement; see GatewayRateLimiter).
        routeTable.put("/api/v1/courses/bulk/validate", "http://localhost:8083/api/v1/courses/bulk/validate");
        routeTable.put("/api/v1/courses/bulk/import", "http://localhost:8083/api/v1/courses/bulk/import");
        routeTable.put("/api/v1/academics/courses/bulk/validate", "http://localhost:8083/api/v1/academics/courses/bulk/validate");
        routeTable.put("/api/v1/academics/courses/bulk/import", "http://localhost:8083/api/v1/academics/courses/bulk/import");
        routeTable.put("/api/v1/courses", "http://localhost:8083/api/v1/courses");
        routeTable.put("/api/v1/academics/courses", "http://localhost:8083/api/v1/academics/courses");

        // Academic Tier -> Curriculum Management Service (Port 8084)
        routeTable.put("/api/v1/curricula/metrics", "http://localhost:8084/metrics");
        routeTable.put("/api/v1/curricula", "http://localhost:8084/api/v1/curricula");
        routeTable.put("/api/v1/academics/curricula", "http://localhost:8084/api/v1/academics/curricula");
        routeTable.put("/api/v1/active", "http://localhost:8084/api/v1/curricula/active");

        // Academic Tier -> Subject Management Service (Port 8085)
        routeTable.put("/api/v1/subjects/metrics", "http://localhost:8085/metrics");
        routeTable.put("/api/v1/academics/subjects/metrics", "http://localhost:8085/metrics");
        routeTable.put("/api/v1/subjects", "http://localhost:8085/api/v1/subjects");
        routeTable.put("/api/v1/academics/subjects", "http://localhost:8085/api/v1/academics/subjects");

        // Academic Tier -> Batch Management Service (Port 8086)
        routeTable.put("/api/v1/batches/metrics", "http://localhost:8086/metrics");
        routeTable.put("/api/v1/academics/batches/metrics", "http://localhost:8086/metrics");
        routeTable.put("/api/v1/batches", "http://localhost:8086/api/v1/academics/batches");
        routeTable.put("/api/v1/academics/batches", "http://localhost:8086/api/v1/academics/batches");

        // Academic Tier -> Timetable Management Service (Port 8087)
        routeTable.put("/api/v1/timetables/metrics", "http://localhost:8087/metrics");
        routeTable.put("/api/v1/academics/timetables/metrics", "http://localhost:8087/metrics");
        routeTable.put("/api/v1/timetables", "http://localhost:8087/api/v1/academics/timetables");
        routeTable.put("/api/v1/academics/timetables", "http://localhost:8087/api/v1/academics/timetables");
        routeTable.put("/api/v1/export", "http://localhost:8087/api/v1/academics/timetables/export");

        // Academic Tier -> Attendance Management Service (Port 8088)
        routeTable.put("/api/v1/attendance/metrics", "http://localhost:8088/metrics");
        routeTable.put("/api/v1/academics/attendance/metrics", "http://localhost:8088/metrics");
        routeTable.put("/api/v1/attendance", "http://localhost:8088/api/v1/academics/attendance");
        routeTable.put("/api/v1/academics/attendance", "http://localhost:8088/api/v1/academics/attendance");

        // Academic Tier -> Academic Calendar Service (Port 8089)
        routeTable.put("/api/v1/calendars/metrics", "http://localhost:8089/metrics");
        routeTable.put("/api/v1/academics/calendars/metrics", "http://localhost:8089/metrics");
        routeTable.put("/api/v1/calendars", "http://localhost:8089/api/v1/academics/calendars");
        routeTable.put("/api/v1/academics/calendars", "http://localhost:8089/api/v1/academics/calendars");
        routeTable.put("/api/v1/terms", "http://localhost:8089/api/v1/academics/terms");
        routeTable.put("/api/v1/academics/terms", "http://localhost:8089/api/v1/academics/terms");
        routeTable.put("/api/v1/events", "http://localhost:8089/api/v1/academics/events");
        routeTable.put("/api/v1/academics/events", "http://localhost:8089/api/v1/academics/events");

        // Academic Tier -> Learning Resource Service (Port 8090)
        routeTable.put("/api/v1/resources/metrics", "http://localhost:8090/metrics");
        routeTable.put("/api/v1/academics/resources/metrics", "http://localhost:8090/metrics");
        routeTable.put("/api/v1/resources", "http://localhost:8090/api/v1/academics/resources");
        routeTable.put("/api/v1/academics/resources", "http://localhost:8090/api/v1/academics/resources");
        routeTable.put("/api/v1/versions", "http://localhost:8090/api/v1/academics/versions");
        routeTable.put("/api/v1/academics/versions", "http://localhost:8090/api/v1/academics/versions");

        // Academic Tier -> Assessment Mapping Service (Port 8091)
        routeTable.put("/api/v1/assessments/metrics", "http://localhost:8091/metrics");
        routeTable.put("/api/v1/academics/assessments/metrics", "http://localhost:8091/metrics");
        routeTable.put("/api/v1/assessments", "http://localhost:8091/api/v1/academics/assessments");
        routeTable.put("/api/v1/academics/assessments", "http://localhost:8091/api/v1/academics/assessments");

        // Academic Tier -> Reporting & Analytics Service (ACD-10, Port 8092)
        routeTable.put("/api/v1/academics/analytics/metrics", "http://localhost:8092/metrics");
        routeTable.put("/api/v1/analytics/metrics", "http://localhost:8092/metrics");
        routeTable.put("/api/v1/academics/analytics", "http://localhost:8092/api/v1/academics/analytics");
        routeTable.put("/api/v1/analytics/attendance", "http://localhost:8092/api/v1/academics/analytics/attendance");
        routeTable.put("/api/v1/analytics/performance", "http://localhost:8092/api/v1/academics/analytics/progression");
        routeTable.put("/api/v1/analytics/schedules", "http://localhost:8092/api/v1/academics/analytics/timetable");
        routeTable.put("/api/v1/analytics/exports", "http://localhost:8092/api/v1/academics/analytics/export");
        routeTable.put("/api/v1/analytics", "http://localhost:8092/api/v1/academics/analytics");
        routeTable.put("/api/v1/dashboards", "http://localhost:8092/api/v1/academics/analytics/dashboard");
        routeTable.put("/api/v1/kpis", "http://localhost:8092/api/v1/academics/analytics/dashboard");
        routeTable.put("/api/v1/reports", "http://localhost:8092/api/v1/academics/analytics/export");

        // Canonical Documented Gateway Route Prefixes
        // Platform Tier -> Institute Admin Service (Port 8081)
        routeTable.put("/v1/institutes", "http://localhost:8081/api/v1/admin/institutes");
        routeTable.put("/v1/platform-configs", "gone://iadm02-cutover-configuration");
        routeTable.put("/v1/platform-roles", "http://localhost:8081/api/v1/admin/roles");
        routeTable.put("/v1/billing-accounts", "gone://iadm04-cutover-billing");
        routeTable.put("/v1/platform-audit-logs", "http://localhost:8081/api/v1/admin/audit-logs");
        routeTable.put("/v1/onboard-tenant", "http://localhost:8081/api/v1/admin/onboard-tenant");
        routeTable.put("/v1/tenants/onboard", "http://localhost:8081/api/v1/admin/onboard-tenant");

        routeTable.put("/v1/college-profile", "http://localhost:8082/api/v1/college-admin/profile");
        routeTable.put("/v1/departments", "http://localhost:8082/api/v1/college-admin/departments");
        routeTable.put("/v1/programs", "http://localhost:8082/api/v1/college-admin/programs");
        routeTable.put("/v1/college-configs", "http://localhost:8082/api/v1/college-admin/settings");
        routeTable.put("/v1/imports", "http://localhost:8082/api/v1/college-admin/imports");
        routeTable.put("/v1/documents", "http://localhost:8082/api/v1/college-admin/documents");
        routeTable.put("/v1/college-workflows", "http://localhost:8082/api/v1/college-admin/workflows");
        routeTable.put("/v1/batch-approvals", "http://localhost:8082/api/v1/college-admin/workflows/batch-approvals");
        routeTable.put("/v1/college-approvals", "http://localhost:8082/api/v1/college-admin/approvals");
        routeTable.put("/v1/college-roles", "http://localhost:8082/api/v1/college-admin/roles");
        routeTable.put("/v1/college-permissions", "http://localhost:8082/api/v1/college-admin/permissions");
        routeTable.put("/v1/college-audit-logs", "http://localhost:8082/api/v1/college-admin/audit-logs");

        // Academic Tier -> Course Management Service (Port 8083)
        routeTable.put("/v1/courses", "http://localhost:8083/api/v1/courses");
        routeTable.put("/v1/course-catalog", "http://localhost:8083/api/v1/courses/catalog");

        // Academic Tier -> Curriculum Management Service (Port 8084)
        routeTable.put("/v1/curricula", "http://localhost:8084/api/v1/curricula");
        routeTable.put("/v1/curriculum-catalog", "http://localhost:8084/api/v1/curricula/active");

        // Academic Tier -> Subject Management Service (Port 8085)
        routeTable.put("/v1/subjects", "http://localhost:8085/api/v1/subjects");
        routeTable.put("/v1/subject-catalog", "http://localhost:8085/api/v1/academics/subjects/catalog");

        // Academic Tier -> Batch Management Service (Port 8086)
        routeTable.put("/v1/batches", "http://localhost:8086/api/v1/academics/batches");
        routeTable.put("/v1/batch-catalog", "http://localhost:8086/api/v1/academics/batches");

        // Academic Tier -> Timetable Management Service (Port 8087)
        routeTable.put("/v1/timetables", "http://localhost:8087/api/v1/academics/timetables");
        routeTable.put("/v1/timetable-catalog", "http://localhost:8087/api/v1/academics/timetables");

        // Academic Tier -> Attendance Management Service (Port 8088)
        routeTable.put("/v1/attendance", "http://localhost:8088/api/v1/academics/attendance");
        routeTable.put("/v1/attendance-sessions", "http://localhost:8088/api/v1/academics/attendance/sessions");
        routeTable.put("/v1/attendance-summaries", "http://localhost:8088/api/v1/academics/attendance/summaries");
        routeTable.put("/v1/attendance-reports", "http://localhost:8088/api/v1/academics/attendance/report");

        // Academic Tier -> Academic Calendar Service (Port 8089)
        routeTable.put("/v1/calendars", "http://localhost:8089/api/v1/academics/calendars");
        routeTable.put("/v1/calendar-terms", "http://localhost:8089/api/v1/academics/terms");
        routeTable.put("/v1/calendar-events", "http://localhost:8089/api/v1/academics/events");
        routeTable.put("/v1/calendar-catalog", "http://localhost:8089/api/v1/academics/calendars");

        // Academic Tier -> Learning Resource Service (Port 8090)
        routeTable.put("/v1/resources", "http://localhost:8090/api/v1/academics/resources");
        routeTable.put("/v1/resource-catalog", "http://localhost:8090/api/v1/academics/resources");
        routeTable.put("/v1/resource-versions", "http://localhost:8090/api/v1/academics/versions");

        // Academic Tier -> Assessment Mapping Service (Port 8091)
        routeTable.put("/v1/assessments", "http://localhost:8091/api/v1/academics/assessments");
        routeTable.put("/v1/assessment-catalog", "http://localhost:8091/api/v1/academics/assessments");
        routeTable.put("/v1/assessment-mappings", "http://localhost:8091/api/v1/academics/assessments");

        // Academic Tier -> Reporting & Analytics Service (ACD-10, Port 8092)
        routeTable.put("/v1/analytics", "http://localhost:8092/api/v1/academics/analytics");
        routeTable.put("/v1/dashboards", "http://localhost:8092/api/v1/academics/analytics/dashboard");
        routeTable.put("/v1/reports", "http://localhost:8092/api/v1/academics/analytics/export");
        routeTable.put("/v1/kpis", "http://localhost:8092/api/v1/academics/analytics/dashboard");

        // Student Domain Tier -> Student Service (STU-01, Port 8093)
        routeTable.put("/api/v1/students", "http://localhost:8093/api/v1/students");
        routeTable.put("/v1/students", "http://localhost:8093/api/v1/students");
        routeTable.put("/v1/student-roster", "http://localhost:8093/api/v1/students");

        // Student Domain Tier -> Admissions & Application Management Service (STM-02, Port 8094)
        routeTable.put("/api/v1/admissions", "http://localhost:8094/api/v1/admissions");
        routeTable.put("/v1/admissions", "http://localhost:8094/api/v1/admissions");
        routeTable.put("/api/v1/applications", "http://localhost:8094/api/v1/admissions/applications");
        routeTable.put("/v1/applications", "http://localhost:8094/api/v1/admissions/applications");

        // Student Domain Tier -> Enrolment & Registration Service (STM-03, Port 8095)
        routeTable.put("/api/v1/enrollment", "http://localhost:8095/api/v1/enrollment");
        routeTable.put("/v1/enrollment", "http://localhost:8095/api/v1/enrollment");

        // Student Domain Tier -> Lifecycle Management Service (STM-04, Port 8096)
        routeTable.put("/api/v1/lifecycle", "http://127.0.0.1:8096/api/v1/lifecycle");
        routeTable.put("/v1/lifecycle", "http://127.0.0.1:8096/api/v1/lifecycle");

        // Student Domain Tier -> Guardian & Relationships Service (STM-05, Port 8097)
        routeTable.put("/api/v1/guardians", "http://localhost:8097/api/v1/guardians");
        routeTable.put("/v1/guardians", "http://localhost:8097/api/v1/guardians");

        // Student Domain Tier -> Student Documents Service (STM-06, Port 8098)
        routeTable.put("/api/v1/documents", "http://127.0.0.1:8098/api/v1/documents");
    }

    /**
     * Gets the listening HTTP port.
     *
     * @return The integer port number.
     */
    public int getPort() {
        return port;
    }

    /**
     * Sets the listening HTTP port.
     *
     * @param port The integer port number to bind to.
     */
    public void setPort(int port) {
        this.port = port;
    }

    /**
     * Retrieves an unmodifiable or mutable view of the gateway route table.
     *
     * @return Map where keys are URL prefixes and values are target destination base URLs.
     */
    public Map<String, String> getRouteTable() {
        return routeTable;
    }

    /**
     * Registers a new route mapping dynamically.
     *
     * @param pathPrefix    The ingress path prefix (e.g. "/v1/exams").
     * @param targetBaseUrl The downstream base URL (e.g. "http://localhost:8084/api/v1/exams").
     */
    public void addRoute(String pathPrefix, String targetBaseUrl) {
        this.routeTable.put(pathPrefix, targetBaseUrl);
    }

    // =========================================================================
    // Security & Cryptographic Trust Boundary Configuration
    // =========================================================================

    private Boolean internalAuthEnabled;
    private String internalSecret;
    private Long replayWindowSeconds;
    private String supabaseJwtSecret;
    private String supabaseJwtIssuer;
    private String supabaseJwksUrl;
    private volatile com.campx.gateway.security.JwksClient jwksClient;

    public boolean isInternalAuthEnabled() {
        if (internalAuthEnabled != null) {
            return internalAuthEnabled;
        }
        return com.campx.logger.security.GatewayHmacSecurityConfig.isInternalAuthEnabled();
    }

    public void setInternalAuthEnabled(boolean internalAuthEnabled) {
        this.internalAuthEnabled = internalAuthEnabled;
    }

    public String getInternalSecret() {
        if (internalSecret != null && !internalSecret.trim().isEmpty()) {
            return internalSecret.trim();
        }
        return com.campx.logger.security.GatewayHmacSecurityConfig.getInternalSecret();
    }

    public void setInternalSecret(String internalSecret) {
        this.internalSecret = internalSecret;
    }

    public long getReplayWindowSeconds() {
        if (replayWindowSeconds != null) {
            return replayWindowSeconds;
        }
        return com.campx.logger.security.GatewayHmacSecurityConfig.getReplayWindowSeconds();
    }

    public void setReplayWindowSeconds(long replayWindowSeconds) {
        this.replayWindowSeconds = replayWindowSeconds;
    }

    public String getSupabaseJwtSecret() {
        if (supabaseJwtSecret != null && !supabaseJwtSecret.trim().isEmpty()) {
            return supabaseJwtSecret.trim();
        }
        return com.campx.logger.security.GatewayHmacSecurityConfig.getSupabaseJwtSecret();
    }

    public void setSupabaseJwtSecret(String supabaseJwtSecret) {
        this.supabaseJwtSecret = supabaseJwtSecret;
    }

    public String getSupabaseJwtIssuer() {
        if (supabaseJwtIssuer != null && !supabaseJwtIssuer.trim().isEmpty()) {
            return supabaseJwtIssuer.trim();
        }
        return com.campx.logger.security.GatewayHmacSecurityConfig.getSupabaseJwtIssuer();
    }

    public void setSupabaseJwtIssuer(String supabaseJwtIssuer) {
        this.supabaseJwtIssuer = supabaseJwtIssuer;
    }

    public String getSupabaseJwksUrl() {
        if (supabaseJwksUrl != null && !supabaseJwksUrl.trim().isEmpty()) {
            return supabaseJwksUrl.trim();
        }
        return com.campx.logger.security.GatewayHmacSecurityConfig.getSupabaseJwksUrl(getSupabaseJwtIssuer());
    }

    public void setSupabaseJwksUrl(String supabaseJwksUrl) {
        this.supabaseJwksUrl = supabaseJwksUrl;
    }

    public com.campx.gateway.security.JwksClient getJwksClient() {
        if (jwksClient == null) {
            synchronized (this) {
                if (jwksClient == null) {
                    String url = getSupabaseJwksUrl();
                    if (url != null && !url.trim().isEmpty()) {
                        jwksClient = new com.campx.gateway.security.JwksClient(url);
                    }
                }
            }
        }
        return jwksClient;
    }

    public void setJwksClient(com.campx.gateway.security.JwksClient jwksClient) {
        this.jwksClient = jwksClient;
    }

    /**
     * Validates that all required security credentials are present when internal authentication is enabled.
     *
     * @throws IllegalStateException if any required secret or issuer is missing
     */
    public void validateSecurityConfiguration() {
        if (isInternalAuthEnabled()) {
            String internal = getInternalSecret();
            if (internal == null || internal.trim().isEmpty()) {
                throw new IllegalStateException("CAMPX_INTERNAL_SECRET is required when platform internal auth is enabled. "
                        + "Set environment variable CAMPX_INTERNAL_SECRET or JVM system property campx.internal.secret.");
            }
            String jwtIssuer = getSupabaseJwtIssuer();
            if (jwtIssuer == null || jwtIssuer.trim().isEmpty()) {
                throw new IllegalStateException("CAMPX_SUPABASE_JWT_ISSUER is required when Gateway security is enabled. "
                        + "Set environment variable CAMPX_SUPABASE_JWT_ISSUER or JVM system property campx.supabase.jwt.issuer.");
            }
        }
    }

    private java.util.List<String> allowedOrigins;

    /**
     * Resolves the list of trusted frontend origins permitted to execute cross-origin requests.
     */
    public java.util.List<String> getAllowedOrigins() {
        if (allowedOrigins != null) {
            return allowedOrigins;
        }
        String configured = System.getProperty("campx.cors.allowed-origins");
        if (configured == null || configured.trim().isEmpty()) {
            configured = System.getenv("CAMPX_ALLOWED_ORIGINS");
        }
        if (configured != null && !configured.trim().isEmpty()) {
            java.util.List<String> list = new java.util.ArrayList<>();
            for (String origin : configured.split(",")) {
                if (!origin.trim().isEmpty()) {
                    list.add(origin.trim());
                }
            }
            return list;
        }
        return java.util.Arrays.asList(
            "http://localhost:3000",
            "http://127.0.0.1:3000",
            "http://localhost:5173",
            "http://127.0.0.1:5173"
        );
    }

    public void setAllowedOrigins(java.util.List<String> allowedOrigins) {
        this.allowedOrigins = allowedOrigins;
    }

    // =========================================================================
    // Authoritative Identity Resolution Configuration
    // =========================================================================

    private com.campx.gateway.identity.IdentityResolver identityResolver;
    private Boolean identityResolutionEnabled;

    /**
     * In-memory per-instance rate limiter for college-service (CADM-01…CADM-06) route groups.
     * Limits are configuration-driven; each Gateway JVM keeps its own counters.
     */
    private com.campx.gateway.security.GatewayRateLimiter rateLimiter;

    /**
     * Checks if the runtime is explicitly configured in test persistence mode.
     * In-memory identity resolution is permitted ONLY when this method returns {@code true}.
     */
    public static boolean isTestPersistenceMode() {
        String mode = System.getProperty("campx.persistence.mode");
        if ("test".equalsIgnoreCase(mode) || "in_memory".equalsIgnoreCase(mode)) return true;

        String envMode = System.getenv("CAMPX_PERSISTENCE_MODE");
        if ("test".equalsIgnoreCase(envMode) || "in_memory".equalsIgnoreCase(envMode)) return true;

        String env = System.getProperty("campx.env");
        if ("test".equalsIgnoreCase(env)) return true;

        return false;
    }

    /**
     * Validates that persistence configuration satisfies platform security rules.
     * In production-like execution, an authoritative PostgreSQL database configuration is required;
     * in-memory identity resolution without explicit test mode is strictly rejected.
     *
     * @throws IllegalStateException if running in production mode without required PostgreSQL configuration
     */
    public void validatePersistenceConfiguration() {
        if (isTestPersistenceMode()) {
            return;
        }

        if (identityResolver instanceof com.campx.gateway.identity.InMemoryIdentityResolver) {
            throw new IllegalStateException("InMemoryIdentityResolver is strictly restricted to explicit test mode. "
                    + "Set campx.persistence.mode=test or configure PostgreSQL database credentials.");
        }

        if (!isDatabaseConfigured() || com.campx.gateway.identity.GatewayDatabaseManager.resolveJdbcUrl() == null
                || com.campx.gateway.identity.GatewayDatabaseManager.resolveJdbcUrl().trim().isEmpty()) {
            throw new IllegalStateException("Authoritative PostgreSQL database configuration is required in production-like mode. "
                    + "Set environment variable CAMPX_JDBC_URL or JVM system property campx.jdbc.url, "
                    + "or explicitly configure test mode (campx.persistence.mode=test).");
        }
    }

    public com.campx.gateway.identity.IdentityResolver getIdentityResolver() {
        if (identityResolver == null) {
            synchronized (this) {
                if (identityResolver == null) {
                    if (isDatabaseConfigured()) {
                        identityResolver = new com.campx.gateway.identity.JdbcIdentityResolver();
                    } else if (isTestPersistenceMode()) {
                        identityResolver = new com.campx.gateway.identity.InMemoryIdentityResolver();
                    } else {
                        throw new IllegalStateException("Authoritative database configuration missing. "
                                + "In-memory identity resolution is strictly restricted to explicit test mode. "
                                + "Configure PostgreSQL database credentials (e.g., CAMPX_JDBC_URL) or set campx.persistence.mode=test for testing.");
                    }
                }
            }
        }
        return identityResolver;
    }

    public void setIdentityResolver(com.campx.gateway.identity.IdentityResolver identityResolver) {
        if (identityResolver instanceof com.campx.gateway.identity.InMemoryIdentityResolver && !isTestPersistenceMode()) {
            throw new IllegalStateException("InMemoryIdentityResolver is strictly restricted to explicit test mode. "
                    + "Set campx.persistence.mode=test before assigning in-memory resolver.");
        }
        this.identityResolver = identityResolver;
        if (identityResolver != null && this.identityResolutionEnabled == null) {
            this.identityResolutionEnabled = true;
        }
    }

    public boolean isIdentityResolutionEnabled() {
        if (identityResolutionEnabled != null) {
            return identityResolutionEnabled;
        }
        String configured = System.getProperty("campx.identity.resolution.enabled");
        if (configured == null || configured.trim().isEmpty()) {
            configured = System.getenv("CAMPX_IDENTITY_RESOLUTION_ENABLED");
        }
        if (configured != null && !configured.trim().isEmpty()) {
            return Boolean.parseBoolean(configured.trim());
        }
        if (identityResolver != null) {
            return true;
        }
        return isDatabaseConfigured();
    }

    public void setIdentityResolutionEnabled(boolean identityResolutionEnabled) {
        this.identityResolutionEnabled = identityResolutionEnabled;
    }

    public com.campx.gateway.security.GatewayRateLimiter getRateLimiter() {
        if (rateLimiter == null) {
            synchronized (this) {
                if (rateLimiter == null) {
                    rateLimiter = new com.campx.gateway.security.GatewayRateLimiter();
                }
            }
        }
        return rateLimiter;
    }

    public void setRateLimiter(com.campx.gateway.security.GatewayRateLimiter rateLimiter) {
        this.rateLimiter = rateLimiter;
    }

    public static boolean isDatabaseConfigured() {
        if (isTestPersistenceMode()) {
            return false;
        }

        String dbEnabled = System.getProperty("campx.db.enabled");
        if ("false".equalsIgnoreCase(dbEnabled)) {
            return false;
        }

        String url = com.campx.gateway.identity.GatewayDatabaseManager.resolveJdbcUrl();
        return url != null && !url.trim().isEmpty();
    }
}
