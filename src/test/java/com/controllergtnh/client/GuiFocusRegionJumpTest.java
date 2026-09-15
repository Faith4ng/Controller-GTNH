package com.controllergtnh.client;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotSame;

import java.util.Arrays;
import java.util.List;

import net.minecraft.client.gui.GuiScreen;

import org.junit.Test;

import com.controllergtnh.api.ControllerState;
import com.controllergtnh.client.focus.RectSink;
import com.controllergtnh.client.focus.ScreenAdapter;
import com.controllergtnh.client.focus.UiAction;
import com.controllergtnh.client.focus.UiAdjust;
import com.controllergtnh.client.focus.UiNode;
import com.controllergtnh.client.focus.UiNodeRegistry;
import com.controllergtnh.client.focus.UiNodeSink;
import com.controllergtnh.client.focus.UiReveal;
import com.controllergtnh.client.focus.UiRole;
import com.controllergtnh.triton.TritonProtocol;

/** Region-jump behaviour exercised through the same rebuilt-node controller path used in game. */
public class GuiFocusRegionJumpTest {

    private static final ControllerState IDLE = ControllerState.EMPTY;
    private static final ControllerState DOWN = new ControllerState.Builder().sticks(0f, 1f, 0f, 0f)
        .build();
    private static final ControllerState UP = new ControllerState.Builder().sticks(0f, -1f, 0f, 0f)
        .build();
    private static final ControllerState RIGHT = new ControllerState.Builder().sticks(1f, 0f, 0f, 0f)
        .build();
    private static final ControllerState R1_DOWN = new ControllerState.Builder().buttons(TritonProtocol.BTN_R1)
        .sticks(0f, 1f, 0f, 0f)
        .build();
    private static final ControllerState R1_UP = new ControllerState.Builder().buttons(TritonProtocol.BTN_R1)
        .sticks(0f, -1f, 0f, 0f)
        .build();
    private static final ControllerState R1_RIGHT = new ControllerState.Builder().buttons(TritonProtocol.BTN_R1)
        .sticks(1f, 0f, 0f, 0f)
        .build();
    private static final ControllerState L1 = new ControllerState.Builder().buttons(TritonProtocol.BTN_L1)
        .build();

    private static final class FakeScreen extends GuiScreen {

        FakeScreen() {
            width = 240;
            height = 180;
        }
    }

    private static final class FakeAdapter implements ScreenAdapter {

        private final List<FakeNode> nodes;

        FakeAdapter(FakeNode... nodes) {
            this.nodes = Arrays.asList(nodes);
        }

        @Override
        public boolean supports(Object screen) {
            return FakeScreen.class.isInstance(screen);
        }

        @Override
        public void collect(Object screen, UiNodeSink out) {
            for (int i = 0; i < nodes.size(); i++) {
                // Production adapters rebuild every node each tick. Returning a fresh object here
                // prevents the test from accidentally blessing remembered UiNode references.
                out.accept(
                    nodes.get(i)
                        .rebuilt());
            }
        }

        @Override
        public void visitSnapCandidates(Object screen, RectSink out) {}
    }

    private static final class FakeBehavior {

        UiAdjust adjustment = UiAdjust.UNSUPPORTED;
        UiReveal revelation = UiReveal.UNSUPPORTED;
        int pageSize;
        int adjustCalls;
        int revealedStep;
    }

    private static final class FakeNode implements UiNode {

        private final float x;
        private final float y;
        private final Object identity;
        private final Object region;
        private final boolean enabled;
        private final FakeBehavior behavior;

        FakeNode(float x, float y, Object identity, Object region) {
            this(x, y, identity, region, true, new FakeBehavior());
        }

        FakeNode(float x, float y, Object identity, Object region, boolean enabled) {
            this(x, y, identity, region, enabled, new FakeBehavior());
        }

        FakeNode(float x, float y, Object identity, Object region, FakeBehavior behavior) {
            this(x, y, identity, region, true, behavior);
        }

        FakeNode(float x, float y, Object identity, Object region, boolean enabled, FakeBehavior behavior) {
            this.x = x;
            this.y = y;
            this.identity = identity;
            this.region = region;
            this.enabled = enabled;
            this.behavior = behavior;
        }

        @Override
        public float x() {
            return x;
        }

        @Override
        public float y() {
            return y;
        }

        @Override
        public float width() {
            return 20f;
        }

        @Override
        public float height() {
            return 20f;
        }

        @Override
        public UiRole role() {
            return UiRole.CONTROL;
        }

        @Override
        public boolean focusable() {
            return enabled;
        }

        @Override
        public boolean snappable() {
            return false;
        }

        @Override
        public boolean activate(UiAction action) {
            return false;
        }

        @Override
        public UiAdjust adjust(int units) {
            behavior.adjustCalls++;
            return behavior.adjustment;
        }

        @Override
        public UiReveal reveal(int step) {
            behavior.revealedStep = step;
            return behavior.revelation;
        }

        @Override
        public int pageSize() {
            return behavior.pageSize;
        }

        @Override
        public Object region() {
            return region;
        }

        @Override
        public Object identity() {
            return identity;
        }

        FakeNode rebuilt() {
            return new FakeNode(x, y, identity, region, enabled, behavior);
        }
    }

    @Test
    public void r1RightNavigatesPastAnAdjustableNodeWhilePlainRightStillAdjusts() {
        FakeBehavior slider = new FakeBehavior();
        slider.adjustment = UiAdjust.MOVED;
        FakeNode left = new FakeNode(10f, 10f, "left slider", null, slider);
        FakeNode right = new FakeNode(80f, 10f, "right slider", null);
        Harness harness = new Harness(left, right);

        harness.tick(IDLE);
        harness.tick(RIGHT);
        assertEquals("plain right must still be consumed by slider adjustment", "left slider", harness.identity());
        assertEquals("plain right must still call the slider adapter", 1, slider.adjustCalls);

        harness.tick(IDLE);
        harness.tick(R1_RIGHT);
        assertEquals("R1 must make the same right press navigate only", "right slider", harness.identity());
        assertEquals("navigation-only right must not adjust the slider", 1, slider.adjustCalls);
    }

    @Test
    public void heldR1RepeatKeepsNavigatingWithoutEverAdjusting() {
        FakeBehavior leftSlider = new FakeBehavior();
        leftSlider.adjustment = UiAdjust.MOVED;
        FakeBehavior middleSlider = new FakeBehavior();
        middleSlider.adjustment = UiAdjust.MOVED;
        Harness harness = new Harness(
            new FakeNode(10f, 10f, "left slider", null, leftSlider),
            new FakeNode(80f, 10f, "middle slider", null, middleSlider),
            new FakeNode(150f, 10f, "right control", null));

        harness.tick(IDLE);
        harness.tick(R1_RIGHT);
        assertEquals("the initial R1 press must navigate", "middle slider", harness.identity());
        assertEquals("R1's initial move must not adjust", 0, leftSlider.adjustCalls);

        for (int tick = 0; tick < 9; tick++) {
            harness.tick(R1_RIGHT);
        }
        assertEquals("the held repeat must keep navigating", "right control", harness.identity());
        assertEquals("R1's repeat move must not adjust", 0, middleSlider.adjustCalls);
    }

    @Test
    public void r1VerticalRevealsAFullPageWhilePlainVerticalStillRevealsOneRow() {
        FakeBehavior list = new FakeBehavior();
        list.revelation = UiReveal.MOVED;
        list.pageSize = 3;
        Harness harness = new Harness(new FakeNode(10f, 10f, "list row", new Object(), list));

        harness.tick(IDLE);
        harness.tick(DOWN);
        assertEquals("plain down must preserve one-row reveal", 1, list.revealedStep);
        harness.tick(IDLE);
        harness.tick(UP);
        assertEquals("plain up must preserve one-row reveal", -1, list.revealedStep);

        harness.tick(IDLE);
        harness.tick(R1_DOWN);
        assertEquals("R1+down must reveal the adapter's whole page", 3, list.revealedStep);
        harness.tick(IDLE);
        harness.tick(R1_UP);
        assertEquals("R1+up must reveal the adapter's whole page", -3, list.revealedStep);
    }

    @Test
    public void r1VerticalFallsBackToOneRowWhenPageSizeIsZero() {
        FakeBehavior nonList = new FakeBehavior();
        nonList.revelation = UiReveal.MOVED;
        Harness harness = new Harness(new FakeNode(10f, 10f, "non-list", null, nonList));

        harness.tick(IDLE);
        harness.tick(UP);
        assertEquals("plain navigation must ignore a zero page size and reveal one row", -1, nonList.revealedStep);

        harness.tick(IDLE);
        nonList.revealedStep = 0;
        harness.tick(R1_DOWN);
        assertEquals("a default page size must never turn reveal into a zero-step no-op", 1, nonList.revealedStep);
    }

    @Test
    public void l1CyclesToAButtonAndBackToTheRememberedListPositionOncePerPress() {
        Object list = new Object();
        FakeNode firstRow = new FakeNode(10f, 10f, "first row", list);
        FakeNode rememberedRow = new FakeNode(10f, 40f, "remembered row", list);
        FakeNode button = new FakeNode(120f, 100f, "button", null);
        FakeNode otherButton = new FakeNode(120f, 130f, "other button", null);
        Harness harness = new Harness(firstRow, rememberedRow, button, otherButton);

        harness.tick(IDLE); // initial placement
        harness.tick(DOWN);
        harness.tick(IDLE);
        assertEquals("the test must leave the list from its second row", "remembered row", harness.identity());
        UiNode nodeBeforeLeaving = harness.controller.node();

        harness.tick(L1);
        assertEquals(
            "if region jumping breaks, focus remains trapped in the scrolling list",
            "button",
            harness.identity());
        harness.tick(L1);
        assertEquals("a held L1 must not jump every tick", "button", harness.identity());

        harness.tick(IDLE);
        harness.tick(L1);
        assertEquals(
            "all null-region buttons are one controls region, so the next jump returns to the list",
            "remembered row",
            harness.identity());
        assertNotSame(
            "returning through a stale row reference would break when adapters rebuild their nodes",
            nodeBeforeLeaving,
            harness.controller.node());
    }

    @Test
    public void l1HasNoEffectWhenOnlyOneRegionExists() {
        Object list = new Object();
        FakeNode first = new FakeNode(10f, 10f, "first", list);
        FakeNode second = new FakeNode(10f, 40f, "second", list);
        Harness harness = new Harness(first, second);
        harness.tick(IDLE);
        float beforeX = harness.controller.x();
        float beforeY = harness.controller.y();

        harness.tick(L1);

        assertEquals("a lone region must retain its focused node", "first", harness.identity());
        assertEquals("a lone-region jump must not perturb x", beforeX, harness.controller.x(), 0f);
        assertEquals("a lone-region jump must not perturb y", beforeY, harness.controller.y(), 0f);
    }

    @Test
    public void whollyDisabledTargetRegionIsSkippedInsteadOfBlockingTheJump() {
        Object currentRegion = new Object();
        Object disabledRegion = new Object();
        Object nextRegion = new Object();
        FakeNode row = new FakeNode(10f, 10f, "row", currentRegion);
        FakeNode disabled = new FakeNode(80f, 70f, "disabled region's only node", disabledRegion, false);
        FakeNode enabled = new FakeNode(80f, 100f, "next enabled region", nextRegion);
        Harness harness = new Harness(row, disabled, enabled);
        harness.tick(IDLE);

        harness.tick(L1);

        assertEquals(
            "a wholly absent disabled region must be skipped or L1 appears stuck like list-down navigation",
            "next enabled region",
            harness.identity());
    }

    private static final class Harness {

        final FakeScreen screen = new FakeScreen();
        final GuiTargetCollector collector;
        final GuiFocusController controller;

        Harness(FakeNode... nodes) {
            UiNodeRegistry registry = new UiNodeRegistry(Arrays.<ScreenAdapter>asList(new FakeAdapter(nodes)));
            collector = new GuiTargetCollector(registry);
            controller = new GuiFocusController(collector);
        }

        void tick(ControllerState state) {
            collector.rebuild(screen);
            controller.update(screen, state);
        }

        Object identity() {
            return controller.node()
                .identity();
        }
    }
}
