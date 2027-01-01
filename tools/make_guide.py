"""Writes the page that Klarify-Setup.exe opens when the board is ready: app QR code, demo, wiring, watch."""
import sys
from pathlib import Path

import qrcode

APK_URL = "https://github.com/user-is-surya/klarify-prototype/releases/latest/download/Klarify.apk"
WIRES = [("VDD", "3V3", "#c81e35", "never 5V or VIN: it destroys the mic"), ("GND", "GND", "#14213d", ""), ("L/R", "GND", "#14213d", "any GND pin"),
         ("SCK", "GPIO 26 (D26)", "#b97a00", ""), ("WS", "GPIO 25 (D25)", "#2457d0", ""), ("SD", "GPIO 33 (D33)", "#1d7a4c", "")]


def qr_svg(text: str) -> str:
    q = qrcode.QRCode(border=4, error_correction=qrcode.constants.ERROR_CORRECT_M)
    q.add_data(text)
    m = q.get_matrix()
    d = "".join(f"M{x},{y}h1v1h-1z" for y, row in enumerate(m) for x, on in enumerate(row) if on)
    return f'<svg class="qr" viewBox="0 0 {len(m)} {len(m)}" role="img" aria-label="QR code to download the Klarify app"><rect width="100%" height="100%" fill="#fff"/><path d="{d}"/></svg>'


def wiring_svg() -> str:
    rows = []
    for i, (mic, esp, colour, note) in enumerate(WIRES):
        y = 74 + i * 46
        rows.append(f'<line x1="150" y1="{y}" x2="410" y2="{y}" stroke="{colour}" stroke-width="7"/><circle cx="150" cy="{y}" r="8" fill="{colour}"/><circle cx="410" cy="{y}" r="8" fill="{colour}"/>'
                    f'<text x="130" y="{y + 7}" text-anchor="end">{mic}</text><text x="430" y="{y + 7}">{esp}</text>'
                    + (f'<text class="n" x="280" y="{y - 9}" text-anchor="middle">{note}</text>' if note else ""))
    return ('<svg class="wires" viewBox="0 0 620 340" role="img" aria-label="Microphone wiring, also listed below"><rect x="20" y="10" width="140" height="320" rx="14"/>'
            '<rect x="400" y="10" width="200" height="320" rx="14"/><text x="90" y="40" text-anchor="middle">INMP441</text><text x="500" y="40" text-anchor="middle">ESP32</text>' + "".join(rows) + "</svg>")


PAGE = """<!doctype html><html lang="en"><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>Klarify: next steps</title>
<style>
body{margin:0;background:#dce8e5;color:#14213d;font:18px/1.5 "Segoe UI",system-ui,sans-serif}main{max-width:860px;margin:auto;padding:40px 24px 64px}
h1{font-size:46px;line-height:1.1;margin:0 0 8px}h2{font-size:27px;margin:0 0 10px}section{border-top:4px solid #14213d;padding:24px 0 30px}
.app{display:flex;gap:32px;align-items:center;flex-wrap:wrap}.app>div{flex:1 1 320px}.qr{width:250px;border-radius:12px}ol{padding-left:24px;margin:0}li{margin:7px 0}
.stop{background:#c81e35;color:#fff;font-weight:700;padding:12px 18px;border-radius:10px;margin:0 0 14px}.wires{width:100%;background:#f1f5f4;border-radius:14px}
.wires rect{fill:#fff;stroke:#14213d;stroke-width:3}.wires text{font-size:19px;font-weight:700;fill:#14213d}.wires .n{font-size:13px;fill:#c81e35}a{color:#14213d}
</style><main><h1>The board is ready</h1><p>Three things are left. Keep the board powered.</p>
<section class="app">@QR@<div><h2>1. Get the app</h2><ol><li>Put the phone on <b>the same Wi-Fi</b> as the board.</li><li>Scan this code with an Android phone and open the download.</li>
<li>If Android asks, allow installing from your browser.</li><li>Open Klarify and allow notifications. It finds the board and pairs by itself.</li></ol>
<p>If it says it is not paired, press the <b>BOOT</b> button on the board once.</p></div></section>
<section><h2>2. Try it without the microphone</h2><p>In the app, open <b>Settings</b>, find <b>Demo</b> and tap a sound. The phone should buzz within a few seconds.
Also tap <b>Keep Klarify running</b>. For a smartwatch, turn on Klarify notifications in the watch's own phone app.</p></section>
<section><h2>3. Add the microphone</h2><p class="stop">Unplug the USB cable before you touch any wire.</p>@WIRES@
<p>Match the names printed on both boards; their order may differ from this picture. Plug the cable back in, run Klarify Setup again and choose <b>3, Check the microphone</b>.</p></section>
<section><h2>If something goes wrong</h2><ol style="list-style:disc"><li><b>The app cannot find the board:</b> check that both use the same Wi-Fi. College Wi-Fi often blocks this, so use a phone hotspot set to 2.4 GHz and choose 2 in Klarify Setup.</li>
<li><b>The microphone fails on demo day:</b> use Settings, Demo in the app, or choose 4 in Klarify Setup.</li><li><b>Updates</b> arrive over Wi-Fi. You do not need the cable again.</li></ol>
<p>Klarify is a student prototype. Do not rely on it as your only smoke alarm.</p></section></main></html>"""


def build(out: Path) -> None:
    out.write_text(PAGE.replace("@QR@", qr_svg(APK_URL)).replace("@WIRES@", wiring_svg()), encoding="utf-8", newline="\n")


if __name__ == "__main__":
    build(Path(sys.argv[1]))
