package com.controllergtnh.client.focus.adapter;

import java.util.List;

import net.minecraft.client.gui.inventory.ControllerGtnhContainerBridge;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.inventory.Slot;

import com.controllergtnh.client.focus.RectSink;
import com.controllergtnh.client.focus.ScreenAdapter;
import com.controllergtnh.client.focus.UiAction;
import com.controllergtnh.client.focus.UiAdjust;
import com.controllergtnh.client.focus.UiNode;
import com.controllergtnh.client.focus.UiNodeSink;
import com.controllergtnh.client.focus.UiReveal;
import com.controllergtnh.client.focus.UiRole;

/** Every container slot, including empty slots and slots whose contents are currently hidden. */
public final class ContainerSlotAdapter implements ScreenAdapter {

    @Override
    public boolean supports(Object screen) {
        return GuiContainer.class.isInstance(screen);
    }

    @Override
    public void collect(Object screen, UiNodeSink out) {
        GuiContainer container = GuiContainer.class.cast(screen);
        int left = ControllerGtnhContainerBridge.left(container);
        int top = ControllerGtnhContainerBridge.top(container);
        List<?> slots = container.inventorySlots.inventorySlots;
        for (int i = 0; i < slots.size(); i++) {
            Object entry = slots.get(i);
            if (Slot.class.isInstance(entry)) {
                out.accept(new SlotNode(Slot.class.cast(entry), left, top, container.inventorySlots));
            }
        }
    }

    @Override
    public void visitSnapCandidates(Object screen, RectSink out) {
        GuiContainer container = GuiContainer.class.cast(screen);
        int left = ControllerGtnhContainerBridge.left(container);
        int top = ControllerGtnhContainerBridge.top(container);
        List<?> slots = container.inventorySlots.inventorySlots;
        for (int i = 0; i < slots.size(); i++) {
            Object entry = slots.get(i);
            if (Slot.class.isInstance(entry)) {
                Slot slot = Slot.class.cast(entry);
                out.accept(left + slot.xDisplayPosition, top + slot.yDisplayPosition, 16f, 16f);
            }
        }
    }

    private static final class SlotNode implements UiNode {

        private final Slot slot;
        private final int left;
        private final int top;
        private final Object region;

        private SlotNode(Slot slot, int left, int top, Object region) {
            this.slot = slot;
            this.left = left;
            this.top = top;
            this.region = region;
        }

        @Override
        public float x() {
            return left + slot.xDisplayPosition;
        }

        @Override
        public float y() {
            return top + slot.yDisplayPosition;
        }

        @Override
        public float width() {
            return 16f;
        }

        @Override
        public float height() {
            return 16f;
        }

        @Override
        public UiRole role() {
            return UiRole.SLOT;
        }

        @Override
        public boolean focusable() {
            return true;
        }

        @Override
        public boolean snappable() {
            return true;
        }

        @Override
        public boolean activate(UiAction action) {
            return false;
        }

        @Override
        public UiAdjust adjust(int units) {
            return UiAdjust.UNSUPPORTED;
        }

        @Override
        public UiReveal reveal(int step) {
            return UiReveal.UNSUPPORTED;
        }

        @Override
        public Object region() {
            return region;
        }

        @Override
        public Object identity() {
            return slot;
        }
    }
}
