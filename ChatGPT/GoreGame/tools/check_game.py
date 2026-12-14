"""Run with Playwright and Chromium. Tests the actual files from the signed APK."""
from pathlib import Path
import os
import subprocess
import sys
import tempfile
import zipfile
from playwright.sync_api import sync_playwright

root = Path(__file__).resolve().parents[1]
output = Path(os.environ.get("SCREENSHOTS", "/tmp/goregame"))
output.mkdir(parents=True, exist_ok=True)
with zipfile.ZipFile(root / "GoreGame.apk") as apk, sync_playwright() as pw:
    document = apk.read("assets/index.html")
    with tempfile.TemporaryDirectory() as tmp:
        packed = Path(tmp) / "index.html"
        subprocess.run([sys.executable, root / "tools/standalone.py", packed], check=True)
        assert packed.read_bytes() == document, "APK is not current"
    for source in (root / "assets").iterdir():
        if source.suffix == ".html":
            continue
        if source.suffix in {".ttf", ".svg"}:
            import base64
            assert base64.b64encode(source.read_bytes()) in document, source
        elif source.suffix == ".js":
            assert source.read_bytes().replace(b"</script", br"<\/script") in document, source

    requested = []
    def serve(route):
        requested.append(route.request.url)
        if route.request.url != "https://game.invalid/index.html":
            route.abort()
        else:
            route.fulfill(body=document, content_type="text/html; charset=utf-8")

    browser = pw.chromium.launch(executable_path=os.getenv("CHROMIUM", "/usr/bin/chromium"),
                                 args=["--enable-unsafe-swiftshader", "--use-angle=swiftshader"])
    page = browser.new_page(viewport={"width": 960, "height": 480}, has_touch=True, is_mobile=True)
    page.set_default_timeout(90000)
    errors = []
    page.on("pageerror", lambda e: errors.append(str(e)))
    page.route("**/*", serve)
    page.goto("https://game.invalid/index.html")
    page.evaluate("document.fonts.ready")
    for w, h in [(800, 600), (844, 390), (960, 480)]:
        page.set_viewport_size({"width": w, "height": h})
        page.locator("#corner .help").tap()
        assert page.locator("#closeHelp").bounding_box()["y"] < h - h * .1
        page.screenshot(path=output / f"guide-{w}.png")
        page.locator("#closeHelp").tap()
        page.screenshot(path=output / f"menu-{w}.png")
    page.locator("#start .police").tap()
    page.reload()
    assert not page.evaluate("sim.police")
    page.locator("#start .police").tap()
    page.locator("#begin").tap()
    page.wait_for_function("sim.clock > 0")
    page.screenshot(path=output / "city.png",timeout=90000)
    print("Rendering", page.evaluate("view.gl.info.render"),flush=True)
    session = page.context.new_cdp_session(page)
    def touch(event, points):
        session.send("Input.dispatchTouchEvent", {"type": "touch" + event, "touchPoints": points})

    def center(selector):
        box = page.locator(selector).bounding_box()
        return dict(x=box["x"]+box["width"]/2, y=box["y"]+box["height"]/2)

    grip = center('[data-act="grip"]')
    touch("Start", [grip])
    touch("Move", [dict(x=grip["x"]+46,y=grip["y"])])
    page.wait_for_function("sim.pull && sim.pull.t>=.42")
    assert page.evaluate("sim.pull.limb") == 1
    page.screenshot(path=output / "pull.png",timeout=90000)
    touch("End", [])
    page.wait_for_function("sim.heat>0 && sim.people.some(p=>p.cop)")
    page.locator("#pauseBtn").tap()
    page.locator("#pausePanel .police").tap()
    assert page.evaluate("!sim.police && !sim.people.some(p=>p.cop)")
    page.locator("#resume").tap()
    page.locator('[data-act="switch"]').tap()
    assert page.evaluate("sim.weapon===1")
    page.locator('[data-act="fly"]').tap()
    stick=center("#stick")
    touch("Start", [dict(x=stick["x"],y=stick["y"]-52)])
    page.wait_for_function("sim.hero.y>=37 && sim.hero.z<0")
    touch("End", [])
    page.screenshot(path=output / "flight.png",timeout=90000)
    page.keyboard.press("Escape")
    assert page.evaluate("mode==='paused'")
    assert set(requested) == {"https://game.invalid/index.html"}, requested
    assert not errors, errors
    print("APK assets, menu, settings, touch controls, pull, police, flight and pause passed")
    browser.close()
