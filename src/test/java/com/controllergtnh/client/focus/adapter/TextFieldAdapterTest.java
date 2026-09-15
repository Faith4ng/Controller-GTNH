package com.controllergtnh.client.focus.adapter;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiTextField;

import org.junit.Test;

import com.controllergtnh.client.focus.ScreenAdapter;
import com.controllergtnh.client.focus.UiAction;
import com.controllergtnh.client.focus.UiNode;
import com.controllergtnh.client.focus.UiNodeRegistry;
import com.controllergtnh.client.focus.UiNodeSink;
import com.controllergtnh.config.ControllerSettings;

/** Discovery, geometry, activation, and opt-in invariants for vanilla text fields. */
public class TextFieldAdapterTest {

    private static final int X = 11;
    private static final int Y = 22;
    private static final int WIDTH = 103;
    private static final int HEIGHT = 14;

    /** Deliberately declared as Object: discovery dispatches on the runtime value, not this type. */
    private static final class FieldScreen extends GuiScreen {

        @SuppressWarnings("unused")
        private final Object textField;

        private FieldScreen(Object textField) {
            this.textField = textField;
        }
    }

    private static final class RecordingTextField extends GuiTextField {

        int clickedX;
        int clickedY;

        private RecordingTextField() {
            super(null, X, Y, WIDTH, HEIGHT);
        }

        @Override
        public void mouseClicked(int mouseX, int mouseY, int mouseButton) {
            clickedX = mouseX;
            clickedY = mouseY;
            super.mouseClicked(mouseX, mouseY, mouseButton);
        }
    }

    @Test
    public void collectsRuntimeFieldValueWithItsExactRectangle() {
        GuiTextField textField = textField();
        List<UiNode> nodes = collect(new FieldScreen(textField), settings(true));

        assertEquals(1, nodes.size());
        UiNode node = nodes.get(0);
        assertEquals(X, node.x(), 0f);
        assertEquals(Y, node.y(), 0f);
        assertEquals(WIDTH, node.width(), 0f);
        assertEquals(HEIGHT, node.height(), 0f);
        assertSame(textField, node.identity());
    }

    @Test
    public void nullFieldProducesNoNode() {
        assertTrue(collect(new FieldScreen(null), settings(true)).isEmpty());
    }

    @Test
    public void invisibleFieldProducesNoNode() {
        GuiTextField textField = textField();
        textField.setVisible(false);

        assertTrue(collect(new FieldScreen(textField), settings(true)).isEmpty());
    }

    @Test
    public void activateClicksTheNodeCentreAndFocusesTheField() {
        RecordingTextField textField = new RecordingTextField();
        UiNode node = collect(new FieldScreen(textField), settings(true)).get(0);

        // A non-left click exercises GuiTextField's real hit/focus path without requiring a rendered
        // FontRenderer fixture; production activation receives the dispatcher's left-button value.
        assertTrue(node.activate(new UiAction(null, -100, -200, 1, 0L, false)));

        assertEquals(Math.round(node.centreX()), textField.clickedX);
        assertEquals(Math.round(node.centreY()), textField.clickedY);
        assertTrue(textField.isFocused());
    }

    @Test
    public void defaultOffCollectsNoNodes() {
        ControllerSettings settings = new ControllerSettings((File) null);
        assertFalse("the opt-in must remain disabled by default", settings.focusTextFields);

        assertTrue(collect(new FieldScreen(textField()), settings).isEmpty());
    }

    @Test
    public void enablingTheLiveSettingAddsTheNodeToTheFocusSetImmediately() {
        ControllerSettings settings = settings(false);
        TextFieldAdapter adapter = new TextFieldAdapter(settings);
        UiNodeRegistry registry = new UiNodeRegistry(Arrays.<ScreenAdapter>asList(adapter));
        FieldScreen screen = new FieldScreen(textField());
        final List<UiNode> nodes = new ArrayList<UiNode>();
        UiNodeSink sink = new UiNodeSink() {

            @Override
            public void accept(UiNode node) {
                nodes.add(node);
            }
        };

        registry.collectFocus(screen, sink);
        assertTrue(nodes.isEmpty());

        settings.focusTextFields = true;
        registry.collectFocus(screen, sink);
        assertEquals("the same registry must observe the changed field without reconstruction", 1, nodes.size());
    }

    private static GuiTextField textField() {
        return new GuiTextField(null, X, Y, WIDTH, HEIGHT);
    }

    private static ControllerSettings settings(boolean focusTextFields) {
        ControllerSettings settings = new ControllerSettings((File) null);
        settings.focusTextFields = focusTextFields;
        return settings;
    }

    private static List<UiNode> collect(GuiScreen screen, ControllerSettings settings) {
        final List<UiNode> nodes = new ArrayList<UiNode>();
        new TextFieldAdapter(settings).collect(screen, new UiNodeSink() {

            @Override
            public void accept(UiNode node) {
                nodes.add(node);
            }
        });
        return nodes;
    }
}
