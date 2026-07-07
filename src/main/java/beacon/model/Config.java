package beacon.model;

// App-wide constants and the pixel/feet conversion. Mirrors the constants in the reference
// JavaScript app so distances and walk times match.
public final class Config {

    private Config() { } // constants only, never instantiated

    // Pixels-to-feet scale for the whole app: feet = pixels * FEET_PER_PIXEL. Calibrated from the
    // University Hall Level 1 floor plan's scale bar, where 60 feet spans 95 px on the plan
    // (60.0 / 95.0 = 0.63). This is the one place to edit the scale.
    public static final double FEET_PER_PIXEL = 0.63;

    public static final double WALK_FEET_PER_SEC = 4.4; // average comfortable indoor walking speed

    // Rounds a raw feet value to the nearest 5 ft, with a 5 ft minimum, to keep displayed
    // distances tidy and avoid fake precision.
    public static int feetRound(double feet) {
        return (int) Math.max(5, Math.round(feet / 5.0) * 5);
    }

    // Formats seconds as a friendly walk time, e.g. "1 min 20 sec".
    public static String formatTime(double seconds) {
        long s = Math.round(seconds);
        if (s < 60) return s + " sec";
        long m = s / 60;
        long rem = s % 60;
        return rem == 0 ? m + " min" : m + " min " + rem + " sec";
    }
}
