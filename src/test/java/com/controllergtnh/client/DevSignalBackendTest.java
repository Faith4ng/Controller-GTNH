package com.controllergtnh.client;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import com.controllergtnh.api.ControllerState;
import com.controllergtnh.triton.TritonProtocol;

/**
 * The scripted backend stands in for hardware, so the two properties that keep it from taking over
 * are worth pinning down: it runs once, and it goes completely quiet when told to. A run that
 * looped would keep pressing keys, and a run that ended without releasing would leave a key held
 * down or a stick off centre for as long as the game stays open.
 */
public class DevSignalBackendTest {

    private static DevSignalBackend opened() {
        DevSignalBackend b = new DevSignalBackend();
        b.open();
        return b;
    }

    /** Everything released and centred: what "not doing anything" has to look like. */
    private static boolean quiet(ControllerState s) {
        return s.buttons == 0 && s.stickLeftX == 0f && s.stickLeftY == 0f && s.stickRightX == 0f && s.stickRightY == 0f;
    }

    @Test
    public void staysStillUntilAskedToRun() {
        DevSignalBackend b = opened();
        for (int i = 0; i < 600; i++) {
            b.poll();
            assertTrue("nothing moves before a run starts", quiet(b.state()));
        }
        assertFalse(b.isRunning());
    }

    @Test
    public void oneRunDoesSomethingAndThenStopsForGood() {
        DevSignalBackend b = opened();
        b.restart();
        assertTrue(b.isRunning());

        boolean sawInput = false;
        for (int i = 0; i < 240; i++) {
            b.poll();
            sawInput |= !quiet(b.state());
        }
        assertTrue("the run has to actually do something to be worth running", sawInput);

        b.poll(); // the tick that ends it
        assertFalse(b.isRunning());
        assertTrue("a finished run releases everything", quiet(b.state()));

        for (int i = 0; i < 600; i++) {
            b.poll();
            assertTrue("a finished run must not start again by itself", quiet(b.state()));
        }
    }

    @Test
    public void everyRunReleasesWhatItWasHoldingOnTheLastFrame() {
        DevSignalBackend b = opened();
        // Ending on a held input is the interesting case: the run stops mid action.
        for (int start = 0; start < 240; start += 7) {
            b.restart();
            for (int i = 0; i < start; i++) {
                b.poll();
            }
            for (int i = 0; i < 300; i++) {
                b.poll();
            }
            assertFalse("stopped after " + start + " ticks", b.isRunning());
            assertTrue("stopped after " + start + " ticks", quiet(b.state()));
        }
    }

    @Test
    public void stopIsImmediateAndAnotherRunCanFollow() {
        DevSignalBackend b = opened();
        b.restart();
        for (int i = 0; i < 30; i++) {
            b.poll();
        }
        assertFalse("30 ticks in, the script is moving", quiet(b.state()));

        b.stop();
        assertFalse(b.isRunning());
        assertTrue(quiet(b.state()));
        for (int i = 0; i < 300; i++) {
            b.poll();
            assertTrue("a stopped run stays stopped", quiet(b.state()));
        }

        b.restart();
        assertTrue(b.isRunning());
        b.poll();
        assertFalse("a restarted run moves again", quiet(b.state()));
    }

    @Test
    public void tapsTheJumpButtonSixTimesPerRun() {
        DevSignalBackend b = opened();
        b.restart();
        int taps = 0;
        for (int i = 0; i < 240; i++) {
            b.poll();
            if ((b.state().buttons & TritonProtocol.BTN_A) != 0) {
                taps++;
            }
        }
        assertEquals("one tap every two seconds over twelve seconds", 6, taps);
    }

    @Test
    public void closingStopsEverything() {
        DevSignalBackend b = opened();
        b.restart();
        for (int i = 0; i < 10; i++) {
            b.poll();
        }
        b.close();
        assertTrue(quiet(b.state()));
        b.poll();
        assertTrue(quiet(b.state()));
    }
}
