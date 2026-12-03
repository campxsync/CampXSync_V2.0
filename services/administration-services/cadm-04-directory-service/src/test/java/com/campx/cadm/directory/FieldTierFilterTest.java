package com.campx.cadm.directory;

import com.campx.cadm.directory.tier.FieldTierFilter;
import org.junit.Test;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.Assert.*;

public class FieldTierFilterTest {

    @Test
    public void stripsT3T4GuardianAndUnknownFieldsForAllRoles() {
        Map<String, Object> raw = new LinkedHashMap<String, Object>();
        raw.put("id", "stu-1");
        raw.put("enrollmentNo", "ENR-1001");
        raw.put("displayName", "Asha Rao");
        raw.put("status", "ACTIVE");
        raw.put("institutionalEmail", "asha.rao@college.edu.test");
        raw.put("institutionalPhone", "9876543210");
        // T3 / T4 / Guardian / Unknown
        raw.put("personalEmail", "asha.personal@mail.test");
        raw.put("personalMobile", "9999988888");
        raw.put("dateOfBirth", "2004-05-12");
        raw.put("homeAddress", "12 MG Road");
        raw.put("guardianName", "Ramesh Rao");
        raw.put("guardianPhone", "9888877777");
        raw.put("governmentId", "AADHAAR-XXXX");
        raw.put("unknownCustomField", "secret");

        Map<String, Object> r04 = FieldTierFilter.filterStudent(raw, "R04", true);
        assertEquals("ENR-1001", r04.get("enrollmentNo"));
        assertEquals("asha.rao@college.edu.test", r04.get("institutionalEmail"));
        assertFalse(r04.containsKey("personalEmail"));
        assertFalse(r04.containsKey("personalMobile"));
        assertFalse(r04.containsKey("dateOfBirth"));
        assertFalse(r04.containsKey("homeAddress"));
        assertFalse(r04.containsKey("guardianName"));
        assertFalse(r04.containsKey("guardianPhone"));
        assertFalse(r04.containsKey("governmentId"));
        assertFalse(r04.containsKey("unknownCustomField"));

        // R10 Faculty list view masks T2 contact
        Map<String, Object> r10List = FieldTierFilter.filterStudent(raw, "R10", false);
        assertEquals("a***@college.edu.test", r10List.get("institutionalEmail"));
        assertEquals("******3210", r10List.get("institutionalPhone"));
    }

    @Test
    public void noFieldsAreEditableByCadm04InV1() {
        assertFalse(FieldTierFilter.isEditableField("displayName"));
        assertFalse(FieldTierFilter.isEditableField("institutionalEmail"));
        assertFalse(FieldTierFilter.isEditableField("unknownField"));
    }
}
