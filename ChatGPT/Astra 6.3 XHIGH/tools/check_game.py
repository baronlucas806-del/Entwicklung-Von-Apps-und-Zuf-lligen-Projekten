"""Headless WebGL smoke test against the files actually packed in Landwind.apk."""
import http.server
from functools import partial
from pathlib import Path
import tempfile
import threading
import zipfile
from playwright.sync_api import sync_playwright

class Quiet(http.server.SimpleHTTPRequestHandler):
    def log_message(self, *args):
        pass

with tempfile.TemporaryDirectory() as folder, sync_playwright() as pw:
    with zipfile.ZipFile('Landwind.apk') as apk:
        for name in apk.namelist():
            if name.startswith('assets/'):
                apk.extract(name,folder)
    server=http.server.ThreadingHTTPServer(('127.0.0.1',0),partial(Quiet,directory=folder))
    threading.Thread(target=server.serve_forever,daemon=True).start()
    browser=pw.chromium.launch(executable_path='/usr/bin/chromium',headless=True,
                               args=['--enable-unsafe-swiftshader','--use-angle=swiftshader'])
    page=browser.new_page(viewport={'width':844,'height':390},has_touch=True,is_mobile=True)
    errors=[]
    page.on('console',lambda msg:errors.append(msg.text) if msg.type=='error' else None)
    page.on('pageerror',lambda exc:errors.append(str(exc)))
    # Step frames manually so the software renderer can test minutes of game time quickly.
    page.add_init_script('window.requestAnimationFrame=f=>{window.nextFrame=f;return 1}')
    page.goto('http://127.0.0.1:'+str(server.server_port)+'/assets/index.html')
    js=page.evaluate
    def tap(selector):
        x,y=js('''id=>{const r=document.getElementById(id).getBoundingClientRect();
                  return [r.x+r.width/2,r.y+r.height/2]}''',selector)
        page.touchscreen.tap(x,y)
    assert js("mode==='home'"),errors
    tap('start')
    assert js("mode==='hud'")
    js("nextFrame(performance.now()+35)")
    cdp=page.context.new_cdp_session(page)
    def touch(buttons):
        points=[]
        for i,k in enumerate(buttons):
            x,y=js('id=>{const r=$(id).getBoundingClientRect();return [r.x+r.width/2,r.y+r.height/2]}',k)
            points.append(dict(x=x,y=y,id=i))
        cdp.send('Input.dispatchTouchEvent',dict(type='touchStart' if buttons else 'touchEnd',touchPoints=points))
    touch(['drive','right'])
    js('simulate(.45)')
    assert js('state.turn>.6 && state.speed>0'),js('state')
    touch([])
    assert js('pointers.size===0')
    tap('auto')
    assert js('cruise')
    tap('pause')
    assert js("mode==='break'&&!cruise")
    tap('rescue')
    assert js("mode==='hud'")
    tap('auto')
    js('simulate(142);hud()')
    assert js('state.quest===3 && state.coins===75'),js('state')
    assert js('music.readyState>=2 && !music.paused')
    tap('shop')
    assert js("mode==='garage'")
    js("document.querySelector('[data-index=\"1\"]').click()")
    assert js('state.bike===1 && state.coins===20')
    tap('closeShop')
    tap('pause')
    tap('musicBtn')
    tap('qualityBtn')
    tap('steerBtn')
    assert js("music.paused&&!state.shadows&&!state.assist")
    page.reload()
    assert js('state.bike===1 && state.coins===20 && state.quest===3 && !state.music && !state.shadows')
    tap('start')
    js('nextFrame(performance.now()+40)')
    print('Touch, simultaneous steering, cruise, pause, recovery, music, quest, bike purchase, save and reload OK',flush=True)
    for w,h in [(640,360),(960,432),(1024,768)]:
        page.set_viewport_size(dict(width=w,height=h))
        for mode in ('home','hud','garage','break'):
            js('name=>screen(name)',mode)
            assert js('''[...document.querySelectorAll('button,.panel')].every(e=>{
                const r=e.getBoundingClientRect();
                return r.x>=-1 && r.y>=-1 && r.right<=innerWidth+1 && r.bottom<=innerHeight+1
            })'''),(w,h,mode)
    assert not errors,errors
    print('WebGL, packed assets and layouts OK')
    browser.close()
    server.shutdown()
