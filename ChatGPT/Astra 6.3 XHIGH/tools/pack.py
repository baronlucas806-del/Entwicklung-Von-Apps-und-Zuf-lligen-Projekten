"""Bundle local assets for WebView. File origins cannot always upload image textures to WebGL."""
from pathlib import Path
import base64
import json
import sys

assets = Path('assets')
html = (assets/'index.html').read_text(encoding='utf-8')
def inline(path, mime):
    return 'data:' + mime + ';base64,' + base64.b64encode(path.read_bytes()).decode('ascii')

# Keep JS and style files individually inspectable inside the installed package.
out = Path(sys.argv[1])
out.mkdir(parents=True, exist_ok=True)
for path in list(assets.glob('*.js')) + list(assets.glob('*.css')):
    (out/path.name).write_bytes(path.read_bytes())
textures = {p.name:inline(p, 'image/png') for p in sorted(assets.glob('*.png'))}
(out/'images.js').write_text('const images='+json.dumps(textures)+';\n'
    'THREE.DefaultLoadingManager.setURLModifier(url=>images[url]||url);\n', encoding='utf-8')
html = html.replace('src="abendgold.ogg"', 'src="'+inline(assets/'abendgold.ogg', 'audio/ogg')+'"')
html = html.replace('<script src="ride.js">','<script src="images.js"></script><script src="ride.js">')
(out/'index.html').write_text(html, encoding='utf-8')
