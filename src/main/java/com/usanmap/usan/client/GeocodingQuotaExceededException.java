package com.usanmap.usan.client;

public class GeocodingQuotaExceededException extends RuntimeException {
    public GeocodingQuotaExceededException() {
        super("사용량이 한도를 초과했습니다.");
    }

    public static boolean isCausedBy(Throwable failure) {
        for (Throwable cause = failure; cause != null; cause = cause.getCause()) {
            if (cause instanceof GeocodingQuotaExceededException) return true;
        }
        return false;
    }
}
