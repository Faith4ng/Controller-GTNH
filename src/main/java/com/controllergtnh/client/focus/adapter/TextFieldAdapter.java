package com.controllergtnh.client.focus.adapter;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiTextField;

import com.controllergtnh.client.focus.RectSink;
import com.controllergtnh.client.focus.ScreenAdapter;
import com.controllergtnh.client.focus.UiAction;
import com.controllergtnh.client.focus.UiAdjust;
import com.controllergtnh.client.focus.UiNode;
import com.controllergtnh.client.focus.UiNodeSink;
import com.controllergtnh.client.focus.UiReveal;
import com.controllergtnh.client.focus.UiRole;
import com.controllergtnh.config.ControllerSettings;

/** Visible vanilla 1.7.10 text fields, when their opt-in focus setting is enabled. */
public final class TextFieldAdapter implements ScreenAdapter {

    private final List<GuiTextField> textFields = new ArrayList<GuiTextField>();
    private final ControllerSettings explicitSettings;

    /** Production path: resolve the live settings object again on every collection. */
    public TextFieldAdapter() {
        explicitSettings = null;
    }

    /** Package-visible seam whose field is still read on every collection, never cached as a boolean. */
    TextFieldAdapter(ControllerSettings settings) {
        explicitSettings = settings;
    }

    @Override
    public boolean supports(Object screen) {
        return GuiScreen.class.isInstance(screen);
    }

    @Override
    public void collect(Object screen, UiNodeSink out) {
        ControllerSettings settings = explicitSettings == null ? ControllerSettings.sharedSettings() : explicitSettings;
        if (settings == null || !settings.focusTextFields) {
            textFields.clear();
            return;
        }

        discoverTextFields(screen, textFields);
        for (int i = 0; i < textFields.size(); i++) {
            GuiTextField textField = textFields.get(i);
            if (textField.getVisible()) {
                out.accept(new TextFieldNode(textField));
            }
        }
        // GuiTextField has no public enabled getter in 1.7.10. A visible but disabled field is the
        // known limit of this adapter and remains offered rather than relying on an SRG-unsafe name.
        textFields.clear();
    }

    /** Text fields are focus-only: free-pointer snapping into an editor would get in the way. */
    @Override
    public void visitSnapCandidates(Object screen, RectSink out) {}

    /**
     * Reflectively discovers text fields from subclass to parent and in declaration order.
     *
     * <p>
     * There is no text-field registry in 1.7.10. Reading values rather than dispatching on declared
     * field types also handles fields declared as a private implementation type. Duplicate aliases
     * are suppressed without changing first-seen order.
     */
    static void discoverTextFields(Object screen, List<GuiTextField> found) {
        found.clear();
        for (Class<?> type = screen.getClass(); type != null && type != Object.class; type = type.getSuperclass()) {
            Field[] fields = type.getDeclaredFields();
            for (int i = 0; i < fields.length; i++) {
                try {
                    fields[i].setAccessible(true);
                    Object value = fields[i].get(screen);
                    if (GuiTextField.class.isInstance(value) && !found.contains(value)) {
                        found.add(GuiTextField.class.cast(value));
                    }
                } catch (Exception ignored) {
                    // A field we cannot read is a text field we do not offer; the pointer still works.
                }
            }
        }
    }

    private static final class TextFieldNode implements UiNode {

        private final GuiTextField textField;

        private TextFieldNode(GuiTextField textField) {
            this.textField = textField;
        }

        @Override
        public float x() {
            return textField.xPosition;
        }

        @Override
        public float y() {
            return textField.yPosition;
        }

        @Override
        public float width() {
            return textField.width;
        }

        @Override
        public float height() {
            return textField.height;
        }

        @Override
        public UiRole role() {
            return UiRole.CONTROL;
        }

        @Override
        public boolean focusable() {
            return textField.getVisible();
        }

        @Override
        public boolean snappable() {
            return false;
        }

        @Override
        public boolean activate(UiAction action) {
            textField.mouseClicked(Math.round(centreX()), Math.round(centreY()), action.button);
            return true;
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
        public Object identity() {
            return textField;
        }
    }
}
