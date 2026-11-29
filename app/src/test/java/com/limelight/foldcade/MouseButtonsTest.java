package com.limelight.foldcade;

import org.junit.Test;
import java.util.ArrayList;
import java.util.List;
import static org.junit.Assert.*;

public class MouseButtonsTest {
    private final List<String> sent = new ArrayList<>();
    private final MouseButtons buttons = new MouseButtons((right, down) -> sent.add((right ? "right:" : "left:") + down));

    @Test public void aPadTapWhileClickIsHeldKeepsTheButtonDown() {
        buttons.button(MouseButtons.BAR, false, true);
        buttons.button(MouseButtons.PAD, false, true);
        buttons.button(MouseButtons.PAD, false, false);
        assertEquals(List.of("left:true"), sent);
        buttons.button(MouseButtons.BAR, false, false);
        assertEquals(List.of("left:true", "left:false"), sent);
    }

    @Test public void clickPressedDuringAPadDragDoesNotDropIt() {
        buttons.button(MouseButtons.PAD, false, true);
        buttons.button(MouseButtons.BAR, false, true);
        buttons.button(MouseButtons.BAR, false, false);
        assertEquals(List.of("left:true"), sent);
        buttons.button(MouseButtons.PAD, false, false);
        assertEquals(List.of("left:true", "left:false"), sent);
    }

    @Test public void buttonsAreSeparateAndAlonePassStraightThrough() {
        buttons.button(MouseButtons.PAD, false, true);
        buttons.button(MouseButtons.PAD, false, false);
        buttons.button(MouseButtons.BAR, true, true);
        buttons.button(MouseButtons.PAD, false, true);
        buttons.button(MouseButtons.BAR, true, false);
        assertEquals(List.of("left:true", "left:false", "right:true", "left:true", "right:false"), sent);
    }
}
