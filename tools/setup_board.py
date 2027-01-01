"""Klarify-Setup.exe: one program that sets up a board from a Windows laptop.
Installs Klarify over USB, sends the Wi-Fi details down the same cable, then opens a page with a QR code for the app."""
from __future__ import annotations

import queue
import re
import subprocess
import sys
import time
import webbrowser
from pathlib import Path

import feed
from protocol import encode_ping, encode_wifi

HERE = Path(getattr(sys, "_MEIPASS", Path(__file__).resolve().parent.parent / "dist" / "klarify-demo"))
WRONG_PASSWORD = {2, 15, 202, 204}  # ESP-IDF wifi_err_reason_t: auth expired, handshake timeouts, auth failed
NOT_FOUND = {201}


class SetupError(Exception):
    pass


def current_wifi(text: str | None = None) -> tuple[str, bool]:
    """(name of the Wi-Fi this laptop is on, whether it is on a 5 GHz or 6 GHz band)."""
    if text is None:
        try:
            r = subprocess.run(["netsh", "wlan", "show", "interfaces"], capture_output=True, timeout=10)
            text = r.stdout.decode("utf-8", "replace")
        except Exception:
            return "", False
    name = re.search(r"^\s*SSID\s*:\s*(.+?)\s*$", text, re.M)
    channel = re.search(r"^\s*Channel\s*:\s*(\d+)", text, re.M)
    band = re.search(r"^\s*Band\s*:\s*([\d.]+)", text, re.M)
    high = not band.group(1).startswith("2") if band else bool(channel and int(channel.group(1)) > 14)
    return (name.group(1) if name else ""), bool(name) and high


def wifi_problem(name: str, password: str) -> str | None:
    if not 1 <= len(name.encode()) <= 32:
        return "The Wi-Fi name must be 1 to 32 characters."
    if password and not 8 <= len(password.encode()) <= 63:
        return "A Wi-Fi password has 8 to 63 characters. Leave it empty only if the Wi-Fi has none."
    return None


def ask_wifi() -> tuple[str, str]:
    here, high = current_wifi()
    print("\nWhich Wi-Fi should Klarify use? Your phone must use the same one.")
    print("Klarify needs 2.4 GHz Wi-Fi. A phone hotspot works too, if it is set to 2.4 GHz.")
    if high:
        print("This laptop is on 5 GHz. If your router has a separate 2.4 GHz name, type that one.")
    while True:
        name = input(f"  Wi-Fi name [{here}]: " if here else "  Wi-Fi name: ").strip() or here
        password = input("  Wi-Fi password (you will see it as you type): ")
        problem = wifi_problem(name, password)
        if not problem:
            return name, password
        print("  " + problem)


def wait_for_port(find=feed.find_port, sleep=time.sleep) -> str:
    port, waited = find(), 0
    if not port:
        print("\nPlug the ESP32 into this laptop with a USB cable. Waiting for it...")
    while not port:
        sleep(1)
        waited += 1
        if waited == 20:
            print("Still nothing. Try another cable: many only charge. Then try another USB port.")
        if waited == 45:
            print("If Device Manager shows an unknown USB device, install the CP210x or CH340 driver.")
        port = find()
    return port


def flash(port: str) -> None:
    import esptool

    print(f"\nInstalling Klarify on {port}. This takes about a minute. Keep the cable in.")
    print('If it waits at "Connecting...", hold the BOOT button on the board until it continues.\n')
    try:
        esptool.main(["--chip", "esp32", "--port", port, "--baud", "460800", "write-flash", "0x0", str(HERE / "firmware.bin")])
    except SystemExit as e:
        if e.code:
            raise SetupError("The install stopped.")
    except Exception as e:
        raise SetupError(f"The install stopped: {e}")


def lines(link, seconds: float, clock=time.monotonic):
    end = clock() + seconds
    while clock() < end:
        try:
            yield link.lines.get(timeout=0.25)
        except queue.Empty:
            if not link.alive:
                raise SetupError("The board was unplugged.")
            yield ""


def wait_ready(link, seconds: float = 20) -> str:
    """Version of the Klarify software on the board."""
    last = 0.0
    for line in lines(link, seconds):
        if line.startswith("PONG klarify-fw "):
            return line.split()[-1]
        if time.monotonic() - last > 1:
            last = time.monotonic()
            link.write(encode_ping())
    raise SetupError("The board does not answer. Press its EN (reset) button, then try again.")


def send_wifi(link, name: str, password: str, seconds: float = 50) -> str:
    """Saves the Wi-Fi on the board and waits until it joins. Returns the board's address."""
    link.write(encode_wifi(name, password))
    saved, bad, missing = False, 0, 0
    for line in lines(link, seconds):
        if line == "WIFI rejected":
            raise SetupError("The board refused that Wi-Fi name or password.")
        saved = saved or line == "WIFI saved"
        if not saved:
            continue  # anything earlier is about the previous Wi-Fi
        m = re.match(r"WIFI connected (.*) http://(\S+)$", line)
        if m and m.group(1) == name:
            return m.group(2)
        m = re.match(r"WIFI failed (\d+)$", line)
        if m:
            bad += int(m.group(1)) in WRONG_PASSWORD
            missing += int(m.group(1)) in NOT_FOUND
        if bad >= 2:
            raise SetupError("The Wi-Fi password looks wrong. Capital letters matter.")
    if not saved:
        raise SetupError("The board did not accept the Wi-Fi details. Choose 1 to install Klarify first.")
    if missing:
        raise SetupError(f'The board cannot see "{name}". Check the spelling, move closer, or use a 2.4 GHz Wi-Fi.')
    raise SetupError("The board could not join that Wi-Fi.")


def connect_wifi(port: str, details: tuple[str, str]) -> None:
    link = feed.SerialLink(port)
    try:
        version = wait_ready(link)
        print(f"\nKlarify {version} is running on the board.")
        while True:
            print(f'Connecting it to "{details[0]}". This can take up to a minute...')
            try:
                address = send_wifi(link, *details)
                print(f"Connected. The board's address is {address}")
                return
            except SetupError as e:
                if not link.alive:
                    raise
                print(f"\n{e}\nLet's try the Wi-Fi again. Press Ctrl+C to stop.")
                details = ask_wifi()
    finally:
        link.close()


def set_up() -> None:
    details = ask_wifi()
    port = wait_for_port()
    flash(port)
    time.sleep(1)
    connect_wifi(wait_for_port(), details)
    open_guide()
    print("\nDONE. A page with the next steps has opened in your browser.")
    print("Scan its QR code with the phone within 15 minutes, so the app can pair by itself.")


def open_guide() -> None:
    # Copied out first: the files inside this program disappear when it closes.
    page = Path.home() / "Klarify-next-steps.html"
    page.write_bytes((HERE / "guide.html").read_bytes())
    webbrowser.open(page.as_uri())


def mic_verdict(seen: list[tuple[bool, int]]) -> str:
    if not seen:
        return "The board sent no microphone reading. Press its EN (reset) button and try again."
    if not any(ok for ok, _ in seen):
        return "NOT FOUND. Unplug the board, then check all six microphone wires, 3V3 and GND first."
    levels = [n for ok, n in seen if ok]
    if max(levels) < 3 * max(min(levels), 1):
        return "The microphone is connected, but nothing loud arrived. Clap right next to it and try again."
    return "The microphone WORKS."


def check_mic(seconds: float = 20) -> None:
    link = feed.SerialLink(wait_for_port())
    seen = []
    try:
        wait_ready(link)
        print(f"\nClap or talk near the microphone for {seconds:.0f} seconds. The bar should jump.\n")
        for line in lines(link, seconds):
            m = re.match(r"MIC (ok|NOT FOUND) level (\d+)", line)
            if m:
                seen.append((m.group(1) == "ok", int(m.group(2))))
                print(f"  {m.group(1):9} {'#' * min(50, int(int(m.group(2)) ** 0.5))}")
    finally:
        link.close()
    print("\n" + mic_verdict(seen))


MENU = """
==============================================
  KLARIFY SETUP
==============================================
  1  Set up the board (start here)
  2  Change the Wi-Fi
  3  Check the microphone
  4  Demo: play sounds from this laptop
  5  Show the phone and wiring steps
  0  Close
"""


def main() -> int:
    if sys.argv[1:] == ["--check"]:  # used by the release test: is everything packed inside?
        import esptool
        print("firmware", (HERE / "firmware.bin").stat().st_size, "guide", (HERE / "guide.html").stat().st_size, "esptool", esptool.__version__)
        return 0
    actions = {"1": set_up, "2": lambda: connect_wifi(wait_for_port(), ask_wifi()), "3": check_mic, "4": lambda: feed.main([]), "5": open_guide}
    while True:
        print(MENU)
        try:
            choice = input("Type a number and press Enter [1]: ").strip() or "1"
        except (EOFError, KeyboardInterrupt):
            return 0
        if choice == "0":
            return 0
        try:
            actions.get(choice, lambda: print("Please type a number from 0 to 5."))()
        except KeyboardInterrupt:
            print("\nStopped.")
        except (SetupError, OSError) as e:
            print(f"\nPROBLEM: {e}\nClose other programs that use the board, check the cable, then try again.")


if __name__ == "__main__":
    sys.exit(main())
