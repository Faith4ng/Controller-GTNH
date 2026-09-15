package com.controllergtnh.client;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import java.util.List;

import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiSlot;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.InventoryBasic;
import net.minecraft.inventory.Slot;

import org.junit.Test;

import com.controllergtnh.client.focus.UiNode;

import cpw.mods.fml.client.GuiScrollingList;
import cpw.mods.fml.client.config.GuiConfigEntries;

/** The kinds of GUI target form one ordered stream; navigation tie-breaking depends on that order. */
public class GuiTargetCollectorTest {

    private static final class OneSlotContainer extends Container {

        final Slot slot;

        OneSlotContainer() {
            slot = addSlotToContainer(new Slot(new InventoryBasic("test", false, 1), 0, 7, 9));
        }

        @Override
        public boolean canInteractWith(EntityPlayer player) {
            return true;
        }
    }

    private static final class TwoRowSlot extends GuiSlot {

        TwoRowSlot() {
            super(null, 200, 100, 0, 100, 20);
        }

        @Override
        protected int getSize() {
            return 2;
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

    private static final class TwoRowForgeList extends GuiScrollingList {

        TwoRowForgeList() {
            super(null, 80, 100, 0, 100, 300, 20);
        }

        @Override
        protected int getSize() {
            return 2;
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

    private static final class MixedScreen extends GuiContainer {

        final TwoRowSlot vanilla = new TwoRowSlot();
        final TwoRowForgeList forge = new TwoRowForgeList();
        final OneSlotContainer contents;

        MixedScreen() {
            this(new OneSlotContainer());
        }

        private MixedScreen(OneSlotContainer contents) {
            super(contents);
            this.contents = contents;
            width = 500;
            height = 300;
            guiLeft = 20;
            guiTop = 30;
        }

        void addButton(GuiButton button) {
            buttonList.add(button);
        }

        @Override
        protected void drawGuiContainerBackgroundLayer(float partialTicks, int mouseX, int mouseY) {}
    }

    @Test
    public void targetsKeepButtonsThenSlotsThenVanillaRowsThenForgeRows() {
        MixedScreen screen = new MixedScreen();
        GuiButton enabled = new GuiButton(1, 11, 12, 40, 13, "enabled");
        GuiButton disabled = new GuiButton(2, 60, 12, 40, 13, "disabled");
        disabled.enabled = false;
        GuiButton invisible = new GuiButton(3, 110, 12, 40, 13, "hidden");
        invisible.visible = false;
        screen.addButton(enabled);
        screen.addButton(disabled);
        screen.addButton(invisible);

        GuiTargetCollector collector = new GuiTargetCollector();
        collector.rebuild(screen);
        List<UiNode> targets = collector.targets();

        assertEquals("only the enabled visible screen button plus five non-button targets", 6, targets.size());
        assertTarget(targets.get(0), enabled, 11f, 12f, 40f, 13f);
        assertTarget(targets.get(1), screen.contents.slot, 27f, 39f, 16f, 16f);
        assertTarget(targets.get(2), screen.vanilla, 50f, 4f, 100f, 20f);
        assertTarget(targets.get(3), screen.vanilla, 50f, 24f, 100f, 20f);
        assertTarget(targets.get(4), screen.forge, 300f, 4f, 73f, 20f);
        assertTarget(targets.get(5), screen.forge, 300f, 24f, 73f, 20f);

        assertNull(
            "screen buttons use the null-keyed default controls region",
            targets.get(0)
                .region());
        assertSame(
            "all slots group by the stable inventory container",
            screen.contents,
            targets.get(1)
                .region());
        assertSame(
            "vanilla rows group by their exact list",
            screen.vanilla,
            targets.get(2)
                .region());
        assertSame(
            "a second vanilla row must return the same region object",
            screen.vanilla,
            targets.get(3)
                .region());
        assertSame(
            "Forge rows group by their exact list",
            screen.forge,
            targets.get(4)
                .region());
        assertSame(
            "a second Forge row must return the same region object",
            screen.forge,
            targets.get(5)
                .region());
    }

    /**
     * Canary for the Forge version assumption behind collector phase ordering. If a Forge upgrade
     * changes this inheritance, config rows move to the wrong phase or disappear until the collector
     * gains an explicit adapter for the new type.
     */
    @Test
    public void guiConfigEntriesBelongToTheVanillaListKindNotTheForgeListKind() {
        assertTrue(
            "GuiConfigEntries must be discovered during the vanilla GuiSlot phase",
            GuiSlot.class.isAssignableFrom(GuiConfigEntries.class));
        assertFalse(
            "it must not be deferred to the later Forge GuiScrollingList phase",
            GuiScrollingList.class.isAssignableFrom(GuiConfigEntries.class));
    }

    private static void assertTarget(UiNode target, Object owner, float left, float top, float width, float height) {
        assertSame("target dispatch must retain the exact owner", owner, target.identity());
        assertEquals(left, target.x(), 0f);
        assertEquals(top, target.y(), 0f);
        assertEquals(width, target.width(), 0f);
        assertEquals(height, target.height(), 0f);
    }
}
