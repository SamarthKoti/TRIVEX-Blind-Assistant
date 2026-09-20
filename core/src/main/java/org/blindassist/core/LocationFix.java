package org.blindassist.core;

/** Reject missing, stale and malformed fixes before displaying or saving them. */
public final class LocationFix {
    private LocationFix() {}
    public static boolean valid(long ageNanos,double latitude,double longitude,boolean hasAccuracy,float accuracy) {
        return ageNanos>=0 && ageNanos<=10_000_000_000L
            && Double.isFinite(latitude) && Math.abs(latitude)<=90
            && Double.isFinite(longitude) && Math.abs(longitude)<=180
            && hasAccuracy && Float.isFinite(accuracy) && accuracy>=0;
    }
}
