package com.limelight.foldcade;

/**
 * Android-independent: where one analog trigger rests, learned while it is used, so a trigger
 * that never reads 0 still reads 0 when let go. The Thor's triggers rest at about 20% of their
 * travel under LineageOS, above Moonlight's 13% dead zone, so without this the PC sees both held
 * a little all the time and games never see them pressed.
 *
 * The resting point is the lowest reading seen. Android reads exactly 0 before a trigger's first
 * report and after its device resets, so 0 says nothing about where it rests. A reading above
 * {@link #MAX_REST} is a press, never a rest. A rest no higher than the dead zone is left to the
 * dead zone, so a trigger that rests near 0 reads as it always has.
 */
public final class TriggerRest {
    /** The highest reading taken as a resting point. The Thor's triggers rest between 0.17 and 0.22. */
    static final float MAX_REST = 0.35f;

    private float rest = Float.POSITIVE_INFINITY;

    /**
     * A reading from 0 to 1 with the resting point taken off and the travel above it stretched to
     * fill 0 to 1 again, so a full pull still reads 1. The caller's dead zone applies afterwards.
     */
    public float apply(float value, float deadzone) {
        if (value <= 0f) {
            return value;
        }
        if (value <= MAX_REST && value < rest) {
            rest = value;
        }
        if (rest <= deadzone || rest > MAX_REST) {
            return value;
        }
        if (value <= rest) {
            return 0f;
        }
        return (value - rest) / (1f - rest);
    }
}
