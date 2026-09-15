package com.controllergtnh.client;

import static org.junit.Assert.assertEquals;

import java.util.ArrayList;
import java.util.List;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.appender.AbstractAppender;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import com.controllergtnh.api.ControllerState;
import com.controllergtnh.api.DeviceBackend;
import com.controllergtnh.triton.TritonProtocol;

/** Locks the diagnostic interval's press counts, held bitmap and exact log text. */
public class InputDiagnosticsTest {

    private static final String EMPTY_INPUT = "input: presses=[ ] held=0x0 stickL=(0.000,0.000) stickR=(0.000,0.000)"
        + " trg=(0.000,0.000) padR=(0.500,0.500,0.000)";

    private final NamedBackend backend = new NamedBackend();
    private final ListAppender appender = new ListAppender();
    private org.apache.logging.log4j.core.Logger logger;
    private org.apache.logging.log4j.Level previousLevel;

    @Before
    public void captureDiagnosticLog() {
        logger = (org.apache.logging.log4j.core.Logger) LogManager.getLogger("ControllerGTNH");
        previousLevel = logger.getLevel();
        logger.setLevel(org.apache.logging.log4j.Level.INFO);
        appender.start();
        logger.addAppender(appender);
    }

    @After
    public void stopCapturingDiagnosticLog() {
        logger.removeAppender(appender);
        appender.stop();
        logger.setLevel(previousLevel);
    }

    @Test
    public void noInputProducesTheExistingEmptyDiagnosticText() {
        InputDiagnostics diagnostics = new InputDiagnostics();
        ControllerState state = ControllerState.EMPTY;

        diagnostics.record(state);
        diagnostics.maybeLogDiagnostics(state, backend, true);

        assertEquals(EMPTY_INPUT + "\nbackend: test", appender.joined());
    }

    @Test
    public void onePressedButtonUsesItsExistingNameAndFormatsEveryAxis() {
        InputDiagnostics diagnostics = new InputDiagnostics();
        ControllerState state = new ControllerState.Builder().buttons(TritonProtocol.BTN_A)
            .sticks(0.125f, -0.5f, 1f, -1f)
            .triggers(0.25f, 0.75f)
            .padRight(0.375f, 0.625f, 0.5f)
            .build();

        diagnostics.record(state);
        diagnostics.maybeLogDiagnostics(state, backend, true);

        assertEquals(
            "input: presses=[ A=1 ] held=0x1 stickL=(0.125,-0.500) stickR=(1.000,-1.000)"
                + " trg=(0.250,0.750) padR=(0.375,0.625,0.500)\nbackend: test",
            appender.joined());
    }

    @Test
    public void repeatedPressesOfOneButtonAreCountedByRisingEdge() {
        InputDiagnostics diagnostics = new InputDiagnostics();
        ControllerState pressed = new ControllerState.Builder().buttons(TritonProtocol.BTN_A)
            .build();

        diagnostics.record(pressed);
        diagnostics.record(ControllerState.EMPTY);
        diagnostics.record(pressed);
        diagnostics.record(ControllerState.EMPTY);
        diagnostics.record(pressed);
        diagnostics.maybeLogDiagnostics(pressed, backend, true);

        assertEquals(
            "input: presses=[ A=3 ] held=0x1 stickL=(0.000,0.000) stickR=(0.000,0.000)"
                + " trg=(0.000,0.000) padR=(0.500,0.500,0.000)\nbackend: test",
            appender.joined());
    }

    @Test
    public void simultaneousHeldButtonsAreNamedInBitOrder() {
        InputDiagnostics diagnostics = new InputDiagnostics();
        int buttons = TritonProtocol.BTN_B | TritonProtocol.BTN_DPAD_UP | TritonProtocol.BTN_GRIP_LEFT_TOUCH;
        ControllerState state = new ControllerState.Builder().buttons(buttons)
            .build();

        diagnostics.record(state);
        diagnostics.maybeLogDiagnostics(state, backend, true);

        assertEquals(
            "input: presses=[ B=1 DpadUp=1 GripL=1 ] held=0x20002002"
                + " stickL=(0.000,0.000) stickR=(0.000,0.000) trg=(0.000,0.000)"
                + " padR=(0.500,0.500,0.000)\nbackend: test",
            appender.joined());
    }

    @Test
    public void intervalEndResetsPressCountsAndHeldBitmap() {
        InputDiagnostics diagnostics = new InputDiagnostics();
        ControllerState pressed = new ControllerState.Builder().buttons(TritonProtocol.BTN_A)
            .build();

        diagnostics.record(pressed);
        diagnostics.maybeLogDiagnostics(pressed, backend, true);
        appender.clear();
        diagnostics.record(ControllerState.EMPTY);
        for (int tick = 1; tick < 100; tick++) {
            diagnostics.maybeLogDiagnostics(ControllerState.EMPTY, backend, true);
        }
        assertEquals("", appender.joined());
        diagnostics.maybeLogDiagnostics(ControllerState.EMPTY, backend, true);

        assertEquals(EMPTY_INPUT + "\nbackend: test", appender.joined());
    }

    private static final class ListAppender extends AbstractAppender {

        private final List<String> messages = new ArrayList<String>();

        private ListAppender() {
            super("InputDiagnosticsTest", null, null, false);
        }

        @Override
        public void append(LogEvent event) {
            messages.add(
                event.getMessage()
                    .getFormattedMessage());
        }

        private String joined() {
            StringBuilder text = new StringBuilder();
            for (String message : messages) {
                if (text.length() > 0) {
                    text.append('\n');
                }
                text.append(message);
            }
            return text.toString();
        }

        private void clear() {
            messages.clear();
        }
    }

    private static final class NamedBackend implements DeviceBackend {

        @Override
        public String name() {
            return "test";
        }

        @Override
        public boolean open() {
            return true;
        }

        @Override
        public void close() {}

        @Override
        public void poll() {}

        @Override
        public boolean isPresent() {
            return true;
        }

        @Override
        public ControllerState state() {
            return ControllerState.EMPTY;
        }

        @Override
        public void setHaptics(float lowFrequency, float highFrequency) {}

        @Override
        public boolean refreshGuard() {
            return true;
        }
    }
}
