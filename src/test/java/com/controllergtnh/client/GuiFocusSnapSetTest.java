package com.controllergtnh.client;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.lang.reflect.Method;
import java.util.List;

import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiSlot;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.InventoryBasic;
import net.minecraft.inventory.Slot;

import org.junit.Test;

import com.controllergtnh.client.focus.UiNode;
import com.controllergtnh.config.ControllerSettings;

import cpw.mods.fml.client.GuiScrollingList;

/** Focus and assisted-pointer snapping deliberately enumerate different sets of controls. */
public class GuiFocusSnapSetTest {

    private static final class OneRowSlot extends GuiSlot {

        OneRowSlot() {
            super(null, 200, 100, 0, 100, 20);
        }

        @Override
        protected int getSize() {
            return 1;
        }

        @Override
        public int getListWidth() {
            return 100;
        }

        @Override
        protected void elementClicked(int index, boolean doubleClick, int x, int y) {}

        @Override
        protected boolean isSelected(int index) {
            return false;
        }

        @Override
        protected void drawBackground() {}

        @Override
        protected void drawSlot(int index, int x, int y, int height, Tessellator tessellator, int mouseX, int mouseY) {}
    }

    private static final class OneRowForgeList extends GuiScrollingList {

        OneRowForgeList() {
            super(null, 80, 100, 0, 100, 250, 20);
        }

        @Override
        protected int getSize() {
            return 1;
        }

        @Override
        protected void elementClicked(int index, boolean doubleClick) {}

        @Override
        protected boolean isSelected(int index) {
            return false;
        }

        @Override
        protected void drawBackground() {}

        @Override
        protected void drawSlot(int index, int x, int y, int height, Tessellator tessellator) {}
    }

    private static final class ListScreen extends GuiScreen {

        final OneRowSlot list = new OneRowSlot();
        final OneRowForgeList forgeList = new OneRowForgeList();

        ListScreen() {
            width = 400;
            height = 200;
        }

        void addButton(GuiButton button) {
            buttonList.add(button);
        }
    }

    private static final class OneSlotContainer extends Container {

        final Slot slot;

        OneSlotContainer() {
            slot = addSlotToContainer(new Slot(new InventoryBasic("test", false, 1), 0, 12, 15));
        }

        @Override
        public boolean canInteractWith(EntityPlayer player) {
            return true;
        }
    }

    private static final class SlotScreen extends GuiContainer {

        final OneSlotContainer contents;

        SlotScreen() {
            this(new OneSlotContainer());
        }

        private SlotScreen(OneSlotContainer contents) {
            super(contents);
            this.contents = contents;
            width = 300;
            height = 200;
            guiLeft = 30;
            guiTop = 40;
        }

        @Override
        protected void drawGuiContainerBackgroundLayer(float partialTicks, int mouseX, int mouseY) {}
    }

    @Test
    public void visibleDisabledButtonIsASnapTargetButNotAFocusTarget() throws Exception {
        ListScreen screen = new ListScreen();
        GuiButton enabled = new GuiButton(1, 280, 50, 40, 20, "enabled");
        GuiButton disabled = new GuiButton(2, 80, 50, 40, 20, "disabled");
        disabled.enabled = false;
        screen.addButton(enabled);
        screen.addButton(disabled);

        GuiTargetCollector collector = new GuiTargetCollector();
        collector.rebuild(screen);
        assertTrue("the enabled button remains focusable", hasOwner(collector.targets(), enabled));
        assertFalse("a disabled button must not receive controller focus", hasOwner(collector.targets(), disabled));

        GuiPointerController pointer = new GuiPointerController();
        pointer.cursor()
            .set(90f, 60f, screen.width, screen.height);
        assertTrue("the visible disabled button still assists a free pointer", pull(pointer, screen, 30d));
        assertTrue(
            pointer.cursor()
                .x() > 90);
        assertSnapRectangle(pointer, 80f, 50f, 40f, 20f);
    }

    @Test
    public void vanillaAndForgeListRowsAreFocusTargetsButNeverSnapTargets() throws Exception {
        ListScreen screen = new ListScreen();
        GuiTargetCollector collector = new GuiTargetCollector();
        collector.rebuild(screen);

        assertTrue("the visible vanilla row must be reachable by focus", hasOwner(collector.targets(), screen.list));
        assertTrue("the visible Forge row must be reachable by focus", hasOwner(collector.targets(), screen.forgeList));

        GuiPointerController pointer = new GuiPointerController();
        pointer.cursor()
            .set(90f, 14f, screen.width, screen.height);
        assertFalse(
            "vanilla rows are intentionally absent from assisted-pointer candidates",
            pull(pointer, screen, 30d));
        pointer.cursor()
            .set(260f, 14f, screen.width, screen.height);
        assertFalse("Forge rows are intentionally absent from assisted-pointer candidates", pull(pointer, screen, 30d));
    }

    @Test
    public void everyContainerSlotBelongsToBothCandidateSets() throws Exception {
        SlotScreen screen = new SlotScreen();
        GuiTargetCollector collector = new GuiTargetCollector();
        collector.rebuild(screen);
        assertTrue(
            "the slot must be focusable even when it is empty",
            hasOwner(collector.targets(), screen.contents.slot));

        GuiPointerController pointer = new GuiPointerController();
        pointer.cursor()
            .set(45f, 63f, screen.width, screen.height);
        assertTrue("the same empty slot must assist the pointer", pull(pointer, screen, 30d));
        assertSnapRectangle(pointer, 42f, 55f, 16f, 16f);
    }

    private static boolean hasOwner(List<UiNode> targets, Object owner) {
        for (int i = 0; i < targets.size(); i++) {
            if (targets.get(i)
                .identity() == owner) {
                return true;
            }
        }
        return false;
    }

    private static boolean pull(GuiPointerController pointer, GuiScreen screen, double radius) throws Exception {
        ControllerSettings settings = new ControllerSettings((File) null);
        settings.assistedCursor = true;
        settings.snapRadius = radius;
        Method method = GuiPointerController.class
            .getDeclaredMethod("pullTowardsNearest", GuiScreen.class, ControllerSettings.class, Float.TYPE);
        method.setAccessible(true);
        return (Boolean) method.invoke(pointer, screen, settings, 0.1f);
    }

    private static void assertSnapRectangle(GuiPointerController pointer, float left, float top, float width,
        float height) {
        org.junit.Assert.assertEquals(left, pointer.snapLeft(), 0f);
        org.junit.Assert.assertEquals(top, pointer.snapTop(), 0f);
        org.junit.Assert.assertEquals(width, pointer.snapWidth(), 0f);
        org.junit.Assert.assertEquals(height, pointer.snapHeight(), 0f);
    }
}
