#!/usr/bin/env python3
"""Run QuietGuard integration tests on a fresh, dedicated Android emulator."""
import pathlib
import re
import socketserver
import subprocess
import sys
import threading

ROOT = pathlib.Path(__file__).resolve().parents[1]
APP = "com.bernaferrari.quietguard"
APKS = ROOT / "app/build/outputs/apk"


class Echo(socketserver.BaseRequestHandler):
    def handle(self):
        self.request.settimeout(4)
        try:
            payload = self.request.recv(1)
        except (TimeoutError, ConnectionError):
            # The emulator can open a host connection before forwarding app data.
            return
        if payload == b"*":
            self.server.probes += 1
            self.request.sendall(b"*")


def main(serial):
    if not re.fullmatch(r"emulator-\d+", serial):
        sys.exit("Pass a dedicated Android emulator serial")

    def adb(*args, timeout=180):
        return subprocess.check_output(
            ["adb", "-s", serial, *args], text=True, timeout=timeout
        ).strip()

    if adb("emu", "avd", "name").splitlines()[0] != "QuietGuardCheck":
        sys.exit("Use a disposable AVD named QuietGuardCheck")
    if adb("shell", "getprop", "sys.boot_completed") != "1":
        sys.exit("Wait for Android to finish booting")
    packages = adb("shell", "pm", "list", "packages", APP).splitlines()
    if any("package:" + name in packages for name in (APP, APP + ".test")):
        sys.exit("Start with a fresh emulator without QuietGuard installed")

    installed = []
    try:
        for name, path in (
            (APP, "debug/app-debug.apk"),
            (APP + ".test", "androidTest/debug/app-debug-androidTest.apk"),
        ):
            print(adb("install", "-t", str(APKS / path)))
            installed.append(name)
        adb("shell", "appops", "set", APP, "ACTIVATE_VPN", "allow")
        with socketserver.ThreadingTCPServer(("127.0.0.1", 0), Echo) as server:
            server.probes = 0
            threading.Thread(target=server.serve_forever, daemon=True).start()
            result = adb(
                "shell", "am", "instrument", "-w", "-e", "echoPort",
                str(server.server_address[1]), APP + ".test/androidx.test.runner.AndroidJUnitRunner",
                timeout=300,
            )
            print(result)
            summary = re.search(r"OK \((\d+) tests\)", result)
            if not summary or int(summary[1]) < 2 or server.probes != 4:
                sys.exit(f"VPN tests failed or were skipped. Received {server.probes} of 4 expected echoes")
    finally:
        for name in reversed(installed):
            adb("uninstall", name)


if __name__ == "__main__":
    if len(sys.argv) != 2:
        sys.exit("Usage: scripts/verify-vpn.py emulator-5576")
    main(sys.argv[1])
