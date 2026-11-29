package com.campx.cadm.profile.service;

/**
 * CADM-01-US-009 version check (service-level).
 * Plain language: a save with a stale version must refuse and change nothing.
 */
public final class VersionCheck {

    public static final class Result {
        public final boolean accepted;
        public final String code;
        public final String detail;
        public final int winnerVersion;

        private Result(boolean accepted, String code, String detail, int winnerVersion) {
            this.accepted = accepted;
            this.code = code;
            this.detail = detail;
            this.winnerVersion = winnerVersion;
        }
    }

    private VersionCheck() {
    }

    public static Result check(Integer expectedVersion, Integer currentVersion) {
        if (currentVersion == null) {
            return new Result(false, "CADM01_VERSION_MISSING",
                    "Current version is unavailable for this item.", -1);
        }
        if (expectedVersion == null) {
            return new Result(false, "CADM01_VERSION_REQUIRED",
                    "A version is required on every save attempt.", currentVersion.intValue());
        }
        if (expectedVersion.intValue() != currentVersion.intValue()) {
            return new Result(false, "CADM01_VERSION_CONFLICT",
                    "The data changed since you loaded it. Reload and try again.",
                    currentVersion.intValue());
        }
        return new Result(true, "OK", "Version matches.", currentVersion.intValue());
    }

    /**
     * Simulates two concurrent save attempts against the same current version.
     * Exactly one wins when both expect the same current version.
     */
    public static int[] concurrentWinners(int currentVersion, int expectedA, int expectedB) {
        Result a = check(Integer.valueOf(expectedA), Integer.valueOf(currentVersion));
        int afterA = a.accepted ? currentVersion + 1 : currentVersion;
        Result b = check(Integer.valueOf(expectedB), Integer.valueOf(afterA));
        int wins = 0;
        if (a.accepted) wins++;
        if (b.accepted) wins++;
        return new int[]{wins, afterA + (b.accepted ? 1 : 0)};
    }
}
