package com.limelight.foldcade;

import org.junit.Test;
import static org.junit.Assert.*;

public class TriggerRestTest {
    /** Moonlight's trigger dead zone for the Thor's pad, whose triggers report no flat. */
    private static final float DEADZONE = 0.13f;

    /** ZL on a Thor under LineageOS: two slow pulls and a quick tap, raw 0-255, as reported. */
    private static final int[] THOR_ZL = {
        50, 56, 62, 69, 75, 81, 90, 97, 107, 114, 122, 140, 147, 153, 165, 172, 183, 191, 199, 217, 223, 234, 241, 250,
        239, 230, 221, 208, 202, 193, 185, 179, 167, 161, 150, 142, 130, 120, 114, 102, 91, 84, 78, 71, 64, 59, 53,
        59, 64, 72, 78, 83, 91, 97, 103, 111, 123, 134, 140, 148, 156, 167, 175, 189, 196, 203, 223, 235, 243, 254,
        242, 225, 193, 181, 165, 143, 131, 115, 107, 98, 87, 75, 67, 60, 54,
        73, 100, 139, 246, 254, 238, 217, 137, 99, 50,
    };

    private static float raw(int value) { return value / 255f; }

    /** What the PC gets: the reading after the rest and Moonlight's dead zone, as a trigger byte. */
    private static int sent(TriggerRest trigger, float value) {
        float out = trigger.apply(value, DEADZONE);
        return out <= DEADZONE ? 0 : (int) (out * 0xFF);
    }

    @Test public void theThorsTriggerReadsZeroAtRestAndFullAtTheEndOfItsPull() {
        TriggerRest zl = new TriggerRest();
        int[] out = new int[THOR_ZL.length];
        for (int i = 0; i < THOR_ZL.length; i++) out[i] = sent(zl, raw(THOR_ZL[i]));
        // Every release, which rests anywhere from 50 to 54, reaches the PC as 0.
        assertEquals(0, out[0]);
        assertEquals(0, out[46]);
        assertEquals(0, out[84]);
        assertEquals(0, out[out.length - 1]);
        // A full pull still reaches (nearly) all the way.
        assertTrue(out[69] >= 250);
        // And the pull rises from 0 to full without stepping back.
        for (int i = 47; i <= 69; i++) assertTrue("pull " + i, out[i] >= out[i - 1]);
    }

    @Test public void zeroBeforeTheFirstReportOrAfterAResetTellsNothing() {
        TriggerRest zl = new TriggerRest();
        assertEquals(0f, zl.apply(0f, DEADZONE), 0f);
        assertEquals(0, sent(zl, raw(50)));
        // A device reset reads 0 until the trigger next reports. That is not where it rests.
        assertEquals(0f, zl.apply(0f, DEADZONE), 0f);
        assertEquals(0, sent(zl, raw(52)));
        assertTrue(sent(zl, raw(200)) > 0);
    }

    @Test public void aTriggerHeldWhenTheStreamStartsIsAPressNotItsRest() {
        TriggerRest zl = new TriggerRest();
        assertEquals(1f, zl.apply(1f, DEADZONE), 0f);
        assertEquals(raw(200), zl.apply(raw(200), DEADZONE), 0f);
        // Its rest is learned when it comes back.
        assertEquals(0, sent(zl, raw(50)));
    }

    @Test public void aRestFirstSeenMidPullSettlesLower() {
        TriggerRest zl = new TriggerRest();
        // The first report is already on the way in, so it is taken as the rest for now...
        assertEquals(0, sent(zl, raw(70)));
        // ...until the release comes back below it.
        sent(zl, raw(240));
        assertEquals(0, sent(zl, raw(50)));
        assertEquals((int) ((raw(150) - raw(50)) / (1 - raw(50)) * 0xFF), sent(zl, raw(150)));
    }

    @Test public void aTriggerThatRestsInsideTheDeadZoneReadsAsItAlwaysHas() {
        TriggerRest lt = new TriggerRest();
        float[] values = { 0f, 0.02f, 0.3f, 0.75f, 1f, 0.4f, 0.05f, 0f };
        for (float v : values) assertEquals(v, lt.apply(v, DEADZONE), 0f);
    }
}
