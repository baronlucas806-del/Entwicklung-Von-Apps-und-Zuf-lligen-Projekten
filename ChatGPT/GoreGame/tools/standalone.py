"""Pack the game's unmodified assets into one HTML file for Android and offline browser use."""
from pathlib import Path
import base64
import re
import sys

assets = Path(__file__).resolve().parents[1] / "assets"
html = (assets / "index.html").read_text()
css = (assets / "game.css").read_text()
for font in assets.glob("*.ttf"):
    uri = "data:font/ttf;base64," + base64.b64encode(font.read_bytes()).decode()
    css = css.replace(font.name, uri)
html = html.replace('<link rel="stylesheet" href="game.css">', '<style>' + css + '</style>')
for image in assets.glob("*.svg"):
    uri = "data:image/svg+xml;base64," + base64.b64encode(image.read_bytes()).decode()
    html = html.replace(image.name, uri)
for script in re.findall(r'<script src="([^"]+)"></script>', html):
    js = (assets / script).read_text().replace("</script", r"<\/script")
    html = html.replace(f'<script src="{script}"></script>', '<script>' + js + '</script>')
Path(sys.argv[1]).write_text(html, encoding="utf-8")
