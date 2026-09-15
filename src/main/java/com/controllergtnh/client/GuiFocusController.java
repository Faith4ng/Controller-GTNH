package com.controllergtnh.client;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.inventory.GuiContainer;

import com.controllergtnh.api.ControllerState;
import com.controllergtnh.client.focus.UiAdjust;
import com.controllergtnh.client.focus.UiNode;
import com.controllergtnh.client.focus.UiReveal;
import com.controllergtnh.client.focus.UiRole;
import com.controllergtnh.triton.TritonProtocol;

final class GuiFocusController {

    /** Ticks a direction must be held before it starts repeating, and then between repeats. */
    private static final int FOCUS_REPEAT_DELAY = 9;
    private static final int FOCUS_REPEAT_RATE = 4;

    /** How quickly a held direction ramps through a slider's own units, and its maximum stride. */
    private static final int SLIDER_RAMP_PRESSES = 2;
    private static final int SLIDER_RAMP_MAX_UNITS = 8;

    /** Package-visible seam for verifying the exact no-target creative reveal call site. */
    interface CreativeScroller {

        boolean scroll(Object screen, int step);
    }

    private final GuiTargetCollector collector;
    private final CreativeScroller creativeScroller;

    private boolean focusPlaced;
    private float focusX;
    private float focusY;
    private float focusWidth;
    private float focusHeight;
    private UiNode focusedNode;
    private Object focusIdentity;
    private UiRole focusRole = UiRole.CONTROL;

    private int focusRepeatCountdown;
    private int lastFocusDirection = -1;
    private int sliderAdjustDirection = -1;
    private Object sliderAdjustOwner;
    private int sliderAdjustPresses;

    /** L1 is an edge-triggered region jump, never a tick-rate repeat. */
    private boolean regionJumpWasDown;

    /** Region objects outlive rebuilt nodes; only their last focused rectangle centre is retained. */
    private final Map<Object, FocusPosition> regionPositions = new IdentityHashMap<Object, FocusPosition>();

    GuiFocusController(final GuiTargetCollector collector) {
        this(collector, new CreativeScroller() {

            @Override
            public boolean scroll(Object screen, int step) {
                // The registry's production CreativeScreenAdapter delegates to
                // ControllerGtnhCreativeScroll; keeping this seam here makes the trigger point testable.
                return collector.revealScreen(screen, step);
            }
        });
    }

    GuiFocusController(GuiTargetCollector collector, CreativeScroller creativeScroller) {
        this.collector = collector;
        this.creativeScroller = creativeScroller;
    }

    void update(GuiScreen gui, ControllerState state) {
        boolean navigationOnly = (state.buttons & TritonProtocol.BTN_R1) != 0;
        boolean regionJumpDown = (state.buttons & TritonProtocol.BTN_L1) != 0;
        boolean regionJumpPressed = regionJumpDown && !regionJumpWasDown;
        regionJumpWasDown = regionJumpDown;
        if (collector.targets()
            .isEmpty()) {
            focusPlaced = false;
            return;
        }
        if (!focusPlaced) {
            // First tick on this screen, and the focus does not move on this tick: a screen that has
            // just opened should not also take a step.
            //
            // A menu opens on its topmost control, which is where the eye already is -- Back to Game
            // on the pause menu, Singleplayer on the title screen. "Nearest the middle" was the rule
            // before, and it put the pause menu's focus on Open to LAN, because the exact centre of
            // that screen is empty space and Open to LAN is the closest row to it.
            //
            // Containers have no top to read from -- a chest's slots are a grid, not a list -- so they
            // keep the old rule and start in the middle.
            UiNode start = GuiContainer.class.isInstance(gui)
                ? GuiFocus.nearest(collector.targets(), gui.width / 2f, gui.height / 2f)
                : GuiFocus.topmost(collector.targets());
            if (start != null) {
                adopt(start);
            }
            return;
        }
        // Nodes are rebuilt every tick. Re-anchor by rectangle rather than retaining a stale node;
        // after a scroll this naturally lands on what moved into the focused position.
        UiNode at = GuiFocus.nearest(collector.targets(), focusX, focusY);
        if (at == null) {
            focusPlaced = false;
            return;
        }
        adopt(at);
        if (regionJumpPressed && jumpRegion()) {
            resetRepeat();
            forgetSliderHold();
            return;
        }
        if ((state.buttons & TritonProtocol.BTN_DPAD_LEFT) != 0) {
            repeat(gui, GuiFocus.LEFT, true, navigationOnly);
        } else if ((state.buttons & TritonProtocol.BTN_DPAD_RIGHT) != 0) {
            repeat(gui, GuiFocus.RIGHT, true, navigationOnly);
        } else {
            repeat(gui, GuiStickDirection.of(state), false, navigationOnly);
        }
    }

    private void repeat(GuiScreen gui, int direction, boolean wrap, boolean navigationOnly) {
        if (direction < 0) {
            lastFocusDirection = -1;
            focusRepeatCountdown = 0;
            forgetSliderHold();
            return;
        }
        if (direction != lastFocusDirection) {
            lastFocusDirection = direction;
            focusRepeatCountdown = FOCUS_REPEAT_DELAY;
            moveFocus(gui, direction, wrap, navigationOnly);
            return;
        }
        if (--focusRepeatCountdown <= 0) {
            focusRepeatCountdown = FOCUS_REPEAT_RATE;
            moveFocus(gui, direction, wrap, navigationOnly);
        }
    }

    /**
     * How many of the slider's own units one press moves.
     *
     * <p>
     * A single press must move the smallest step the slider has, or a long range takes a hundred
     * presses to cross. A held direction has to leave that step behind, so the stride grows with the
     * number of presses already spent on the same node identity and direction.
     */
    private static int sliderUnits(int presses) {
        return Math.min(1 + presses / SLIDER_RAMP_PRESSES, SLIDER_RAMP_MAX_UNITS);
    }

    /** Letting go, changing direction, or moving off the node restarts the minimum slider step. */
    private void forgetSliderHold() {
        sliderAdjustDirection = -1;
        sliderAdjustOwner = null;
        sliderAdjustPresses = 0;
    }

    private void moveFocus(GuiScreen gui, int direction, boolean wrap, boolean navigationOnly) {
        // Slider adjustment precedes wrapping, so d-pad left/right adjusts exactly like either stick.
        // R1 deliberately skips this whole branch, including its held-slider bookkeeping.
        if (!navigationOnly && (direction == GuiFocus.LEFT || direction == GuiFocus.RIGHT)) {
            int units = sliderUnits(
                sliderAdjustDirection == direction && sliderAdjustOwner == focusIdentity ? sliderAdjustPresses : 0);
            UiAdjust adjusted = focusedNode.adjust(direction == GuiFocus.RIGHT ? units : -units);
            if (adjusted == UiAdjust.MOVED) {
                sliderAdjustDirection = direction;
                sliderAdjustOwner = focusIdentity;
                sliderAdjustPresses++;
                return;
            }
            forgetSliderHold();
        }

        // A list gets first refusal only when it confirms an adjacent logical row is outside its
        // viewport. MOVED alone consumes the direction; an end limit must fall through.
        if (!wrap && gui != null && (direction == GuiFocus.UP || direction == GuiFocus.DOWN)) {
            int rows = navigationOnly ? Math.max(1, focusedNode.pageSize()) : 1;
            int step = direction == GuiFocus.DOWN ? rows : -rows;
            UiReveal revealed = focusedNode.reveal(step);
            if (revealed == UiReveal.MOVED) {
                // Rebuild immediately: nodes carry screen geometry. Use the old node's now-updated
                // current-row position so ordinary focus rules select the newly revealed adjacent row.
                float currentY = focusedNode.centreY();
                collector.rebuild(gui);
                UiNode next = GuiFocus.next(collector.targets(), focusX, currentY, focusWidth, direction);
                if (next != null) {
                    adopt(next);
                }
                return;
            }
        }

        UiNode next;
        if (wrap) {
            next = GuiFocus.alongRow(collector.targets(), focusX, focusY, direction);
            if (next == null && (direction == GuiFocus.LEFT || direction == GuiFocus.RIGHT)) {
                next = GuiFocus.nextHorizontal(collector.targets(), focusX, focusY, direction);
            }
        } else if (direction == GuiFocus.LEFT || direction == GuiFocus.RIGHT) {
            next = GuiFocus.nextHorizontal(collector.targets(), focusX, focusY, direction);
        } else {
            next = GuiFocus.next(collector.targets(), focusX, focusY, focusWidth, direction);
        }
        if (next != null) {
            adopt(next);
            return;
        }
        if (wrap || gui == null) {
            return;
        }
        // Screen-level reveal is intentionally last: adjust not consumed, focused list not moved,
        // and no on-screen node in that direction. Creative scrolling is not a slot capability.
        if (direction == GuiFocus.UP) {
            creativeScroller.scroll(gui, -1);
        } else if (direction == GuiFocus.DOWN) {
            creativeScroller.scroll(gui, 1);
        }
    }

    /**
     * Cycles through focus regions in visual reading order, wrapping after the last region.
     *
     * <p>
     * A non-null {@link UiNode#region()} groups rebuilt rows or slots by object identity. Independent
     * controls share the null-keyed default controls region. Regions absent from this tick's
     * focusable target set (for example a disabled sole button) are naturally skipped.
     *
     * @return true only when focus moved to another non-empty region
     */
    boolean jumpRegion() {
        List<RegionGroup> regions = regions(collector.targets());
        if (regions.size() <= 1) {
            return false;
        }

        int current = -1;
        for (int i = 0; i < regions.size(); i++) {
            if (regions.get(i)
                .contains(focusedNode)) {
                current = i;
                break;
            }
        }
        if (current < 0) {
            return false;
        }

        for (int offset = 1; offset < regions.size(); offset++) {
            RegionGroup target = regions.get((current + offset) % regions.size());
            FocusPosition remembered = regionPositions.get(target.key);
            float toX = remembered == null ? focusX : remembered.x;
            float toY = remembered == null ? focusY : remembered.y;
            UiNode landing = GuiFocus.nearest(target.nodes, toX, toY);
            if (landing != null) {
                adopt(landing);
                return true;
            }
        }
        return false;
    }

    private static List<RegionGroup> regions(List<? extends UiNode> nodes) {
        List<RegionGroup> groups = new ArrayList<RegionGroup>();
        for (int i = 0; i < nodes.size(); i++) {
            UiNode node = nodes.get(i);
            Object key = node.region();
            RegionGroup group = null;
            for (int g = 0; g < groups.size(); g++) {
                if (groups.get(g).key == key) {
                    group = groups.get(g);
                    break;
                }
            }
            if (group == null) {
                group = new RegionGroup(key);
                groups.add(group);
            }
            group.add(node);
        }
        Collections.sort(groups, new Comparator<RegionGroup>() {

            @Override
            public int compare(RegionGroup left, RegionGroup right) {
                int byY = Float.compare(left.minY, right.minY);
                return byY != 0 ? byY : Float.compare(left.minX, right.minX);
            }
        });
        return groups;
    }

    private static final class RegionGroup {

        final Object key;
        final List<UiNode> nodes = new ArrayList<UiNode>();
        float minX = Float.MAX_VALUE;
        float minY = Float.MAX_VALUE;

        RegionGroup(Object key) {
            this.key = key;
        }

        void add(UiNode node) {
            nodes.add(node);
            minX = Math.min(minX, node.x());
            minY = Math.min(minY, node.y());
        }

        boolean contains(UiNode wanted) {
            for (int i = 0; i < nodes.size(); i++) {
                if (nodes.get(i) == wanted) {
                    return true;
                }
            }
            return false;
        }
    }

    private static final class FocusPosition {

        final float x;
        final float y;

        FocusPosition(float x, float y) {
            this.x = x;
            this.y = y;
        }
    }

    private void adopt(UiNode node) {
        focusedNode = node;
        focusIdentity = node.identity();
        focusRole = node.role();
        focusX = node.centreX();
        focusY = node.centreY();
        focusWidth = node.width();
        focusHeight = node.height();
        regionPositions.put(node.region(), new FocusPosition(focusX, focusY));
        focusPlaced = true;
    }

    void clear() {
        focusPlaced = false;
        focusedNode = null;
        focusIdentity = null;
        focusRole = UiRole.CONTROL;
        focusX = 0f;
        focusY = 0f;
        focusWidth = 0f;
        focusHeight = 0f;
        regionJumpWasDown = false;
        regionPositions.clear();
    }

    void resetRepeat() {
        lastFocusDirection = -1;
        focusRepeatCountdown = 0;
    }

    boolean placed() {
        return focusPlaced;
    }

    float x() {
        return focusX;
    }

    float y() {
        return focusY;
    }

    float width() {
        return focusWidth;
    }

    float height() {
        return focusHeight;
    }

    UiNode node() {
        return focusedNode;
    }

    UiRole role() {
        return focusRole;
    }
}
