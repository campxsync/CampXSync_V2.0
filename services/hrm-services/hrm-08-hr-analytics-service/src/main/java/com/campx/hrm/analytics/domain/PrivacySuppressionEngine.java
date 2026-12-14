package com.campx.hrm.analytics.domain;

import com.campx.hrm.analytics.util.ProblemJson;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Privacy & Suppression Engine (US-015) + Bounded Query Validator (US-016):
 *  - Hard floor k >= 5 cohort anonymity (K_SUPPRESSED)
 *  - Exit-reason l-diversity: >= l distinct reasons (default 2) AND max single share < maxSharePct (default 90%)
 *  - Deterministic complementary suppression with PARENT_TOTAL_FALLBACK
 *  - Cross-query differencing guard (403 DIFFERENCING_GUARD_TRIGGERED when cohort delta < k)
 *  - Bounded query/dimension/date-span/pagination validation
 */
public final class PrivacySuppressionEngine {

    public static final int HARD_K_FLOOR = 5;

    public static final Set<String> ALLOWLISTED_DIMENSIONS = Collections.unmodifiableSet(new HashSet<String>(Arrays.asList(
            "collegeId", "campusId", "departmentId", "cadre", "gender",
            "designation", "highestQualification", "tenureBand", "periodKey", "exitReasonCategory"
    )));

    private final ConcurrentHashMap<String, List<QueryObservation>> recentQueries =
            new ConcurrentHashMap<String, List<QueryObservation>>();

    public static final class CellInput {
        public final String key;
        public final int cohortSize;
        public final BigDecimal metricValue;

        public CellInput(String key, int cohortSize, BigDecimal metricValue) {
            this.key = key;
            this.cohortSize = cohortSize;
            this.metricValue = metricValue;
        }
    }

    public static final class SuppressedCell {
        public final String key;
        public final Integer cohortSize;       // null when suppressed
        public final BigDecimal metricValue;   // null when suppressed
        public final String suppressionStatus; // VISIBLE | K_SUPPRESSED | L_SUPPRESSED | COMPLEMENTARY_SUPPRESSED

        public SuppressedCell(String key, Integer cohortSize, BigDecimal metricValue, String suppressionStatus) {
            this.key = key;
            this.cohortSize = cohortSize;
            this.metricValue = metricValue;
            this.suppressionStatus = suppressionStatus;
        }

        public Map<String, Object> toMap() {
            Map<String, Object> m = new LinkedHashMap<String, Object>();
            m.put("dimensionValue", key);
            m.put("cohortSize", cohortSize);
            m.put("metricValue", metricValue);
            m.put("suppressionStatus", suppressionStatus);
            return m;
        }
    }

    public static final class SuppressionResult {
        public final List<SuppressedCell> cells;
        public final Integer parentTotalCohort;      // null on PARENT_TOTAL_FALLBACK
        public final BigDecimal parentTotalValue;    // null on PARENT_TOTAL_FALLBACK
        public final String parentTotalStatus;       // VISIBLE | K_SUPPRESSED | PARENT_TOTAL_FALLBACK

        public SuppressionResult(List<SuppressedCell> cells, Integer parentTotalCohort,
                                 BigDecimal parentTotalValue, String parentTotalStatus) {
            this.cells = cells;
            this.parentTotalCohort = parentTotalCohort;
            this.parentTotalValue = parentTotalValue;
            this.parentTotalStatus = parentTotalStatus;
        }
    }

    private static final class QueryObservation {
        final String filterSignature;
        final int cohortSize;
        final long timestampMs;

        QueryObservation(String filterSignature, int cohortSize, long timestampMs) {
            this.filterSignature = filterSignature;
            this.cohortSize = cohortSize;
            this.timestampMs = timestampMs;
        }
    }

    /**
     * Applies k-anonymity + deterministic complementary suppression with PARENT_TOTAL_FALLBACK.
     */
    public SuppressionResult suppressSiblings(List<CellInput> inputs, int kThreshold,
                                              int parentTotalCohort, BigDecimal parentTotalValue) {
        int k = Math.max(HARD_K_FLOOR, kThreshold);
        List<CellInput> sorted = new ArrayList<CellInput>(inputs);
        Collections.sort(sorted, new Comparator<CellInput>() {
            @Override
            public int compare(CellInput a, CellInput b) {
                return a.key.compareTo(b.key);
            }
        });

        // Pass 1: primary k-suppression
        List<Integer> primarySuppressedIdx = new ArrayList<Integer>();
        List<Integer> visibleIdx = new ArrayList<Integer>();
        for (int i = 0; i < sorted.size(); i++) {
            CellInput c = sorted.get(i);
            if (c.cohortSize > 0 && c.cohortSize < k) {
                primarySuppressedIdx.add(Integer.valueOf(i));
            } else if (c.cohortSize >= k) {
                visibleIdx.add(Integer.valueOf(i));
            }
        }

        Set<Integer> complementaryIdx = new HashSet<Integer>();
        String parentStatus = parentTotalCohort > 0 && parentTotalCohort < k ? "K_SUPPRESSED" : "VISIBLE";

        // Pass 2: complementary suppression when exactly 1 sibling is suppressed
        if (primarySuppressedIdx.size() == 1) {
            if (visibleIdx.size() >= 2) {
                // Deterministically suppress the smallest visible sibling (tie-break by key ascending)
                int chosen = visibleIdx.get(0).intValue();
                for (Integer idxObj : visibleIdx) {
                    int idx = idxObj.intValue();
                    CellInput cand = sorted.get(idx);
                    CellInput best = sorted.get(chosen);
                    if (cand.cohortSize < best.cohortSize
                            || (cand.cohortSize == best.cohortSize && cand.key.compareTo(best.key) < 0)) {
                        chosen = idx;
                    }
                }
                complementaryIdx.add(Integer.valueOf(chosen));
            } else {
                // Cannot complement-suppress safely (0 or 1 visible sibling): fall back to suppressing parent total
                parentStatus = "PARENT_TOTAL_FALLBACK";
            }
        }

        Set<Integer> primarySet = new HashSet<Integer>(primarySuppressedIdx);
        List<SuppressedCell> out = new ArrayList<SuppressedCell>(sorted.size());
        for (int i = 0; i < sorted.size(); i++) {
            CellInput c = sorted.get(i);
            if (primarySet.contains(Integer.valueOf(i))) {
                out.add(new SuppressedCell(c.key, null, null, "K_SUPPRESSED"));
            } else if (complementaryIdx.contains(Integer.valueOf(i))) {
                out.add(new SuppressedCell(c.key, null, null, "COMPLEMENTARY_SUPPRESSED"));
            } else {
                out.add(new SuppressedCell(c.key, Integer.valueOf(c.cohortSize), c.metricValue, "VISIBLE"));
            }
        }

        boolean redactParent = !"VISIBLE".equals(parentStatus);
        return new SuppressionResult(
                out,
                redactParent ? null : Integer.valueOf(parentTotalCohort),
                redactParent ? null : parentTotalValue,
                parentStatus
        );
    }

    /**
     * Enforces exit-reason l-diversity: at least lMin distinct reasons (default 2)
     * AND no single reason accounts for >= maxSharePct (default 90%) of total exits,
     * plus k-anonymity on total cohort.
     */
    public SuppressionResult suppressExitReasons(Map<String, Integer> reasonCounts, int kThreshold,
                                                 int lMin, int maxSharePct) {
        int k = Math.max(HARD_K_FLOOR, kThreshold);
        int effL = Math.max(2, lMin);
        int effMaxPct = Math.min(90, Math.max(1, maxSharePct));

        int total = 0;
        int distinctNonZero = 0;
        int maxCount = 0;
        for (Integer cnt : reasonCounts.values()) {
            int c = cnt == null ? 0 : cnt.intValue();
            if (c > 0) {
                total += c;
                distinctNonZero++;
                if (c > maxCount) maxCount = c;
            }
        }

        boolean failsK = total > 0 && total < k;
        boolean failsL = total > 0 && (distinctNonZero < effL || (maxCount * 100.0 / total) >= effMaxPct);

        List<String> keys = new ArrayList<String>(reasonCounts.keySet());
        Collections.sort(keys);

        if (failsK || failsL) {
            String status = failsK ? "K_SUPPRESSED" : "L_SUPPRESSED";
            List<SuppressedCell> suppressed = new ArrayList<SuppressedCell>(keys.size());
            for (String key : keys) {
                suppressed.add(new SuppressedCell(key, null, null, status));
            }
            return new SuppressionResult(suppressed, null, null, status);
        }

        List<CellInput> inputs = new ArrayList<CellInput>(keys.size());
        for (String key : keys) {
            int c = reasonCounts.get(key) == null ? 0 : reasonCounts.get(key).intValue();
            BigDecimal pct = total == 0 ? BigDecimal.ZERO
                    : BigDecimal.valueOf(c * 100.0 / total).setScale(2, BigDecimal.ROUND_HALF_UP);
            inputs.add(new CellInput(key, c, pct));
        }
        return suppressSiblings(inputs, k, total, BigDecimal.valueOf(100));
    }

    /**
     * Cross-query differencing guard: rejects sequential overlapping queries by the same actor
     * whose cohort-size difference falls in (0, k), preventing single-individual inference.
     */
    public void checkAndRecordDifferencing(UUID tenantId, UUID userId, String kpiCode,
                                           String filterSignature, int cohortSize, int kThreshold) {
        if (tenantId == null || userId == null || kpiCode == null) return;
        int k = Math.max(HARD_K_FLOOR, kThreshold);
        String bucketKey = tenantId + "|" + userId + "|" + kpiCode;
        long now = System.currentTimeMillis();
        long windowMs = 30L * 60L * 1000L; // 30-minute sliding window

        List<QueryObservation> list = recentQueries.computeIfAbsent(bucketKey,
                ignored -> Collections.synchronizedList(new ArrayList<QueryObservation>()));

        synchronized (list) {
            // Prune expired
            for (int i = list.size() - 1; i >= 0; i--) {
                if (now - list.get(i).timestampMs > windowMs) {
                    list.remove(i);
                }
            }
            for (QueryObservation prev : list) {
                if (!prev.filterSignature.equals(filterSignature)) {
                    int diff = Math.abs(prev.cohortSize - cohortSize);
                    if (diff > 0 && diff < k) {
                        throw ProblemJson.differencingViolation(
                                "Query blocked by cross-query differencing guard (cohort delta " + diff + " < k=" + k + ").");
                    }
                }
            }
            if (list.size() >= 50) {
                list.remove(0);
            }
            list.add(new QueryObservation(filterSignature, cohortSize, now));
        }
    }

    public void clearDifferencingCache() {
        recentQueries.clear();
    }

    /**
     * Validates bounded query dimensions, date span, and pagination against tenant policy (US-016).
     */
    public void validateBoundedQuery(List<String> dimensions, LocalDate fromDate, LocalDate toDate,
                                     Integer pageLimit, int maxDimensions, int maxDateSpanMonths, int dashboardPageCap) {
        if (dimensions != null) {
            if (dimensions.size() > maxDimensions) {
                throw new ProblemJson.ApiException(422, "HRM08_QUERY_DIMENSIONS_EXCEEDED", "Unprocessable Entity",
                        "Requested " + dimensions.size() + " dimensions exceeds policy cap of " + maxDimensions + ".");
            }
            for (String dim : dimensions) {
                if (!ALLOWLISTED_DIMENSIONS.contains(dim)) {
                    throw new ProblemJson.ApiException(400, "HRM08_INVALID_DIMENSION", "Bad Request",
                            "Dimension '" + dim + "' is not allowlisted.");
                }
            }
        }
        if (fromDate != null && toDate != null) {
            if (toDate.isBefore(fromDate)) {
                throw new ProblemJson.ApiException(400, "HRM08_INVALID_DATE_RANGE", "Bad Request",
                        "toDate must be on or after fromDate.");
            }
            long months = ChronoUnit.MONTHS.between(fromDate, toDate);
            if (months > maxDateSpanMonths) {
                throw new ProblemJson.ApiException(422, "HRM08_DATE_SPAN_EXCEEDED", "Unprocessable Entity",
                        "Date span of " + months + " months exceeds policy cap of " + maxDateSpanMonths + " months.");
            }
        }
        if (pageLimit != null && (pageLimit.intValue() < 1 || pageLimit.intValue() > dashboardPageCap)) {
            throw new ProblemJson.ApiException(422, "HRM08_PAGE_CAP_EXCEEDED", "Unprocessable Entity",
                    "Requested page limit " + pageLimit + " must be between 1 and " + dashboardPageCap + ".");
        }
    }
}
