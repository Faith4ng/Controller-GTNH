import java.util.List;

import com.controllergtnh.api.ControllerState;
import com.controllergtnh.api.HidLink;
import com.controllergtnh.api.HidLinkFactory;
import com.controllergtnh.transport.TransportClassLoader;
import com.controllergtnh.triton.TritonBackend;

/**
 * Reads a live controller through the *packaged* transport, exactly the way the mod does, but
 * without Minecraft. Proves the last untested link on Linux: that a real report stream decodes
 * into a ControllerState.
 *
 * Run:  java -cp "out:<mod jar>" LiveReadTest [seconds]
 */
public final class LiveReadTest {

    public static void main(String[] args) throws Exception {
        int seconds = args.length > 0 ? Integer.parseInt(args[0]) : 5;

        TransportClassLoader loader = TransportClassLoader.openHid4Java(LiveReadTest.class.getClassLoader());
        HidLinkFactory factory = loader.factory();
        System.out.println("transport   = " + factory.transportName());
        HidLink link = factory.create();
        try {
            List<HidLink.Target> targets = link.enumerate(0x28de);
            System.out.println("targets     = " + targets.size());
            for (HidLink.Target t : targets) {
                System.out.println("   " + t);
            }
            if (targets.isEmpty()) {
                System.out.println("FAIL: no controller");
                return;
            }

            TritonBackend backend = new TritonBackend(link, targets.get(0), TritonBackend.SYSTEM_CLOCK);
            if (!backend.open()) {
                System.out.println("FAIL: open() refused");
                return;
            }
            System.out.println("backend     = " + backend.name());

            long end = System.currentTimeMillis() + seconds * 1000L;
            int polls = 0;
            int maxButtons = 0;
            float maxStick = 0f;
            while (System.currentTimeMillis() < end) {
                backend.poll();
                polls++;
                ControllerState s = backend.state();
                maxButtons |= s.buttons;
                maxStick = Math.max(maxStick, Math.max(Math.abs(s.stickLeftX), Math.abs(s.stickLeftY)));
            }

            ControllerState s = backend.state();
            System.out.println("polls       = " + polls + " in " + seconds + "s");
            System.out.println("seq         = " + s.seq);
            System.out.println("buttons OR  = 0x" + Integer.toHexString(maxButtons));
            System.out.println("max stick   = " + maxStick);
            System.out.println("trigger R   = " + s.triggerRight);
            System.out.println("gyro        = " + s.gyroX + ", " + s.gyroY + ", " + s.gyroZ);
            System.out.println("accel       = " + s.accelX + ", " + s.accelY + ", " + s.accelZ);
            System.out.println("present     = " + backend.isPresent());
            System.out.println(polls > 0 ? "LIVE READ PASS" : "LIVE READ FAIL: no polls");
            backend.close();
        } finally {
            link.close();
            loader.close();
        }
    }
}
