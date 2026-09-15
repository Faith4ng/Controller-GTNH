package com.controllergtnh.client;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

/**
 * The 265 Hz report stream against a 20 Hz client tick: what a tap must look like to the
 * game. These rules exist because mirroring a level straight onto a key binding loses every
 * tap that opens and closes inside one tick.
 */
public class ButtonGateTest {

    private static final class Recorder implements ButtonGate.Sink {

        final StringBuilder log = new StringBuilder();

        @Override
        public void setPressed(int slot, boolean pressed, boolean risingEdge) {
            log.append(slot)
                .append(pressed ? "+" : "-")
                .append(risingEdge ? "!" : "");
        }

        @Override
        public String toString() {
            return log.toString();
        }
    }

    @Test
    public void tapInsideOneTickIsStillSeen() {
        ButtonGate gate = new ButtonGate(4);
        Recorder r = new Recorder();
        gate.sample(1, true); // frame arrives
        gate.sample(1, false); // and leaves before the tick boundary
        gate.flush(r);
        assertEquals("press survives the tick it appeared in", "1+!", r.toString());
        gate.flush(r);
        assertEquals("held one extra tick so the game cannot miss it", "1+!", r.toString());
        gate.flush(r);
        assertEquals("then released", "1+!1-", r.toString());
    }

    @Test
    public void aHeldKeyOnlyEdgesOnceWhileFramesKeepArriving() {
        ButtonGate gate = new ButtonGate(4);
        Recorder r = new Recorder();
        for (int i = 0; i < 5; i++) {
            gate.sample(2, true); // a real hold re-samples every report
            gate.flush(r);
        }
        assertEquals("2+!", r.toString());
    }

    @Test
    public void simultaneouslyHeldSlotsAreDispatchedInSlotOrder() {
        ButtonGate gate = new ButtonGate(4);
        Recorder r = new Recorder();
        gate.sample(3, true);
        gate.sample(1, true);
        gate.sample(2, true);
        gate.flush(r);
        assertEquals("held actions are applied in stable slot order", "1+!2+!3+!", r.toString());
    }

    @Test
    public void inputGoingQuietReleasesTheKey() {
        // The safety property that comes with sticky sampling: if the link stalls or the
        // controller is dropped mid-run, the player cannot keep sprinting into a lava pool.
        ButtonGate gate = new ButtonGate(4);
        Recorder r = new Recorder();
        gate.sample(0, true);
        gate.flush(r);
        gate.flush(r);
        gate.flush(r);
        assertEquals("0+!0-", r.toString());
    }

    @Test
    public void releaseWaitsOneTickAfterThePressTick() {
        ButtonGate gate = new ButtonGate(4);
        Recorder r = new Recorder();
        gate.sample(0, true);
        gate.flush(r);
        gate.sample(0, false);
        gate.flush(r);
        assertEquals("still held: one tick of release delay, not a dropped press", "0+!", r.toString());
        gate.flush(r);
        assertEquals("0+!0-", r.toString());
    }

    @Test
    public void clearAllStopsEverythingWithoutPhantomEdges() {
        ButtonGate gate = new ButtonGate(4);
        Recorder r = new Recorder();
        gate.sample(3, true);
        gate.flush(r);
        gate.clearAll();
        gate.flush(r);
        gate.flush(r);
        assertEquals("3+!3-", r.toString());
    }

    /**
     * The pause menu case: A confirms Back to Game, which closes the screen inside the click, and
     * the next tick is the world with A still down. One press must not also jump.
     */
    @Test
    public void aPressSuppressedInAScreenDoesNotActInTheWorld() {
        ButtonGate gate = new ButtonGate(4);
        Recorder r = new Recorder();

        gate.sample(0, true); // A goes down while the screen is open
        gate.suppressUntilReleased(0);
        gate.flush(r);
        assertEquals("the screen already had its press, and the world gets nothing", "", r.toString());

        gate.sample(0, true); // the world is back, and A is still held
        gate.flush(r);
        gate.flush(r);
        assertEquals("still held, still nothing", "", r.toString());

        gate.sample(0, false); // let go
        gate.flush(r);
        gate.sample(0, true); // and press again
        gate.flush(r);
        assertEquals("the next press is a jump like any other", "0+!", r.toString());
    }

    @Test
    public void suppressionIsSpentByTheReleaseAndNotByTheTick() {
        ButtonGate gate = new ButtonGate(4);
        Recorder r = new Recorder();
        gate.sample(0, true);
        gate.suppressUntilReleased(0);
        gate.flush(r);
        // The button is still down, so more ticks must not quietly let it through.
        for (int i = 0; i < 10; i++) {
            gate.sample(0, true);
            gate.flush(r);
        }
        assertEquals("ten ticks of holding is still one press", "", r.toString());
    }
}
