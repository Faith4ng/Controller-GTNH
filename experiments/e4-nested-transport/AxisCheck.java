import java.util.List;

import com.controllergtnh.api.ControllerState;
import com.controllergtnh.api.HidLink;
import com.controllergtnh.api.HidLinkFactory;
import com.controllergtnh.transport.TransportClassLoader;
import com.controllergtnh.triton.TritonBackend;
import com.controllergtnh.triton.TritonProtocol;

/**
 * Prints which way every axis points.
 *
 * <p>
 * The sign conventions of the raw report are not documented anywhere that could be trusted, and
 * getting one backwards is invisible until someone holds the controller -- the mapped key is simply
 * the wrong one. So they are measured: this walks through each axis one at a time and prints the
 * range of values seen while it is held, which turns "forward feels backwards" into a number.
 *
 * Run:  java -cp "out:<mod jar>" AxisCheck [secondsPerAxis]
 */
public final class AxisCheck {

    private static final String[] STEPS = {
        "左摇杆推到底 —— 向前（远离自己）",
        "左摇杆推到底 —— 向后（朝向自己）",
        "左摇杆推到底 —— 向左",
        "左摇杆推到底 —— 向右",
        "右摇杆推到底 —— 向上（远离自己）",
        "右摇杆推到底 —— 向下",
        "右摇杆推到底 —— 向左",
        "右摇杆推到底 —— 向右",
        "右触控板 —— 手指按住，从下往上划",
        "右触控板 —— 手指按住，从上往下划",
        "右触控板 —— 手指按住，从左往右划",
        "右触控板 —— 手指按住，从右往左划",
        "左扳机 —— 按到底，然后松开",
        "右扳机 —— 按到底，然后松开",
    };

    public static void main(String[] args) throws Exception {
        int secondsPerAxis = args.length > 0 ? Integer.parseInt(args[0]) : 2;

        TransportClassLoader loader = TransportClassLoader.openHid4Java(AxisCheck.class.getClassLoader());
        HidLinkFactory factory = loader.factory();
        HidLink link = factory.create();
        try {
            List<HidLink.Target> targets = link.enumerate(0x28de);
            if (targets.isEmpty()) {
                System.out.println("没有找到手柄");
                return;
            }
            TritonBackend backend = new TritonBackend(link, targets.get(0), TritonBackend.SYSTEM_CLOCK);
            if (!backend.open()) {
                System.out.println("无法打开手柄");
                return;
            }
            System.out.println("手柄已就绪。下面每一步都会先提示动作，然后采样 " + secondsPerAxis + " 秒。");
            System.out.println("按要求把该轴推到底并保持住。");
            System.out.println();

            for (int i = 0; i < STEPS.length; i++) {
                System.out.println("[" + (i + 1) + "/" + STEPS.length + "] " + STEPS[i]);
                Sample sample = runWindow(backend, secondsPerAxis);
                System.out.println("        leftX=" + sample.leftX
                    + "  leftY=" + sample.leftY
                    + "  rightX=" + sample.rightX
                    + "  rightY=" + sample.rightY);
                System.out.println("        padX=" + sample.padX
                    + "  padY=" + sample.padY
                    + "  touch=" + sample.touchedPad
                    + "  trgL=" + sample.triggerLeft
                    + "  trgR=" + sample.triggerRight);
                System.out.println();
            }
            System.out.println("DONE");
            backend.close();
        } finally {
            link.close();
            loader.close();
        }
    }

    private static final class Sample {
        String leftX, leftY, rightX, rightY, padX, padY;
        String triggerLeft, triggerRight;
        boolean touchedPad;
    }

    private static Sample runWindow(TritonBackend backend, int seconds) throws InterruptedException {
        Range lx = new Range(), ly = new Range(), rx = new Range(), ry = new Range();
        Range px = new Range(), py = new Range(), tl = new Range(), tr = new Range();
        boolean touched = false;
        long end = System.currentTimeMillis() + seconds * 1000L;
        while (System.currentTimeMillis() < end) {
            backend.poll();
            ControllerState s = backend.state();
            lx.add(s.stickLeftX);
            ly.add(s.stickLeftY);
            rx.add(s.stickRightX);
            ry.add(s.stickRightY);
            // Pad coordinates only mean anything while a finger is down; an untouched pad reports
            // its resting position, which would otherwise look like a sweep.
            if ((s.buttons & TritonProtocol.BTN_TOUCH_RIGHT_PAD) != 0) {
                touched = true;
                px.add(s.padRightX);
                py.add(s.padRightY);
            }
            tl.add(s.triggerLeft);
            tr.add(s.triggerRight);
            Thread.sleep(1);
        }
        Sample s = new Sample();
        s.leftX = lx.format();
        s.leftY = ly.format();
        s.rightX = rx.format();
        s.rightY = ry.format();
        s.padX = px.format();
        s.padY = py.format();
        s.triggerLeft = tl.format();
        s.triggerRight = tr.format();
        s.touchedPad = touched;
        return s;
    }

    /** Min and max over one window, e.g. {@code -0.99..+0.02}. */
    private static final class Range {
        private float min = Float.MAX_VALUE;
        private float max = -Float.MAX_VALUE;

        void add(float v) {
            min = Math.min(min, v);
            max = Math.max(max, v);
        }

        String format() {
            if (min == Float.MAX_VALUE) {
                return "n/a";
            }
            return String.format(java.util.Locale.ROOT, "%+.2f..%+.2f", min, max);
        }
    }
}
