package com.campx.cadm.users.audit;

/**
 * Boundary for irreversible Supabase Auth calls (US-012 sequencing; US-014 owns real adapter).
 * Must not be invoked unless durable audit intent was confirmed.
 */
public interface ExternalAuthCallGate {

    Result invite(String idempotencyRef);

    final class Result {
        public final boolean success;
        public final String code;
        public final String detail;

        public Result(boolean success, String code, String detail) {
            this.success = success;
            this.code = code;
            this.detail = detail;
        }
    }

    /** Test double that records whether an irreversible call was attempted. */
    final class RecordingStub implements ExternalAuthCallGate {
        private int callCount;
        private String lastIdempotencyRef;
        private boolean failNext;

        public void failNext(boolean fail) {
            this.failNext = fail;
        }

        public int getCallCount() {
            return callCount;
        }

        public String getLastIdempotencyRef() {
            return lastIdempotencyRef;
        }

        @Override
        public Result invite(String idempotencyRef) {
            callCount++;
            lastIdempotencyRef = idempotencyRef;
            if (failNext) {
                failNext = false;
                return new Result(false, "AUTH_FAILED", "stub failure");
            }
            return new Result(true, "AUTH_OK", "stub success");
        }
    }
}
