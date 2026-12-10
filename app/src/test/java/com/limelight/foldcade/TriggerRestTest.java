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
    private static int sent(TriggerRest trigger, int value) {
        float out = trigger.apply(raw(value));
        return out <= DEADZONE ? 0 : (int) (out * 0xFF);
    }

    @Test public void theThorsTriggerReadsZeroAtRestAndFullAtTheEndOfItsPull() {
        TriggerRest zl = new TriggerRest();
        int[] out = new int[THOR_ZL.length];
        for (int i = 0; i < THOR_ZL.length; i++) out[i] = sent(zl, THOR_ZL[i]);
        // Every release, which rests anywhere from 50 to 54, reaches the PC as 0.
        assertEquals(0, out[0]);
        assertEquals(0, out[46]);
        assertEquals(0, out[84]);
        assertEquals(0, out[out.length - 1]);
        // A full pull still reaches (nearly) all the way, and the quick tap is a press too.
        assertTrue(out[69] >= 250);
        assertTrue(out[89] >= 250);
        // The pull rises from 0 to full without stepping back.
        for (int i = 47; i <= 69; i++) assertTrue("pull " + i, out[i] >= out[i - 1]);
    }

    @Test public void theFirstPullOfAStreamCountsBeforeAnyRelease() {
        // The first report is already part-way in: it is a press, not where the trigger rests.
        TriggerRest zl = new TriggerRest();
        sent(zl, 80);
        assertTrue(sent(zl, 95) > 0);
        // And it reads close to a trigger whose rest is already known.
        TriggerRest known = new TriggerRest();
        sent(known, 50);
        assertEquals(sent(known, 140), sent(zl, 140), 12);
    }

    @Test public void zeroBeforeTheFirstReportOrAfterAResetTellsNothing() {
        TriggerRest zl = new TriggerRest();
        assertEquals(0f, zl.apply(0f), 0f);
        assertEquals(0, sent(zl, 50));
        // A device reset reads 0 until the trigger next reports. That is not where it rests.
        assertEquals(0f, zl.apply(0f), 0f);
        assertEquals(0, sent(zl, 54));
        assertTrue(sent(zl, 200) > 0);
    }

    @Test public void aTriggerHeldWhenTheStreamStartsIsAPress() {
        TriggerRest zl = new TriggerRest();
        assertTrue(sent(zl, 254) >= 250);
        assertEquals(0, sent(zl, 50));
    }

    @Test public void aStrayLowReadingCannotUndoIt() {
        TriggerRest zl = new TriggerRest();
        sent(zl, 5);
        assertEquals(0, sent(zl, 54));
        assertTrue(sent(zl, 254) >= 250);
    }

    @Test public void onlyTheThorsOwnPadIsCorrected() {
        assertTrue(TriggerRest.appliesTo("AYN", 0x045e, 0x028e, "Xbox Wireless Controller"));
        // A wired Xbox 360 pad has the same ids but its own name, and rests at 0.
        assertFalse(TriggerRest.appliesTo("AYN", 0x045e, 0x028e, "Microsoft X-Box 360 pad"));
        assertFalse(TriggerRest.appliesTo("Google", 0x045e, 0x028e, "Xbox Wireless Controller"));
        assertFalse(TriggerRest.appliesTo("AYN", 0x045e, 0x0b13, "Xbox Wireless Controller"));
        assertFalse(TriggerRest.appliesTo(null, 0x045e, 0x028e, null));
    }
}
