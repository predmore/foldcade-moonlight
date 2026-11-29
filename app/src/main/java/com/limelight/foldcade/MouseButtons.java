package com.limelight.foldcade;

/**
 * The PC's mouse buttons, shared by the pad's gestures and the click bar. Each can hold a button;
 * the PC sees one press from the first hold until the last one lets go. So a tap on the pad while
 * Click is held, or Click pressed during a pad drag, does not drop what the other is holding.
 */
public final class MouseButtons {
    public interface Output { void button(boolean right, boolean down); }

    public static final int PAD = 0, BAR = 1;

    private final Output output;
    // [left, right][pad, bar]
    private final boolean[][] held = new boolean[2][2];

    public MouseButtons(Output output) { this.output = output; }

    public void button(int source, boolean right, boolean down) {
        boolean[] holders = held[right ? 1 : 0];
        boolean before = holders[PAD] || holders[BAR];
        holders[source] = down;
        boolean after = holders[PAD] || holders[BAR];
        if (before != after) output.button(right, after);
    }
}
