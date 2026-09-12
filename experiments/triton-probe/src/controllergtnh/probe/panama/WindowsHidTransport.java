package controllergtnh.probe.panama;

import controllergtnh.probe.Transport;

import java.lang.foreign.Arena;
import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.Linker;
import java.lang.foreign.MemoryLayout;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.SymbolLookup;
import java.lang.foreign.ValueLayout;
import java.lang.invoke.MethodHandle;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * Baseline B transport (JDK 22+): raw Windows HID through the FFM API --
 * setupapi.dll for enumeration, hid.dll for feature reports, kernel32 for the
 * data pipe. No third-party library and no bundled native binary.
 *
 * <p>Byte-level call sequence mirrors purejavahidapi's Windows backend (same
 * Win32 calls via JNA) and SDL3's {@code SDL_hid.c} Windows backend.
 *
 * <p>Struct sizes below are for x64. On 32-bit Windows SP_DEVICE_INTERFACE_DATA
 * and the detail-data cbSize differ; this probe is x64-only by design and says so.
 */
public final class WindowsHidTransport implements Transport {

    private static final boolean IS_X64 = System.getProperty("os.arch", "").contains("64");

    private static final MemoryLayout GUID = MemoryLayout.structLayout(
            ValueLayout.JAVA_INT.withName("Data1"),
            ValueLayout.JAVA_SHORT.withName("Data2"),
            ValueLayout.JAVA_SHORT.withName("Data3"),
            MemoryLayout.sequenceLayout(8, ValueLayout.JAVA_BYTE).withName("Data4"));

    private static final MemoryLayout SP_DEVICE_INTERFACE_DATA = MemoryLayout.structLayout(
            ValueLayout.JAVA_INT.withName("cbSize"),
            GUID.withName("InterfaceClassGuid"),
            ValueLayout.JAVA_INT.withName("Flags"),
            ValueLayout.ADDRESS.withName("Reserved"));

    /** SP_DEVICE_INTERFACE_DETAIL_DATA_W: cbSize (DWORD) + WCHAR DevicePath[]. */
    private static final int DETAIL_CB_SIZE = IS_X64 ? 8 : 6;
    private static final int DETAIL_PATH_OFFSET = 4;

    private static final int DIGCF_PRESENT = 0x02;
    private static final int DIGCF_DEVICEINTERFACE = 0x10;
    private static final int GENERIC_READ = 0x80000000;
    private static final int GENERIC_WRITE = 0x40000000;
    private static final int FILE_SHARE_READ_WRITE = 0x03;
    private static final int OPEN_EXISTING = 3;
    private static final int ERROR_SUCCESS = 0;

    /**
     * HIDP status codes are not Win32 error codes: hidpi.h defines HIDP_STATUS_SUCCESS as
     * 0x00110000 (facility 0x11), so comparing HidP_* against 0 reports a successful call as
     * a failure. hidapi vendors the same constant in hidapi_hidpi.h.
     */
    private static final int HIDP_STATUS_SUCCESS = 0x00110000;

    /** HIDD_ATTRIBUTES is pack(1): ULONG Size + USHORT VendorID + USHORT ProductID + USHORT Version. */
    private static final MemoryLayout HIDD_ATTRIBUTES = MemoryLayout.structLayout(
            ValueLayout.JAVA_INT.withName("Size"),
            ValueLayout.JAVA_SHORT.withName("VendorID"),
            ValueLayout.JAVA_SHORT.withName("ProductID"),
            ValueLayout.JAVA_SHORT.withName("VersionNumber"));

    private final Arena arena = Arena.ofShared();
    private final Linker linker = Linker.nativeLinker();

    private final MethodHandle HidD_GetHidGuid;
    private final MethodHandle HidD_GetAttributes;
    private final MethodHandle HidD_SetFeature;
    private final MethodHandle HidD_FlushQueue;
    private final MethodHandle HidD_GetPreparsedData;
    private final MethodHandle HidP_GetCaps;
    private final MethodHandle HidD_FreePreparsedData;
    private final MethodHandle SetupDiGetClassDevsW;
    private final MethodHandle SetupDiEnumDeviceInterfaces;
    private final MethodHandle SetupDiGetDeviceInterfaceDetailW;
    private final MethodHandle SetupDiDestroyDeviceInfoList;
    private final MethodHandle CreateFileW;
    private final MethodHandle ReadFile;
    private final MethodHandle WriteFile;
    private final MethodHandle CloseHandle;
    private final MethodHandle GetLastError;

    private MemorySegment handle = MemorySegment.NULL;

    public WindowsHidTransport() {
        if (!IS_X64) throw new UnsupportedOperationException("probe supports x64 Windows only");
        SymbolLookup hid = SymbolLookup.libraryLookup("hid.dll", arena);
        SymbolLookup setup = SymbolLookup.libraryLookup("setupapi.dll", arena);
        SymbolLookup k32 = SymbolLookup.libraryLookup("kernel32.dll", arena);

        HidD_GetHidGuid = dc(hid, "HidD_GetHidGuid", FunctionDescriptor.ofVoid(ADDRESS0()));
        HidD_GetAttributes = dc(hid, "HidD_GetAttributes",
                FunctionDescriptor.of(ValueLayout.JAVA_BOOLEAN, ADDRESS0(), ADDRESS0()));
        HidD_GetPreparsedData = dc(hid, "HidD_GetPreparsedData",
                FunctionDescriptor.of(ValueLayout.JAVA_INT, ValueLayout.ADDRESS, ValueLayout.ADDRESS));
        HidP_GetCaps = dc(hid, "HidP_GetCaps",
                FunctionDescriptor.of(ValueLayout.JAVA_INT, ValueLayout.ADDRESS, ValueLayout.ADDRESS));
        HidD_FreePreparsedData = dc(hid, "HidD_FreePreparsedData",
                FunctionDescriptor.of(ValueLayout.JAVA_INT, ValueLayout.ADDRESS));
        HidD_SetFeature = dc(hid, "HidD_SetFeature",
                FunctionDescriptor.of(ValueLayout.JAVA_BOOLEAN, ADDRESS0(), ADDRESS0(), ValueLayout.JAVA_INT));
        HidD_FlushQueue = dc(hid, "HidD_FlushQueue",
                FunctionDescriptor.of(ValueLayout.JAVA_BOOLEAN, ADDRESS0()));

        SetupDiGetClassDevsW = dc(setup, "SetupDiGetClassDevsW", FunctionDescriptor.of(
                ADDRESS0(), ADDRESS0(), ADDRESS0(), ADDRESS0(), ValueLayout.JAVA_INT));
        SetupDiEnumDeviceInterfaces = dc(setup, "SetupDiEnumDeviceInterfaces", FunctionDescriptor.of(
                ValueLayout.JAVA_BOOLEAN, ADDRESS0(), ADDRESS0(), ADDRESS0(), ValueLayout.JAVA_INT, ADDRESS0()));
        SetupDiGetDeviceInterfaceDetailW = dc(setup, "SetupDiGetDeviceInterfaceDetailW", FunctionDescriptor.of(
                ValueLayout.JAVA_BOOLEAN, ADDRESS0(), ADDRESS0(), ADDRESS0(), ValueLayout.JAVA_INT,
                ADDRESS0(), ADDRESS0()));
        SetupDiDestroyDeviceInfoList = dc(setup, "SetupDiDestroyDeviceInfoList",
                FunctionDescriptor.of(ValueLayout.JAVA_INT, ADDRESS0()));

        CreateFileW = dc(k32, "CreateFileW", FunctionDescriptor.of(
                ADDRESS0(), ADDRESS0(), ValueLayout.JAVA_INT, ValueLayout.JAVA_INT, ADDRESS0(),
                ValueLayout.JAVA_INT, ValueLayout.JAVA_INT, ADDRESS0()));
        ReadFile = dc(k32, "ReadFile", FunctionDescriptor.of(
                ValueLayout.JAVA_BOOLEAN, ADDRESS0(), ADDRESS0(), ValueLayout.JAVA_INT,
                ADDRESS0(), ADDRESS0()));
        WriteFile = dc(k32, "WriteFile", FunctionDescriptor.of(
                ValueLayout.JAVA_BOOLEAN, ADDRESS0(), ADDRESS0(), ValueLayout.JAVA_INT,
                ADDRESS0(), ADDRESS0()));
        CloseHandle = dc(k32, "CloseHandle", FunctionDescriptor.of(ValueLayout.JAVA_BOOLEAN, ADDRESS0()));
        GetLastError = dc(k32, "GetLastError", FunctionDescriptor.of(ValueLayout.JAVA_INT));
    }

    private static MemoryLayout ADDRESS0() { return ValueLayout.ADDRESS; }

    private MethodHandle dc(SymbolLookup lookup, String symbol, FunctionDescriptor fd) {
        MemorySegment addr = lookup.find(symbol).orElseThrow(() ->
                new IllegalStateException("symbol not found: " + symbol));
        return linker.downcallHandle(addr, fd);
    }

    /**
     * All FFM downcalls go through here on purpose. {@code invokeExact} requires the
     * call site descriptor to match the handle's type bit-for-bit, so a handle that
     * returns primitive {@code boolean} blows up with WrongMethodTypeException when
     * cast to {@code Boolean}, and a JAVA_INT handle used as a statement fails the
     * same way. invokeWithArguments boxes/unboxes and tolerates a discarded result.
     * This class of bug bit exactly once, at HidD_GetAttributes, on the first run.
     */
    private static Object call(MethodHandle h, Object... args) {
        try {
            return h.invokeWithArguments(args);
        } catch (Throwable t) {
            throw new RuntimeException(h + " failed", t);
        }
    }

    private int lastError() {
        try { return (int) GetLastError.invokeExact(); }
        catch (Throwable t) { throw new RuntimeException(t); }
    }

    @Override public String name() { return "panama-ffm (setupapi+hid+kernel32)"; }

    private MemorySegment hidGuid() {
        MemorySegment guid = arena.allocate(GUID);
        try {
            HidD_GetHidGuid.invokeExact(guid);
        } catch (Throwable t) {
            throw new RuntimeException("HidD_GetHidGuid", t);
        }
        return guid;
    }

    @Override public List<Device> enumerate(int vendorId) throws Exception {
        List<Device> out = new ArrayList<Device>();
        MemorySegment guid = hidGuid();
        MemorySegment hdi = MemorySegment.NULL;
        try {
            hdi = (MemorySegment) call(SetupDiGetClassDevsW, guid, MemorySegment.NULL,
                    MemorySegment.NULL, DIGCF_PRESENT | DIGCF_DEVICEINTERFACE);
            if (hdi.equals(MemorySegment.NULL)) {
                throw new Exception("SetupDiGetClassDevsW failed, gle=" + lastError());
            }
            MemorySegment ifData = arena.allocate(SP_DEVICE_INTERFACE_DATA);
            for (int i = 0; ; i++) {
                ifData.fill((byte) 0);
                ifData.set(ValueLayout.JAVA_INT, 0, (int) SP_DEVICE_INTERFACE_DATA.byteSize());
                boolean ok = (Boolean) call(SetupDiEnumDeviceInterfaces, hdi, MemorySegment.NULL,
                        guid, i, ifData);
                if (!ok) break;

                MemorySegment required = arena.allocate(ValueLayout.JAVA_INT);
                call(SetupDiGetDeviceInterfaceDetailW, hdi, ifData, MemorySegment.NULL, 0,
                        required, MemorySegment.NULL);
                int size = required.get(ValueLayout.JAVA_INT, 0);
                if (size <= 0) continue;
                MemorySegment detail = arena.allocate(size);
                detail.set(ValueLayout.JAVA_INT, 0, DETAIL_CB_SIZE);
                boolean detailOk = (Boolean) call(SetupDiGetDeviceInterfaceDetailW, hdi, ifData,
                        detail, size, required, MemorySegment.NULL);
                if (!detailOk) continue;

                String path = detail.asSlice(DETAIL_PATH_OFFSET).getString(0, StandardCharsets.UTF_16LE);
                Device d = describe(path);
                if (d != null && (vendorId == 0 || d.vendorId == vendorId)) out.add(d);
            }
        } finally {
            if (hdi != null && !hdi.equals(MemorySegment.NULL)) {
                try { call(SetupDiDestroyDeviceInfoList, hdi); } catch (Throwable ignored) {}
            }
        }
        return out;
    }

    private Device describe(String path) {
        MemorySegment h = createFile(path);
        if (h.equals(MemorySegment.NULL)) return new Device(0, 0, path, "<unreadable>");
        try {
            MemorySegment attrs = arena.allocate(HIDD_ATTRIBUTES);
            attrs.set(ValueLayout.JAVA_INT, 0, (int) HIDD_ATTRIBUTES.byteSize());
            boolean got = (Boolean) call(HidD_GetAttributes, h, attrs);
            if (!got) return new Device(0, 0, path, "<no attributes, gle=" + lastError() + ">");
            int vid = attrs.get(ValueLayout.JAVA_SHORT, 4) & 0xFFFF;
            int pid = attrs.get(ValueLayout.JAVA_SHORT, 6) & 0xFFFF;
            return new Device(vid, pid, path, productString(path));
        } catch (Throwable t) {
            throw new RuntimeException(t);
        } finally {
            closeHandle(h);
        }
    }

    private String productString(String path) {
        // Cheap identity: the instance portion of the device path already tells us
        // whether we are looking at the vendor collection or a mouse/keyboard collection.
        String needle = "mi_";
        int i = path.toLowerCase().indexOf(needle);
        return i < 0 ? "" : path.substring(i, Math.min(path.length(), i + 6));
    }

    private MemorySegment createFile(String path) {
        MemorySegment wpath = arena.allocateFrom(path, StandardCharsets.UTF_16LE);
        try {
            MemorySegment h = (MemorySegment) CreateFileW.invokeExact(wpath,
                    GENERIC_READ | GENERIC_WRITE, FILE_SHARE_READ_WRITE, MemorySegment.NULL,
                    OPEN_EXISTING, 0, MemorySegment.NULL);
            // INVALID_HANDLE_VALUE is -1
            if (h == null || h.equals(MemorySegment.NULL) || h.address() == -1L) {
                if (!h.equals(MemorySegment.NULL) && h.address() != -1L) closeHandle(h);
                return MemorySegment.NULL;
            }
            return h;
        } catch (Throwable t) {
            throw new RuntimeException("CreateFileW", t);
        }
    }

    private void closeHandle(MemorySegment h) {
        try { call(CloseHandle, h); } catch (Throwable ignored) {}
    }

    @Override public void open(Device device) throws Exception {
        handle = createFile(device.path);
        if (handle.equals(MemorySegment.NULL)) {
            throw new Exception("CreateFileW failed for " + device.path + " (gle=" + lastError()
                    + "); access denied usually means another process owns the collection)");
        }
        try { call(HidD_FlushQueue, handle); } catch (Throwable ignored) {}
    }

    @Override public void close() {
        if (!handle.equals(MemorySegment.NULL)) closeHandle(handle);
        handle = MemorySegment.NULL;
        // NOTE: the shared arena is deliberately NOT closed here. E2's collection picker
        // opens and closes the same transport repeatedly, and every downcall MethodHandle
        // was created against addresses looked up in that arena -- closing it would free
        // the symbols under our own handles. The arena dies with the process.
    }

    @Override public int sendFeatureReport(byte[] buf) throws Exception {
        MemorySegment m = arena.allocate(buf.length);
        MemorySegment.copy(buf, 0, m, ValueLayout.JAVA_BYTE, 0, buf.length);
        boolean ok = (Boolean) call(HidD_SetFeature, handle, m, buf.length);
        if (!ok) throw new Exception("HidD_SetFeature failed, gle=" + lastError());
        return buf.length;
    }

    @Override public int sendOutputReport(byte[] buf) throws Exception {
        MemorySegment m = arena.allocate(buf.length);
        MemorySegment.copy(buf, 0, m, ValueLayout.JAVA_BYTE, 0, buf.length);
        MemorySegment written = arena.allocate(ValueLayout.JAVA_INT);
        boolean ok = (Boolean) call(WriteFile, handle, m, buf.length, written, MemorySegment.NULL);
        if (!ok) throw new Exception("WriteFile failed, gle=" + lastError());
        return written.get(ValueLayout.JAVA_INT, 0);
    }

    @Override public int readReport(byte[] buf, int timeoutMs) throws Exception {
        MemorySegment m = arena.allocate(buf.length);
        MemorySegment got = arena.allocate(ValueLayout.JAVA_INT);
        boolean ok = (Boolean) call(ReadFile, handle, m, buf.length, got, MemorySegment.NULL);
        if (!ok) {
            int gle = lastError();
            // 122 = ERROR_INSUFFICIENT_BUFFER -> retry with a bigger buffer is the
            // caller's job; surface it clearly instead of spinning.
            throw new Exception("ReadFile failed, gle=" + gle
                    + " (122=insufficient buffer, 116=device not ready, 22=param/bad data)");
        }
        int n = got.get(ValueLayout.JAVA_INT, 0);
        MemorySegment.copy(m, ValueLayout.JAVA_BYTE, 0, buf, 0, n);
        return n;
    }


    /* ------------------------------------------------- HID descriptor caps */

    /** HIDP_CAPS is 32 USHORT fields (Sizes: 2+2+2+2+2 + 17 reserved + 10 counts = 64 bytes). */
    private static final MemoryLayout HIDP_CAPS =
            MemoryLayout.sequenceLayout(32, ValueLayout.JAVA_SHORT);
    /** HIDP_CAPS opens with {UsagePage, Usage}, both USHORT, so index 0 is the page. */
    private static final int CAPS_USAGE_PAGE = 0;
    private static final int CAPS_USAGE = 1;
    private static final int CAPS_INPUT_BYTES = 2;
    private static final int CAPS_OUTPUT_BYTES = 3;
    private static final int CAPS_FEATURE_BYTES = 4;

    /**
     * Ask the HID class driver what it thinks this collection's report sizes are.
     *
     * This is the answer to three measurements we could not otherwise explain: why a
     * 13-byte link-status report (0x7B) arrives as 54 bytes on Windows (padding to
     * InputReportByteLength), whether the one observed 108-byte read is genuine
     * dongle coalescing or something about that length, and why writing a 10-byte
     * rumble report reported 64 bytes written.
     */
    @Override public String describeCaps() {
        if (handle == null || handle.equals(MemorySegment.NULL)) return "";
        try (Arena a = Arena.ofConfined()) {
            MemorySegment pp = a.allocate(ValueLayout.ADDRESS);
            int got = (Integer) call(HidD_GetPreparsedData, handle, pp);
            if (got == 0) return "HidD_GetPreparsedData failed, gle=" + lastError();
            MemorySegment data = pp.get(ValueLayout.ADDRESS, 0);
            MemorySegment caps = a.allocate(HIDP_CAPS);
            int status = (Integer) call(HidP_GetCaps, data, caps);
            String out;
            if (status != HIDP_STATUS_SUCCESS) {
                out = "HidP_GetCaps failed, status=0x" + Integer.toHexString(status);
            } else {
                out = String.format(
                        "usage=0x%X/0x%X InputReportByteLength=%d OutputReportByteLength=%d FeatureReportByteLength=%d",
                        u16(caps, CAPS_USAGE), u16(caps, CAPS_USAGE_PAGE),
                        u16(caps, CAPS_INPUT_BYTES), u16(caps, CAPS_OUTPUT_BYTES),
                        u16(caps, CAPS_FEATURE_BYTES));
            }
            call(HidD_FreePreparsedData, data);
            return out;
        } catch (Throwable t) {
            return "caps unavailable: " + t;
        }
    }

    private static int u16(MemorySegment caps, int fieldIndex) {
        return caps.get(ValueLayout.JAVA_SHORT, fieldIndex * 2L) & 0xFFFF;
    }
}
