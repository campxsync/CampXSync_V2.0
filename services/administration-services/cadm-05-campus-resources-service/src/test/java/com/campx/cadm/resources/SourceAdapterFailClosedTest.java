package com.campx.cadm.resources;

import com.campx.cadm.resources.adapter.IadmCampusSourceAdapter;
import com.campx.cadm.resources.adapter.RoomSourceAdapter;
import com.campx.cadm.resources.adapter.SourceAdapterException;
import com.campx.cadm.resources.security.CollegeScopeGuard;
import com.campx.cadm.resources.service.Cadm05DomainService;
import org.junit.Test;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

public class SourceAdapterFailClosedTest {

    private static final CollegeScopeGuard.Scope SCOPE = new CollegeScopeGuard.Scope(
            UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), "COLLEGE_ADMIN", "R04");

    @Test
    public void roomAdapterFailsClosedWithDependencyUnavailable() {
        RoomSourceAdapter adapter = new RoomSourceAdapter();
        try {
            adapter.searchRoomsRaw(SCOPE, null, 25, 0);
            fail("Expected 503 dependency unavailable");
        } catch (SourceAdapterException ex) {
            assertEquals(503, ex.getHttpStatus());
            assertEquals("CADM05_ROOM_DEPENDENCY_UNAVAILABLE", ex.getErrorCode());
        }
    }

    @Test
    public void campusAdapterFailsClosedWhenIadm01IsDown() {
        IadmCampusSourceAdapter adapter = new IadmCampusSourceAdapter("http://127.0.0.1:19999", 500);
        try {
            adapter.listCampusesRaw(SCOPE, "ACTIVE", null, 25, 0);
            fail("Expected 503 when IADM-01 is unreachable");
        } catch (SourceAdapterException ex) {
            assertEquals(503, ex.getHttpStatus());
            assertEquals("CADM05_SOURCE_UNAVAILABLE", ex.getErrorCode());
        }
    }

    @Test
    @SuppressWarnings("unchecked")
    public void paginationCapAndVerbatimStatusApplied() {
        assertEquals(25, Cadm05DomainService.normalizeLimit(null));
        assertEquals(25, Cadm05DomainService.normalizeLimit(0));
        assertEquals(100, Cadm05DomainService.normalizeLimit(500));

        IadmCampusSourceAdapter stubCampus = new IadmCampusSourceAdapter("http://127.0.0.1:19999", 500) {
            @Override
            public String listCampusesRaw(CollegeScopeGuard.Scope scope, String status, String search, int limit, int offset) {
                return "{\"campuses\":["
                        + "{\"id\":\"11111111-1111-1111-1111-111111111111\",\"collegeId\":\"" + scope.collegeId + "\",\"code\":\"MAIN\",\"name\":\"Main Campus\",\"isPrimary\":true,\"status\":\"ACTIVE\",\"updatedAt\":\"2026-12-04T00:00:00Z\"},"
                        + "{\"id\":\"22222222-2222-2222-2222-222222222222\",\"collegeId\":\"" + scope.collegeId + "\",\"code\":\"OLD\",\"name\":\"Old Campus\",\"isPrimary\":false,\"status\":\"INACTIVE\",\"updatedAt\":\"2026-12-04T00:00:00Z\"}"
                        + "]}";
            }
        };

        Cadm05DomainService svc = new Cadm05DomainService(null, stubCampus, new RoomSourceAdapter());
        Map<String, Object> res = svc.listCampuses(SCOPE, null, null, null);
        List<Map<String, Object>> items = (List<Map<String, Object>>) res.get("items");
        assertEquals(1, items.size());
        assertEquals("ACTIVE", items.get(0).get("status"));
        assertEquals("unknown", items.get(0).get("operationalAvailability"));
        assertTrue(Boolean.TRUE.equals(items.get(0).get("readOnly")));
    }
}
