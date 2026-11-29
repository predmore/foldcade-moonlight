package com.limelight.foldcade;

/**
 * Android-independent relative touchpad state machine. Coordinates are density-independent pixels.
 *
 * A left tap is held for {@link #DOUBLE_TAP_MS} so a second touch can turn it into a drag without
 * the PC seeing a double-click first. The owner calls {@link #tapTimeout()} once that window passes.
 * A quick second tap still sends a double-click. A second touch that stays down for {@link #HOLD_MS}
 * presses the left button: the drag. One that lands close to the tap may also slide straight
 * into the drag; one farther off that slides first was a click and then a cursor move. The owner calls {@link #holdTimeout()} once
 * that hold passes, and a {@link DragWatcher} hears when the button goes down and comes back up.
 *
 * The scroll strip at the pad's edge is a wheel: sliding toward its bottom scrolls down, and a
 * tap on its top or bottom half scrolls one notch. It ignores the natural-scrolling setting,
 * which only turns the two-finger scroll around.
 */
public final class TouchpadGesture {
    /** How long a tap waits for the second touch that makes it a drag, from lift to touch. */
    public static final long DOUBLE_TAP_MS = 350;
    /** The longest touch that still counts as a tap. */
    public static final long TAP_MS = 300;
    /** How long the second touch stays down before the drag takes hold. No shorter than a tap, so a slow double-tap stays one. */
    public static final long HOLD_MS = TAP_MS;
    /** How far from the tap the second touch may land and still hold into a drag, in dp. */
    public static final float RETOUCH_DP = 80;
    /** One wheel notch, in Windows' high-resolution scroll units. */
    public static final short NOTCH = 120;

    /**
     * The gestures the pad's hints teach, each reported the first time and every time it happens.
     * Names are stored once learned. DRAG_HOLD replaced DRAG when its hint began teaching the
     * hold, so players who retired the old double-tap hint see the new one once.
     */
    public enum Gesture { CLICK, RIGHT_CLICK, SCROLL, DRAG_HOLD }

    public interface Learner { void used(Gesture gesture); }

    /** Hears the drag take hold (the left button goes down) and let go. */
    public interface DragWatcher { void dragging(boolean on); }

    public interface Output {
        void move(short x, short y);
        void button(boolean right, boolean down);
        void scroll(short vertical, short horizontal);
    }

    private final Output output;
    private final float slop;
    private float x, y, originX, originY, travel, remainderX, remainderY, scrollX, scrollY;
    private float tapX, tapY;
    private long started, lastMove, lastTap = -1000;
    private int maxPointers;
    // pendingTap: a left tap not yet sent. armed: a second touch on that tap, not yet a drag or a tap.
    private boolean dragging, active, moved, lifted, pendingTap, armed;
    // armedNear: the second touch landed within a few slops of the tap, so sliding drags too.
    private boolean armedNear;
    private Learner learner;
    private DragWatcher dragWatcher;
    private float speed = 1f;
    private boolean natural = true;
    private float stripY, stripOrigin, stripHeight, stripRemainder;
    private long stripStarted;
    private boolean stripActive, stripMoved;

    public TouchpadGesture(Output output, float slop) {
        this.output = output;
        this.slop = slop;
    }

    /** Told of each gesture as it happens, so the pad can retire that gesture's hint. */
    public void setLearner(Learner learner) { this.learner = learner; }

    private void learned(Gesture gesture) { if (learner != null) learner.used(gesture); }

    public void setDragWatcher(DragWatcher watcher) { this.dragWatcher = watcher; }

    /** True while a drag holds the left button. */
    public boolean isDragging() { return dragging; }

    /** Pointer speed: 1 is the default, 0.5 half, 2 double. */
    public void setSpeed(float speed) { this.speed = Math.max(0.25f, Math.min(4f, speed)); }

    /** Natural scrolling moves the page with the fingers; off, two fingers scroll like a wheel. */
    public void setNaturalScroll(boolean natural) { this.natural = natural; }

    public void down(float x, float y, long time) {
        cancel();
        double distance = Math.hypot(x - tapX, y - tapY);
        boolean second = pendingTap && time - lastTap <= DOUBLE_TAP_MS && distance <= RETOUCH_DP;
        armedNear = distance <= slop * 3;
        if (pendingTap && !second) click(false);
        pendingTap = false;
        armed = second;
        this.x = originX = x;
        this.y = originY = y;
        started = lastMove = time;
        maxPointers = 1;
        active = true;
        lastTap = -1000;
    }

    public void pointers(int count, float x, float y, boolean pointerLifted) {
        if (!active) return;
        if (armed) {
            // A second finger on the second touch: the first tap was a plain click.
            armed = false;
            click(false);
        }
        maxPointers = Math.max(maxPointers, count);
        lifted |= pointerLifted;
        this.x = x;
        this.y = y;
        // Adding a second finger changes the centroid, but isn't cursor movement.
        originX = x;
        originY = y;
        if (dragging) {
            endDrag();
            moved = true;
        }
    }

    public void move(float x, float y, int count, long time) {
        if (!active || lifted || maxPointers > 2) return;
        float dx = x - this.x, dy = y - this.y;
        this.x = x;
        this.y = y;
        travel = Math.max(travel, (float)Math.hypot(x - originX, y - originY));
        moved |= travel > slop;
        float gain = acceleration(dx, dy, time - lastMove);
        lastMove = time;
        if (armed && moved) {
            // Far from the tap, sliding is the cursor moving on after a click, not a drag.
            if (armedNear) startDrag();
            else { armed = false; click(false); }
        }
        if (!moved && !dragging) return;
        if (count == 2) {
            // Natural scrolling on both axes: the page follows the fingers.
            float direction = natural ? 1 : -1;
            scrollX += -dx * 4 * direction;
            scrollY += dy * 4 * direction;
            short sx = delta(scrollX), sy = delta(scrollY);
            scrollX -= sx;
            scrollY -= sy;
            output.scroll(sy, sx);
            if (sx != 0 || sy != 0) learned(Gesture.SCROLL);
        } else if (maxPointers == 1) {
            remainderX += dx * gain * speed;
            remainderY += dy * gain * speed;
            short mx = delta(remainderX), my = delta(remainderY);
            remainderX -= mx;
            remainderY -= my;
            output.move(mx, my);
        }
    }

    public void up(long time) {
        if (!active) return;
        if (dragging) {
            endDrag();
        } else if (armed) {
            // Two quick taps: a double-click.
            armed = false;
            click(false);
            click(false);
        } else if (!moved && maxPointers <= 2 && time - started <= TAP_MS) {
            if (maxPointers == 2) {
                click(true);
            } else {
                pendingTap = true;
                lastTap = time;
                tapX = x;
                tapY = y;
            }
        }
        active = false;
    }

    /** True when a left tap waits for {@link #tapTimeout()}. */
    public boolean hasPendingTap() { return pendingTap; }

    /** Sends a held left tap once no second touch came. */
    public void tapTimeout() {
        if (!pendingTap) return;
        pendingTap = false;
        click(false);
    }

    /** True while a second touch waits for {@link #holdTimeout()} to become a drag. */
    public boolean isArmed() { return active && armed; }

    /** The second touch stayed down: the drag takes hold before the finger moves. */
    public void holdTimeout() {
        if (active && armed && !lifted) startDrag();
    }

    private void startDrag() {
        armed = false;
        dragging = true;
        output.button(false, true);
        learned(Gesture.DRAG_HOLD);
        if (dragWatcher != null) dragWatcher.dragging(true);
    }

    private void endDrag() {
        if (!dragging) return;
        dragging = false;
        output.button(false, false);
        if (dragWatcher != null) dragWatcher.dragging(false);
    }

    public void stripDown(float y, float height, long time) {
        stripActive = true;
        stripMoved = false;
        stripY = stripOrigin = y;
        stripHeight = height;
        stripStarted = time;
        stripRemainder = 0;
    }

    public void stripMove(float y) {
        if (!stripActive) return;
        float dy = y - stripY;
        stripY = y;
        stripMoved |= Math.abs(y - stripOrigin) > slop;
        if (!stripMoved) return;
        // Down the strip is down the page: a negative wheel delta.
        stripRemainder += -dy * 6;
        short v = delta(stripRemainder);
        stripRemainder -= v;
        if (v != 0) {
            output.scroll(v, (short) 0);
            learned(Gesture.SCROLL);
        }
    }

    public void stripUp(long time) {
        if (!stripActive) return;
        stripActive = false;
        if (!stripMoved && time - stripStarted <= 250) {
            output.scroll(stripOrigin < stripHeight / 2 ? NOTCH : (short) -NOTCH, (short) 0);
            learned(Gesture.SCROLL);
        }
    }

    public void stripCancel() { stripActive = false; }

    /**
     * Forgets everything, a tap still waiting to become a click included, without sending it: a new
     * stream starts clean. Unlike {@link #cancel()}, which a new touch calls and which keeps that tap.
     */
    public void reset() {
        cancel();
        pendingTap = false;
        lastTap = -1000;
    }

    public void cancel() {
        endDrag();
        active = moved = lifted = armed = false;
        travel = remainderX = remainderY = scrollX = scrollY = 0;
    }

    private void click(boolean right) {
        output.button(right, true);
        output.button(right, false);
        learned(right ? Gesture.RIGHT_CLICK : Gesture.CLICK);
    }

    public static float acceleration(float dx, float dy, long elapsedMs) {
        float speed = (float)Math.hypot(dx, dy) / Math.max(1, elapsedMs);
        return 1.2f + Math.min(2.8f, speed * 0.65f);
    }

    private static short delta(float value) { return (short)Math.max(Short.MIN_VALUE, Math.min(Short.MAX_VALUE, value)); }
}
