package com.campx.cadm.users.exception;

public class ProfileVersionConflictException extends RuntimeException {
    private final int expectedVersion;
    private final Integer currentVersion;

    public ProfileVersionConflictException(int expectedVersion, Integer currentVersion) {
        super("Profile version conflict: expected " + expectedVersion
                + (currentVersion == null ? "" : ", current " + currentVersion));
        this.expectedVersion = expectedVersion;
        this.currentVersion = currentVersion;
    }

    public int getExpectedVersion() {
        return expectedVersion;
    }

    public Integer getCurrentVersion() {
        return currentVersion;
    }

    public String getErrorCode() {
        return "CADM02_VERSION_CONFLICT";
    }
}
