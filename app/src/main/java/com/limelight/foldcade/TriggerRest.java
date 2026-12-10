package com.limelight.foldcade;

/**
 * Android-independent: where one of the Thor's analog triggers rests, so it reads 0 when let go.
 * Under LineageOS the Thor's built-in pad reports its triggers resting at about 20% of their
 * travel, above Moonlight's 13% dead zone, so without this the PC sees ZL and ZR held a little
 * all the time and games never see them pressed.
 *
 * The rest starts at {@link #START}, just above the highest rest measured, so the first pull of a
 * stream already counts from there. It moves down to the lowest reading seen, but never below
 * {@link #FLOOR}, so one stray low reading cannot undo it. Android reads exactly 0 before a
 * trigger's first report and after its device resets, which says nothing about where it rests.
 *
 * Only the Thor's pad gets this ({@link #appliesTo}). A trigger that really rests at 0 shows it
 * only in readings this would ignore, so every other controller reads as Moonlight always has.
 */
public final class TriggerRest {
    /** Where the rest starts: raw 56 of 255. The Thor's triggers settle between raw 45 and 54. */
    static final float START = 56 / 255f;
    /** The lowest rest learned. Below it, the dead zone alone keeps a resting trigger at 0. */
    static final float FLOOR = 0.10f;

    private float rest = START;

    /** The Thor's built-in pad, as LineageOS reports it. */
    public static boolean appliesTo(String manufacturer, int vendorId, int productId, String name) {
        return "AYN".equalsIgnoreCase(manufacturer) && vendorId == 0x045e && productId == 0x028e &&
                "Xbox Wireless Controller".equals(name);
    }

    /**
     * A reading from 0 to 1 with the rest taken off and the travel above it stretched to fill
     * 0 to 1 again, so a full pull still reads 1. The caller's dead zone applies afterwards.
     */
    public float apply(float value) {
        if (value <= 0f) {
            return value;
        }
        if (value < rest) {
            rest = Math.max(value, FLOOR);
        }
        if (value <= rest) {
            return 0f;
        }
        return (value - rest) / (1f - rest);
    }
}
