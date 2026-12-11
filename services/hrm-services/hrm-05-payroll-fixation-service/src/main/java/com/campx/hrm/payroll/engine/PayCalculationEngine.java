package com.campx.hrm.payroll.engine;

import com.campx.hrm.payroll.util.JsonUtil;
import com.campx.hrm.payroll.util.ProblemJson;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Deterministic BigDecimal calculation engine & DAG formula cycle detector for HRM-05 (US-010, US-012, US-016).
 * Zero float/double types used anywhere in monetary calculations.
 * Computes Gross & Total CTC structures only — zero net-pay, proration, or payslip math (HRM05-OD-13).
 */
public final class PayCalculationEngine {

    private static final BigDecimal HUNDRED = new BigDecimal("100");
    private static final BigDecimal TWELVE = new BigDecimal("12");

    private PayCalculationEngine() {}

    public static final class ComponentInput {
        public final String code;
        public final String name;
        public final String category;
        public final String formulaType;
        public final String dependsOnCode;
        public final BigDecimal value;
        public final String roundingMode;
        public final int roundingScale;
        public final int displayOrder;

        public ComponentInput(String code, String name, String category, String formulaType,
                              String dependsOnCode, BigDecimal value, String roundingMode,
                              int roundingScale, int displayOrder) {
            this.code = code;
            this.name = name;
            this.category = category;
            this.formulaType = formulaType;
            this.dependsOnCode = dependsOnCode;
            this.value = value == null ? BigDecimal.ZERO : value;
            this.roundingMode = roundingMode == null ? "HALF_UP" : roundingMode;
            this.roundingScale = (roundingScale == 0 || roundingScale == 2) ? roundingScale : 2;
            this.displayOrder = displayOrder;
        }
    }

    public static final class CalculatedLine {
        public final String code;
        public final String name;
        public final String category;
        public final BigDecimal monthlyAmount;
        public final BigDecimal annualAmount;
        public final String roundingApplied;
        public final int displayOrder;

        public CalculatedLine(String code, String name, String category, BigDecimal monthlyAmount,
                              BigDecimal annualAmount, String roundingApplied, int displayOrder) {
            this.code = code;
            this.name = name;
            this.category = category;
            this.monthlyAmount = monthlyAmount;
            this.annualAmount = annualAmount;
            this.roundingApplied = roundingApplied;
            this.displayOrder = displayOrder;
        }

        public Map<String, Object> toMap() {
            Map<String, Object> m = new LinkedHashMap<String, Object>();
            m.put("componentCode", code);
            m.put("componentName", name);
            m.put("category", category);
            m.put("monthlyAmount", monthlyAmount.setScale(2, RoundingMode.HALF_UP).toPlainString());
            m.put("annualAmount", annualAmount.setScale(2, RoundingMode.HALF_UP).toPlainString());
            m.put("roundingApplied", roundingApplied);
            m.put("displayOrder", Integer.valueOf(displayOrder));
            return m;
        }
    }

    public static final class CalculationResult {
        public final List<CalculatedLine> lines;
        public final BigDecimal grossMonthly;
        public final BigDecimal totalCtcMonthly;
        public final BigDecimal totalCtcAnnual;

        public CalculationResult(List<CalculatedLine> lines, BigDecimal grossMonthly,
                                 BigDecimal totalCtcMonthly, BigDecimal totalCtcAnnual) {
            this.lines = lines;
            this.grossMonthly = grossMonthly;
            this.totalCtcMonthly = totalCtcMonthly;
            this.totalCtcAnnual = totalCtcAnnual;
        }
    }

    /**
     * Validates component formula dependencies as a strict DAG; rejects cycles with 422 FORMULA_CYCLE_DETECTED (US-010).
     */
    public static void validateNoCycles(List<ComponentInput> components) {
        Map<String, String> edges = new HashMap<String, String>();
        for (ComponentInput c : components) {
            String dep = c.dependsOnCode;
            if ((dep == null || dep.isEmpty()) && "PCT_OF_BASIC".equals(c.formulaType)) {
                dep = "BASIC";
            } else if ((dep == null || dep.isEmpty()) && "PCT_OF_GROSS".equals(c.formulaType)) {
                dep = "GROSS";
            }
            if (dep != null && !dep.isEmpty()) {
                edges.put(c.code.toUpperCase(), dep.toUpperCase());
            }
        }
        // Check BASIC depending on GROSS while another EARNING depends on BASIC (or direct self/mutual cycle)
        for (String start : edges.keySet()) {
            Set<String> visited = new HashSet<String>();
            String cur = start;
            while (cur != null) {
                if (!visited.add(cur)) {
                    throw new ProblemJson.ApiException(422, "FORMULA_CYCLE_DETECTED", "Unprocessable Entity",
                            "Circular component formula dependency detected involving " + cur);
                }
                cur = edges.get(cur);
                if ("GROSS".equals(cur) && edges.containsKey("BASIC") && "GROSS".equals(edges.get("BASIC"))
                        && "BASIC".equals(start)) {
                    throw new ProblemJson.ApiException(422, "FORMULA_CYCLE_DETECTED", "Unprocessable Entity",
                            "Circular component formula dependency detected: BASIC cannot depend on GROSS.");
                }
            }
        }
        // Explicit check: if BASIC depends on GROSS and any component is PCT_OF_BASIC -> cycle
        if ("GROSS".equals(edges.get("BASIC"))) {
            for (Map.Entry<String, String> e : edges.entrySet()) {
                if ("BASIC".equals(e.getValue())) {
                    throw new ProblemJson.ApiException(422, "FORMULA_CYCLE_DETECTED", "Unprocessable Entity",
                            "Circular component formula dependency detected between BASIC and " + e.getKey());
                }
            }
        }
    }

    public static CalculationResult calculate(List<ComponentInput> components) {
        validateNoCycles(components);
        BigDecimal basicAmount = BigDecimal.ZERO;
        // Pass 1: FIXED components (and identify BASIC)
        Map<String, BigDecimal> resolved = new LinkedHashMap<String, BigDecimal>();
        for (ComponentInput c : components) {
            if ("FIXED".equals(c.formulaType) || "SLAB".equals(c.formulaType)) {
                BigDecimal amt = round(c.value, c.roundingMode, c.roundingScale);
                resolved.put(c.code, amt);
                if ("BASIC".equalsIgnoreCase(c.code)) {
                    basicAmount = amt;
                }
            }
        }
        // Pass 2: PCT_OF_BASIC
        for (ComponentInput c : components) {
            if ("PCT_OF_BASIC".equals(c.formulaType)) {
                BigDecimal raw = basicAmount.multiply(c.value).divide(HUNDRED, 8, RoundingMode.HALF_UP);
                resolved.put(c.code, round(raw, c.roundingMode, c.roundingScale));
            }
        }
        // Preliminary Gross (EARNING + ALLOWANCE + REIMBURSEMENT already resolved)
        BigDecimal prelimGross = BigDecimal.ZERO;
        for (ComponentInput c : components) {
            if (isGrossCategory(c.category) && resolved.containsKey(c.code)) {
                prelimGross = prelimGross.add(resolved.get(c.code));
            }
        }
        // Pass 3: PCT_OF_GROSS
        for (ComponentInput c : components) {
            if ("PCT_OF_GROSS".equals(c.formulaType)) {
                BigDecimal raw = prelimGross.multiply(c.value).divide(HUNDRED, 8, RoundingMode.HALF_UP);
                resolved.put(c.code, round(raw, c.roundingMode, c.roundingScale));
            }
        }

        List<CalculatedLine> lines = new ArrayList<CalculatedLine>();
        BigDecimal grossMonthly = BigDecimal.ZERO;
        BigDecimal employerContribMonthly = BigDecimal.ZERO;
        for (ComponentInput c : components) {
            BigDecimal mAmt = resolved.containsKey(c.code) ? resolved.get(c.code) : BigDecimal.ZERO;
            BigDecimal mScaled = mAmt.setScale(2, RoundingMode.HALF_UP);
            BigDecimal aScaled = mScaled.multiply(TWELVE).setScale(2, RoundingMode.HALF_UP);
            lines.add(new CalculatedLine(
                    c.code, c.name, c.category, mScaled, aScaled,
                    c.roundingMode + ":" + c.roundingScale, c.displayOrder
            ));
            if (isGrossCategory(c.category)) {
                grossMonthly = grossMonthly.add(mScaled);
            } else if ("EMPLOYER_CONTRIBUTION".equals(c.category)) {
                employerContribMonthly = employerContribMonthly.add(mScaled);
            }
        }
        BigDecimal totalCtcMonthly = grossMonthly.add(employerContribMonthly).setScale(2, RoundingMode.HALF_UP);
        BigDecimal totalCtcAnnual = totalCtcMonthly.multiply(TWELVE).setScale(2, RoundingMode.HALF_UP);
        return new CalculationResult(lines, grossMonthly.setScale(2, RoundingMode.HALF_UP), totalCtcMonthly, totalCtcAnnual);
    }

    public static BigDecimal round(BigDecimal value, String mode, int scale) {
        RoundingMode rm = parseRoundingMode(mode);
        return value.setScale(scale, rm).setScale(2, RoundingMode.HALF_UP);
    }

    public static RoundingMode parseRoundingMode(String mode) {
        if ("CEILING".equalsIgnoreCase(mode)) return RoundingMode.CEILING;
        if ("FLOOR".equalsIgnoreCase(mode)) return RoundingMode.FLOOR;
        if ("HALF_EVEN".equalsIgnoreCase(mode)) return RoundingMode.HALF_EVEN;
        return RoundingMode.HALF_UP;
    }

    private static boolean isGrossCategory(String cat) {
        return "EARNING".equals(cat) || "ALLOWANCE".equals(cat) || "REIMBURSEMENT".equals(cat);
    }

    /**
     * Canonical RFC 8785 JCS SHA-256 hex digest for sealed fixation snapshots & batches (US-042).
     */
    public static String canonicalSha256(Object payload) {
        try {
            String jcs = JsonUtil.toCanonicalJson(payload);
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(jcs.getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder(digest.length * 2);
            for (byte b : digest) {
                hex.append(String.format("%02x", Integer.valueOf(b & 0xff)));
            }
            return hex.toString();
        } catch (Exception ex) {
            throw new IllegalStateException("SHA-256 computation failed");
        }
    }
}
