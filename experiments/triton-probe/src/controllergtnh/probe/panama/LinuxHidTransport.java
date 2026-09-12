package controllergtnh.probe.panama;

import controllergtnh.probe.Transport;

import java.io.IOException;
import java.lang.foreign.Arena;
import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.Linker;
import java.lang.foreign.MemoryLayout;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.ValueLayout;
import java.lang.invoke.MethodHandle;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

/**
 * Baseline B transport (JDK 22+): /dev/hidraw* through libc via the FFM API.
 * No third-party library, no bundled native binary.
 *
 * <p>Enumeration reads /sys/class/hidraw/hidrawN/device/uevent (HID_ID / HID_NAME)
 * instead of issuing HIDIOCGRAWINFO, which keeps the ioctl surface to the two
 * feature-report calls that actually matter here.
 */
public final class LinuxHidTransport implements Transport {

    /** _IOC(_IOC_READ|_IOC_WRITE, 'H', nr, sizeof(int)==4) */
    private static final long HIDIOCSFEATURE64 = 0xC0044806L;  // nr = 0x06
    private static final long HIDIOCGFEATURE64 = 0xC0044807L;  // nr = 0x07

    private static final int O_RDWR = 2;

    private final Arena arena = Arena.ofShared();
    private final Linker linker = Linker.nativeLinker();
    private final MethodHandle open;
    private final MethodHandle close;
    private final MethodHandle read;
    private final MethodHandle write;
    private final MethodHandle ioctl;
    private final MethodHandle errno;

    private int fd = -1;

    public LinuxHidTransport() {
        java.lang.foreign.SymbolLookup libc = linker.defaultLookup();
        open = bind(libc, "open", FunctionDescriptor.of(ValueLayout.JAVA_INT,
                ADDRESS(), ValueLayout.JAVA_INT));
        close = bind(libc, "close", FunctionDescriptor.of(ValueLayout.JAVA_INT, ValueLayout.JAVA_INT));
        read = bind(libc, "read", FunctionDescriptor.of(ValueLayout.JAVA_LONG,
                ValueLayout.JAVA_INT, ADDRESS(), ValueLayout.JAVA_LONG));
        write = bind(libc, "write", FunctionDescriptor.of(ValueLayout.JAVA_LONG,
                ValueLayout.JAVA_INT, ADDRESS(), ValueLayout.JAVA_LONG));
        // int ioctl(int fd, unsigned long request, ...) -- declare the third arg as variadic
        MemorySegment ioctlAddr = libc.find("ioctl").orElseThrow(() ->
                new IllegalStateException("ioctl not found"));
        ioctl = linker.downcallHandle(ioctlAddr, FunctionDescriptor.of(ValueLayout.JAVA_INT,
                ValueLayout.JAVA_INT, ValueLayout.JAVA_LONG, ADDRESS()),
                Linker.Option.firstVariadicArg(2));
        // __errno_location gives us a reason when open()/ioctl() fails
        MemorySegment err = libc.find("__errno_location").orElse(null);
        errno = err == null ? null : linker.downcallHandle(err,
                FunctionDescriptor.of(ADDRESS()));
    }

    private static MemoryLayout ADDRESS() { return ValueLayout.ADDRESS; }

    private MethodHandle bind(java.lang.foreign.SymbolLookup lookup, String symbol, FunctionDescriptor fd) {
        MemorySegment addr = lookup.find(symbol).orElseThrow(() ->
                new IllegalStateException("symbol not found: " + symbol));
        return linker.downcallHandle(addr, fd);
    }

    private static Object call(MethodHandle h, Object... args) {
        try {
            return h.invokeWithArguments(args);
        } catch (Throwable t) {
            throw new RuntimeException(h + " failed", t);
        }
    }

    private int errno() {
        if (errno == null) return -1;
        try {
            return ((MemorySegment) errno.invokeExact()).get(ValueLayout.JAVA_INT, 0);
        } catch (Throwable t) {
            return -1;
        }
    }

    @Override public String name() { return "panama-ffm (libc + /dev/hidraw)"; }

    @Override public List<Device> enumerate(int vendorId) throws IOException {
        List<Device> out = new ArrayList<Device>();
        Path root = Paths.get("/sys/class/hidraw");
        if (!Files.isDirectory(root)) return out;
        try (Stream<Path> children = Files.list(root)) {
            for (Path hidraw : (Iterable<Path>) children.sorted()::iterator) {
                Path uevent = hidraw.resolve("device").resolve("uevent");
                if (!Files.isReadable(uevent)) continue;
                int vid = 0, pid = 0;
                String name = "";
                for (String line : Files.readAllLines(uevent, StandardCharsets.UTF_8)) {
                    int eq = line.indexOf('=');
                    if (eq < 0) continue;
                    String k = line.substring(0, eq), v = line.substring(eq + 1);
                    if ("HID_ID".equals(k)) {
                        // e.g. 0003:000028DE:00001302
                        String[] parts = v.split(":");
                        if (parts.length == 3) {
                            vid = (int) (Long.parseLong(parts[1], 16) & 0xFFFF);
                            pid = (int) (Long.parseLong(parts[2], 16) & 0xFFFF);
                        }
                    } else if ("HID_NAME".equals(k)) {
                        name = v;
                    }
                }
                if (vid == 0) continue;
                if (vendorId != 0 && vid != vendorId) continue;
                out.add(new Device(vid, pid, hidraw.getFileName().toString(), name));
            }
        }
        return out;
    }

    @Override public void open(Device device) throws Exception {
        String path = "/dev/" + device.path;
        // allocateFrom(String) yields NUL-terminated UTF-8, which is what open(2) wants.
        MemorySegment cstr = arena.allocateFrom(path);
        fd = (int) call(open, cstr, O_RDWR);
        if (fd < 0) {
            int e = errno();
            throw new Exception("open(" + path + ") failed, errno=" + e
                    + (e == 13 ? " (EACCES: you need input-group membership or a udev rule; SteamOS ships /dev/hidraw* as 0666)"
                               : e == 2 ? " (ENOENT: device node gone)" : ""));
        }
    }

    @Override public void close() {
        if (fd >= 0) {
            try { call(close, fd); } catch (Throwable ignored) {}
            fd = -1;
        }
        // The shared arena stays open: E2's picker re-opens the same transport, and the
        // downcall handles reference symbols resolved against it. It dies with the process.
    }

    @Override public int sendFeatureReport(byte[] buf) throws Exception {
        MemorySegment m = arena.allocate(buf.length);
        MemorySegment.copy(buf, 0, m, ValueLayout.JAVA_BYTE, 0, buf.length);
        int rc = (int) call(ioctl, fd, HIDIOCSFEATURE64, m);
        if (rc < 0) throw new Exception("HIDIOCSFEATURE failed, errno=" + errno()
                + " (ENODEV=6 means the collection is not the one carrying feature reports)");
        return rc;
    }

    @Override public int sendOutputReport(byte[] buf) throws Exception {
        MemorySegment m = arena.allocate(buf.length);
        MemorySegment.copy(buf, 0, m, ValueLayout.JAVA_BYTE, 0, buf.length);
        long rc = (long) call(write, fd, m, (long) buf.length);
        if (rc < 0) throw new Exception("write() failed, errno=" + errno());
        return (int) rc;
    }

    @Override public int readReport(byte[] buf, int timeoutMs) throws Exception {
        MemorySegment m = arena.allocate(buf.length);
        long rc = (long) call(read, fd, m, (long) buf.length);
        if (rc < 0) {
            int e = errno();
            if (e == 11) return 0;               // EAGAIN
            throw new Exception("read() failed, errno=" + e + " (ENODEV=6 means the device was unplugged)");
        }
        if (rc == 0) return 0;
        int n = (int) Math.min(rc, buf.length);
        MemorySegment.copy(m, ValueLayout.JAVA_BYTE, 0, buf, 0, n);
        return n;
    }
}
