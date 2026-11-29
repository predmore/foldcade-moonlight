package com.limelight.foldcade;

import org.junit.Test;
import java.util.ArrayList;
import java.util.List;
import static org.junit.Assert.*;

public class TouchpadGestureTest {
    private final List<String> events = new ArrayList<>();
    private final TouchpadGesture pad = new TouchpadGesture(new TouchpadGesture.Output() {
        public void move(short x, short y) { events.add("move:" + x + ":" + y); }
        public void button(boolean right, boolean down) { events.add((right ? "right:" : "left:") + down); }
        public void scroll(short vertical, short horizontal) { events.add("scroll:" + vertical + ":" + horizontal); }
    }, 8);

    @Test public void tapAndTwoFingerTapClickCorrectButtons() {
        pad.down(10, 10, 0);
        pad.up(80);
        assertTrue(events.isEmpty());
        assertTrue(pad.hasPendingTap());
        pad.tapTimeout();
        assertEquals(List.of("left:true", "left:false"), events);
        events.clear();
        pad.down(10, 10, 1000);
        pad.pointers(2, 30, 30, false);
        pad.pointers(2, 30, 30, true);
        pad.up(1100);
        assertEquals(List.of("right:true", "right:false"), events);
    }

    @Test public void cursorAcceleratesAndMovementDoesNotClick() {
        assertTrue(TouchpadGesture.acceleration(100, 0, 10) > TouchpadGesture.acceleration(1, 0, 10));
        assertEquals(4f, TouchpadGesture.acceleration(1000, 0, 0), 0.01f);
        pad.down(0, 0, 0);
        pad.move(20, 0, 1, 20);
        pad.up(80);
        assertEquals(1, events.size());
        assertTrue(events.get(0).startsWith("move:"));
    }

    @Test public void twoFingerDragScrollsWithoutClickOrReleaseJump() {
        pad.down(0, 0, 0);
        pad.pointers(2, 10, 0, false);
        pad.move(10, 20, 2, 30);
        pad.pointers(2, 10, 20, true);
        pad.move(100, 100, 1, 60);
        pad.up(80);
        assertEquals(List.of("scroll:80:0"), events);
    }

    @Test public void doubleTapHoldDragsAndCancelReleases() {
        pad.down(0, 0, 0);
        pad.up(50);
        pad.down(0, 0, 150);
        pad.move(20, 0, 1, 180);
        pad.cancel();
        pad.up(300);
        assertEquals("left:true", events.get(0));
        assertTrue(events.get(1).startsWith("move:"));
        assertEquals("left:false", events.get(2));
        assertEquals(3, events.size());
    }

    @Test public void thirdFingerAndLongPressDoNotClick() {
        pad.down(0, 0, 0);
        pad.pointers(3, 10, 10, false);
        pad.up(50);
        pad.down(0, 0, 1000);
        pad.up(1500);
        assertTrue(events.isEmpty());
    }

    @Test public void quickDoubleTapDoubleClicks() {
        pad.down(0, 0, 0);
        pad.up(50);
        pad.down(0, 0, 150);
        pad.up(200);
        pad.tapTimeout();
        assertEquals(List.of("left:true", "left:false", "left:true", "left:false"), events);
    }

    @Test public void lateSecondTapSendsFirstClickFirst() {
        pad.down(0, 0, 0);
        pad.up(50);
        pad.down(0, 0, 1000);
        assertEquals(List.of("left:true", "left:false"), events);
    }

    @Test public void secondTouchAFingerOrTwoAwayHoldsIntoADrag() {
        pad.down(0, 0, 0);
        pad.up(80);
        // Past the old fingertip radius but within the retouch radius: holding takes hold.
        pad.down(60, 30, 400);
        assertTrue(pad.isArmed());
        pad.holdTimeout();
        pad.move(80, 30, 1, 800);
        pad.up(900);
        assertEquals("left:true", events.get(0));
        assertTrue(events.get(1).startsWith("move:"));
        assertEquals("left:false", events.get(events.size() - 1));
    }

    @Test public void slidingSecondTouchAwayFromTheTapIsAClickThenAMove() {
        pad.down(0, 0, 0);
        pad.up(80);
        // A quick click, then the cursor moves on: no drag that could carry a window.
        pad.down(55, 0, 260);
        pad.move(85, 0, 1, 280);
        pad.up(330);
        assertEquals(List.of("left:true", "left:false"), events.subList(0, 2));
        assertTrue(events.subList(2, events.size()).stream().allMatch(e -> e.startsWith("move:")));
        assertFalse(pad.isDragging());
    }

    @Test public void holdIsNoShorterThanATapSoSlowDoubleTapsStayDoubleClicks() {
        assertTrue(TouchpadGesture.HOLD_MS >= TouchpadGesture.TAP_MS);
    }

    @Test public void secondTouchFarAwayIsAClickThenAMove() {
        pad.down(0, 0, 0);
        pad.up(80);
        pad.down(TouchpadGesture.RETOUCH_DP + 10, 0, 200);
        pad.move(TouchpadGesture.RETOUCH_DP + 40, 0, 1, 230);
        pad.up(300);
        assertEquals(List.of("left:true", "left:false"), events.subList(0, 2));
        assertTrue(events.subList(2, events.size()).stream().allMatch(e -> e.startsWith("move:")));
    }

    @Test public void slowishTapStillClicks() {
        pad.down(0, 0, 0);
        pad.up(TouchpadGesture.TAP_MS - 20);
        pad.tapTimeout();
        assertEquals(List.of("left:true", "left:false"), events);
    }

    @Test public void holdingTheSecondTouchTakesHoldBeforeMoving() {
        List<Boolean> watched = new ArrayList<>();
        pad.setDragWatcher(watched::add);
        pad.down(0, 0, 0);
        pad.up(80);
        pad.down(0, 0, 200);
        assertTrue(pad.isArmed());
        pad.holdTimeout();
        assertFalse(pad.isArmed());
        assertTrue(pad.isDragging());
        assertEquals(List.of("left:true"), events);
        assertEquals(List.of(true), watched);
        // Once held, even a small move goes to the cursor.
        pad.move(3, 0, 1, 500);
        assertTrue(events.get(1).startsWith("move:"));
        pad.up(700);
        assertEquals("left:false", events.get(events.size() - 1));
        assertEquals(List.of(true, false), watched);
        assertFalse(pad.isDragging());
    }

    @Test public void holdTimeoutAfterAQuickSecondTapDoesNothing() {
        pad.down(0, 0, 0);
        pad.up(50);
        pad.down(0, 0, 150);
        pad.up(220);
        pad.holdTimeout();
        assertEquals(List.of("left:true", "left:false", "left:true", "left:false"), events);
    }

    @Test public void holdTimeoutOnAPlainTouchDoesNothing() {
        pad.down(0, 0, 0);
        assertFalse(pad.isArmed());
        pad.holdTimeout();
        pad.up(1000);
        assertTrue(events.isEmpty());
    }

    @Test public void watcherHearsEveryWayADragEnds() {
        List<Boolean> watched = new ArrayList<>();
        pad.setDragWatcher(watched::add);
        // Cancelled.
        pad.down(0, 0, 0); pad.up(50); pad.down(0, 0, 150); pad.move(20, 0, 1, 180); pad.cancel();
        // A second finger lands.
        pad.down(0, 0, 1000); pad.up(1050); pad.down(0, 0, 1150); pad.holdTimeout(); pad.pointers(2, 10, 0, false); pad.up(1400);
        assertEquals(List.of(true, false, true, false), watched);
        assertEquals(events.stream().filter("left:true"::equals).count(), events.stream().filter("left:false"::equals).count());
    }

    @Test public void resetDropsAWaitingTapWithoutClicking() {
        pad.down(0, 0, 0);
        pad.up(80);
        pad.reset();
        assertFalse(pad.hasPendingTap());
        pad.tapTimeout();
        // The next touch near it is a fresh touch, not the second half of a drag.
        pad.down(0, 0, 200);
        assertFalse(pad.isArmed());
        pad.move(20, 0, 1, 230);
        pad.up(300);
        assertTrue(events.stream().allMatch(e -> e.startsWith("move:")));
    }

    @Test public void horizontalScrollFollowsFingers() {
        pad.down(0, 0, 0);
        pad.pointers(2, 0, 0, false);
        pad.move(20, 0, 2, 30);
        assertEquals(List.of("scroll:0:-80"), events);
    }

    @Test public void naturalScrollOffTurnsTwoFingerScrollAround() {
        pad.setNaturalScroll(false);
        pad.down(0, 0, 0);
        pad.pointers(2, 0, 0, false);
        pad.move(0, 20, 2, 30);
        assertEquals(List.of("scroll:-80:0"), events);
    }

    @Test public void pointerSpeedScalesMovement() {
        pad.down(0, 0, 0);
        pad.move(20, 0, 1, 100);
        int normal = Integer.parseInt(events.get(0).split(":")[1]);
        events.clear();
        pad.setSpeed(2f);
        pad.down(0, 0, 1000);
        pad.move(20, 0, 1, 1100);
        int fast = Integer.parseInt(events.get(0).split(":")[1]);
        assertTrue(fast >= normal * 2 - 1);
    }

    @Test public void stripSlidesLikeAWheelAndIgnoresNaturalScroll() {
        pad.setNaturalScroll(true);
        pad.stripDown(50, 200, 0);
        pad.stripMove(60);
        pad.stripMove(70);
        pad.stripUp(400);
        // Down the strip is down the page; the slop's 10 dp are not lost once it moves.
        assertEquals(List.of("scroll:-60:0", "scroll:-60:0"), events);
    }

    @Test public void stripTapScrollsOneNotchByHalf() {
        pad.stripDown(20, 200, 0);
        pad.stripUp(100);
        pad.stripDown(180, 200, 1000);
        pad.stripUp(1100);
        assertEquals(List.of("scroll:120:0", "scroll:-120:0"), events);
    }

    @Test public void slowStripPressIsNotATap() {
        pad.stripDown(20, 200, 0);
        pad.stripUp(600);
        pad.stripDown(20, 200, 1000);
        pad.stripCancel();
        pad.stripUp(1050);
        assertTrue(events.isEmpty());
    }

    @Test public void eachGestureIsReportedSoItsHintCanRetire() {
        List<TouchpadGesture.Gesture> learned = new ArrayList<>();
        pad.setLearner(learned::add);
        // A tap is a click once its double-tap window passes.
        pad.down(0, 0, 0); pad.up(50); pad.tapTimeout();
        assertEquals(List.of(TouchpadGesture.Gesture.CLICK), learned);
        // A plain move teaches nothing.
        pad.down(0, 0, 1000); pad.move(30, 0, 1, 1030); pad.up(1060);
        assertEquals(1, learned.size());
        // Two-finger tap, two-finger drag, and double-tap-and-slide.
        pad.down(0, 0, 2000); pad.pointers(2, 0, 0, false); pad.up(2100);
        pad.down(0, 0, 3000); pad.pointers(2, 0, 0, false); pad.move(0, 20, 2, 3030); pad.up(3060);
        pad.down(0, 0, 4000); pad.up(4050); pad.down(0, 0, 4150); pad.move(20, 0, 1, 4180); pad.up(4300);
        assertEquals(List.of(TouchpadGesture.Gesture.CLICK, TouchpadGesture.Gesture.RIGHT_CLICK,
                TouchpadGesture.Gesture.SCROLL, TouchpadGesture.Gesture.DRAG_HOLD), learned);
        // The scroll strip counts as scrolling too.
        learned.clear();
        pad.stripDown(20, 200, 5000); pad.stripUp(5100);
        assertEquals(List.of(TouchpadGesture.Gesture.SCROLL), learned);
    }
}
