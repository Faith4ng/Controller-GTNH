#!/usr/bin/env bash
#
# Wire up this WSL instance so it can see a controller forwarded from Windows, and so the mod can
# open it without root. Run once; re-run after a WSL restart if the module is gone.
#
#   sudo tools/wsl-usb-setup.sh
#
# The same udev rule is what a Linux player needs on a normal machine, because /dev/hidraw* is
# root-only by default there too -- if the mod reports "permission denied" on Linux, this is why.
set -euo pipefail

VENDOR=28de    # Valve: Steam Controller 2026, the Puck, and the bootloader all use this

if [[ ${EUID} -ne 0 ]]; then
    echo "This needs root, because it loads a kernel module and writes a udev rule:" >&2
    echo "    sudo $0" >&2
    exit 1
fi

echo "1/3  loading vhci-hcd (the virtual USB host controller usbipd-win attaches to)"
if ! modprobe vhci-hcd; then
    echo "     failed. This kernel may not ship the usbip modules:" >&2
    echo "     ls /lib/modules/\$(uname -r)/kernel/drivers/usb/usbip/" >&2
    exit 1
fi
echo "     loaded"

echo "2/3  letting non-root processes open Valve HID devices"
cat > /etc/udev/rules.d/70-controllergtnh.rules <<RULE
# Controller GTNH: Valve Steam Controller 2026 / Puck / bootloader.
# Without this, /dev/hidraw* stays root-only and the mod cannot open the device.
SUBSYSTEM=="hidraw", ATTRS{idVendor}=="$VENDOR", MODE="0666"
SUBSYSTEM=="usb",    ATTRS{idVendor}=="$VENDOR", MODE="0666"
RULE
udevadm control --reload-rules 2>/dev/null || echo "     (udevadm not available; rule written anyway)"

echo "3/3  checking what the Linux HID backend needs"
# grep without -q on purpose. With -q, grep exits at the first match, ldconfig dies of SIGPIPE on
# the closed pipe, and pipefail turns exit code 141 into "the library is missing" -- a false alarm
# on a machine that has it. Leaving -q off lets grep read to the end, so ldconfig exits cleanly.
if ldconfig -p 2>/dev/null | grep "libudev.so.1" >/dev/null; then
    echo "     libudev.so.1 present (hid4java enumerates devices through it)"
else
    echo "     libudev.so.1 is MISSING; hid4java cannot enumerate devices without it." >&2
    echo "     Install it first, e.g. sudo apt install libudev1" >&2
    exit 1
fi

cat <<'NEXT'

Done. Now forward the controller from an elevated Windows PowerShell:

    winget install --exact --id dorssel.usbipd-win      # once ever
    usbipd list                                          # find the Steam Controller's BUSID
    usbipd bind   --busid <BUSID>                        # once, survives reboot (needs admin)
    usbipd attach --wsl --busid <BUSID>                  # after every unplug/reboot

Then check from here:

    ls -l /dev/hidraw*        # should list a Valve device, mode crw-rw-rw-

Note: if Steam is running on Windows it may hold the controller, and bind will fail. Exit Steam
first, or disable "Steam Controller" support in its settings, then bind.
NEXT
