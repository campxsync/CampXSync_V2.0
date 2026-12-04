package com.campx.cadm.resources.adapter;

import com.campx.cadm.resources.security.CollegeScopeGuard;

import java.util.UUID;

/**
 * Fail-closed room source adapter (Step 0 / D-3):
 * No room-owning service contract exists today (core.rooms has 0 writers).
 * Always fails closed with 503 dependency-unavailable; never bypasses via direct SQL.
 */
public class RoomSourceAdapter {

    public String searchRoomsRaw(CollegeScopeGuard.Scope scope, String search, int limit, int offset) {
        throw new SourceAdapterException(
                "CADM05_ROOM_DEPENDENCY_UNAVAILABLE",
                503,
                "Dependency not available: no verified room-owning service contract exists (Step 0 D-3). No database bypass is performed.");
    }

    public String getRoomDetailRaw(CollegeScopeGuard.Scope scope, UUID roomId) {
        throw new SourceAdapterException(
                "CADM05_ROOM_DEPENDENCY_UNAVAILABLE",
                503,
                "Dependency not available: no verified room-owning service contract exists (Step 0 D-3). No database bypass is performed.");
    }
}
