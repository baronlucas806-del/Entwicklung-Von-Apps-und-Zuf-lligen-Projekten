"use strict";
const $=id=>document.getElementById(id);
const all=s=>[...document.querySelectorAll(s)];
const pressed=new Set(),stick={x:0,z:0};
let saved={};
try{saved=JSON.parse(localStorage.getItem('goregame')||'{}');}catch(e){}
let sound=saved.sound!==false, audio=null;
function play(name){
    if(!sound||!audio)return;
    const tones={pick:[480,970,.21],wave:[132,24,.54],grip:[100,300,.33],
        snap:[294,44,.22],fly:[120,540,.35],dash:[440,94,.14],zap:[870,90,.16],
        siren:[430,780,.4],stun:[180,45,.28]};
    const [lo,hi,d]=tones[name];
    const osc=audio.createOscillator(),gain=audio.createGain(),t=audio.currentTime;
    osc.type=['grip','snap','stun'].includes(name)?'sawtooth':'triangle';
    osc.frequency.value=lo;osc.frequency.exponentialRampToValueAtTime(hi,t+d);
    gain.gain.setValueAtTime(.0001,t);gain.gain.linearRampToValueAtTime(.115,t+.012);
    gain.gain.exponentialRampToValueAtTime(.0001,t+d);
    osc.connect(gain);gain.connect(audio.destination);osc.start();osc.stop(t+d);
}
function wake(){
    if(!sound)return;
    try{if(!audio)audio=new AudioContext();if(audio.state==='suspended')audio.resume();}catch(e){}
}
let sim=new Simulation(saved,play), view=null, mode='title', help=false, last=0;
let savedCount=sim.collected.size,gripPointer=null,shootPointer=null,joystick=null,look=null;
const buttons=Object.fromEntries(all('[data-act]').map(b=>[b.dataset.act,b]));
function save(){
    savedCount=sim.collected.size;
    try{localStorage.setItem('goregame',JSON.stringify({...sim.state(),sound}));}catch(e){}
    for(const btn of all('.police')){
        btn.setAttribute('aria-pressed',String(sim.police));
        btn.querySelector('b').textContent=sim.police?'AN':'AUS';
    }
    for(const btn of all('.sound')){
        btn.setAttribute('aria-pressed',String(sound));
        btn.querySelector('use').setAttribute('href',sound?'#speaker':'#mute');
    }
}
save();
function cover(){
    const cv=$('backdrop'),w=cv.width=Math.round(1000*innerWidth/innerHeight),h=cv.height=1000;
    const c=cv.getContext('2d'),rng=randomStream(322);
    const gradient=c.createLinearGradient(0,0,0,h);
    gradient.addColorStop(0,'#ff5532');gradient.addColorStop(.49,'#ffb438');gradient.addColorStop(1,'#ff4972');
    c.fillStyle=gradient;c.fillRect(0,0,w,h);
    function poly(fill,...points){
        c.fillStyle=fill;c.beginPath();for(let i=0;i<points.length;i+=2)c.lineTo(points[i],points[i+1]);c.closePath();c.fill();
    }
    function circle(x,y,r,fill){c.fillStyle=fill;c.beginPath();c.arc(x,y,r,0,2*PI);c.fill();}
    const cx=w*.62;
    c.save();c.translate(cx,446);
    for(let i=0;i<40;i++){c.rotate(.157);poly('#fff89435',0,0,2400,-180,2400,rng()*90);}
    c.restore();
    for(let i=0;i<w;i+=12)for(let j=0;j<390;j+=12){
        circle(i+(j%24?6:0),j,(1-j/390)*4.3,'#b91f4655');
    }
    circle(cx,440,409,'#fff6b8');circle(cx,440,366,'#ffe879');
    for(let i=0;i<26;i++){
        const x=rng()*w,y=rng()*530+145;
        poly('#fff3bc99',x,y,x+220,y-28,x+153,y-13,x+277,y-18,x+82,y+6);
    }
    for(let j=0;j<3;j++){
        const col=['#c54b58','#6d3159','#251b40'][j];
        for(let x=-15;x<w;){
            const width=42+Math.floor(rng()*93),height=120+(2-j)*74+rng()*(236+63*(2-j));
            const y=h-height;
            c.fillStyle=col;c.fillRect(x,y,width,height);c.fillRect(x+12,y-19,width*.56,20);
            c.fillRect(x+21,y-65,4,50);
            for(let u=10;u<width-12;u+=19)for(let v=22;v<height;v+=26)
                if(rng()<.5){c.fillStyle='#ffac647d';c.fillRect(x+u,y+v,9,13);}
            x+=width+3;
        }
    }
    function palm(x,y,scale){
        const col='#19152d';
        c.save();c.translate(x,y);c.scale(scale,scale);
        poly(col,-100,900,-27,285,-3,0,5,0,3,308,-51,900);
        for(let i=0;i<10;i++){
            const l=140+rng()*125;
            c.rotate(PI*.2);c.beginPath();c.moveTo(0,0);c.quadraticCurveTo(l*.48,-125,l,4);
            c.lineTo(l*.7,-23);c.lineTo(l*.65,-36);c.lineTo(l*.64,-22);c.lineTo(l*.51,-24);
            c.lineTo(l*.44,-44);c.lineTo(l*.44,-20);c.lineTo(l*.24,-12);c.lineTo(l*.19,-26);
            c.lineTo(l*.17,-7);c.closePath();c.fill();
        }
        c.restore();
    }
    palm(w*.047,468,1.08);palm(w*.96,380,.85);palm(w*.47,698,.69);
    poly('#151128',0,958,w,836,w,1000,0,1000);
    c.save();c.translate(w*.28,348);c.scale(Math.min(w/1650,1),Math.min(w/1650,1));c.rotate(-.16);
    for(let i=0;i<82;i++){
        const a=rng()*PI*2,r=270+rng()*119,x=cos(a)*r,y=sin(a)*r*.77;
        circle(x,y,rng()**4*16+1,i%3?'#1a1025':'#e31136');
        if(i%5===0)poly('#181027',x,y,x*.6,y*.6-23,x*.5,y*.5+21);
    }
    poly('#171225',-439,-76,335,-151,270,-97,463,-110,300,-40,366,4,258,37,353,98,-371,143,-276,75,-415,87,-242,6);
    c.restore();
}
cover();
function show(){
    $('title').hidden=mode!=='title';
    $('hud').hidden=mode!=='play';
    $('overlay').hidden=mode!=='paused'&&!help;
    $('guide').hidden=!help;$('pausePanel').hidden=help||mode!=='paused';
}
function resetInput(){
    pressed.clear();joystick=look=gripPointer=shootPointer=null;
    stick.x=stick.z=0;$('stick').firstElementChild.style.transform='';
    sim.pull=null;
}
function pauseGame(){
    if(mode!=='play')return;
    cancelAnimationFrame(frameId);resetInput();mode='paused';save();show();
}
function resume(){
    if(mode==='play')return;
    wake();mode='play';last=performance.now();show();frameId=requestAnimationFrame(frame);
}
function gameBack(){
    if(help){help=false;show();}
    else if(mode==='play')pauseGame();
    else if(mode==='paused')resume();
    else return false;
    return true;
}
window.addEventListener('blur',pauseGame);
document.addEventListener('visibilitychange',()=>{if(document.hidden)pauseGame();});
window.addEventListener('resize',()=>{cover();if(view)view.resize();});
for(const btn of all('.police'))btn.onclick=()=>{sim.policeOn(!sim.police);save();wake();play('pick');};
for(const btn of all('.sound'))btn.onclick=()=>{sound=!sound;save();wake();play('pick');};
for(const btn of all('.help'))btn.onclick=()=>{help=true;show();};
$('closeHelp').onclick=()=>{help=false;show();};
$('pauseBtn').onclick=pauseGame;$('resume').onclick=resume;
$('exit').onclick=()=>{mode='title';show();};
$('begin').onclick=async()=>{
    wake();play('pick');$('loading').hidden=false;
    await document.fonts.ready;
    requestAnimationFrame(()=>requestAnimationFrame(()=>{
        try{
            if(!view)view=new Renderer($('world'),sim);
            $('loading').hidden=true;
            sim.note('Links laufen · Rechts umsehen · Ziehen halten',4.5);
            resume();
        }catch(e){
            console.error(e);
            $('loading').textContent='3D konnte nicht starten. Aktualisiere Android System WebView und prüfe WebGL.';
        }
    }));
};
function moveStick(e){
    const r=$('stick').getBoundingClientRect();
    const x=(e.clientX-r.left)/r.width-.5,z=.5-(e.clientY-r.top)/r.height;
    const m=Math.max(.31,Math.hypot(x,z));stick.x=x/m;stick.z=z/m;
    $('stick').firstElementChild.style.transform='translate('+stick.x*7+'vh,'+-stick.z*7+'vh)';
}
const pointer=e=>({id:e.pointerId,x:e.clientX,y:e.clientY});
document.addEventListener('pointerdown',e=>{
    if(mode!=='play')return;
    const button=e.target.closest('button');
    if(button&&!button.dataset.act)return;
    e.target.setPointerCapture(e.pointerId);
    if(button){
        const name=button.dataset.act;
        if(name==='grip'){gripPointer=pointer(e);sim.startPull();}
        else{if(name==='shot')shootPointer=e.pointerId;sim.act(name);}
    }else if(e.target.closest('#stick')){joystick=e.pointerId;moveStick(e);}
    else if(!look){look={...pointer(e),drag:0};}
});
document.addEventListener('pointermove',e=>{
    if(mode!=='play')return;
    if(e.pointerId===joystick)moveStick(e);
    else if(gripPointer?.id===e.pointerId){
        sim.select((e.clientX-gripPointer.x)/(innerHeight*.09),(e.clientY-gripPointer.y)/(innerHeight*.09));
    }else if(look?.id===e.pointerId){
        const dx=e.clientX-look.x,dy=e.clientY-look.y;
        look.drag+=Math.hypot(dx,dy);if(look.drag>10)sim.locked=null;
        sim.yaw-=dx*3.1/innerHeight;sim.pitch=clamp(sim.pitch-dy*1.6/innerHeight,-.13,.77);
        look.x=e.clientX;look.y=e.clientY;
    }
});
function pointerUp(e){
    if(look?.id===e.pointerId){
        if(look.drag<9&&view&&e.type!=='pointercancel'){
            const h=sim.hero;
            let best=innerHeight*.14,selected;
            for(const p of sim.people){
                if(p.down||dist(p,h)>50||!sim.city.clear(h,p))continue;
                const f=view.project(p,1.25);
                if(!f)continue;
                const d=Math.hypot(f.x-e.clientX,f.y-e.clientY);
                if(d<best){best=d;selected=p;}
            }
            if(selected){sim.locked=selected;sim.yaw=dir(h,selected);}
        }
        look=null;
    }
    if(joystick===e.pointerId){
        joystick=null;stick.x=stick.z=0;$('stick').firstElementChild.style.transform='';
    }
    if(gripPointer?.id===e.pointerId){gripPointer=null;sim.release();}
    if(shootPointer===e.pointerId)shootPointer=null;
}
document.addEventListener('pointerup',pointerUp);
document.addEventListener('pointercancel',pointerUp);
document.addEventListener('contextmenu',e=>e.preventDefault());
const actionKeys={Space:'fly',ShiftLeft:'dash',KeyE:'pulse',KeyQ:'switch',KeyF:'shot'};
document.addEventListener('keydown',e=>{
    if(e.repeat)return;
    if(e.code==='Escape'){gameBack();return;}
    if(mode!=='play')return;
    e.preventDefault();pressed.add(e.code);
    if(e.code==='KeyR')sim.startPull();
    else if(actionKeys[e.code])sim.act(actionKeys[e.code]);
});
document.addEventListener('keyup',e=>{
    pressed.delete(e.code);if(e.code==='KeyR')sim.release();
});
const radar=$('radar').getContext('2d');
function map(){
    const c=radar,h=sim.hero,k=h.fly?.59:2.1;
    c.fillStyle='#37344e';c.fillRect(0,0,220,220);
    c.save();c.translate(110,110);c.rotate(-sim.yaw);c.scale(k,k);c.translate(-h.x,-h.z);
    c.fillStyle='#3398ab';c.fillRect(-500,-500,1000,1000);
    c.fillStyle='#ffbd78';c.fillRect(-180,-180,360,360);
    c.fillStyle='#38364b';c.fillRect(-150,-150,300,300);
    for(const p of sim.city.blocks){
        c.fillStyle=p.type==='park'?'#65ae87':'#817892';c.fillRect(p.x-18,p.z-18,36,36);
    }
    const dot=(o,r,col)=>{c.fillStyle=col;c.beginPath();c.arc(o.x,o.z,r/k,0,PI*2);c.fill();};
    for(const p of sim.people)if(!p.down&&dist(h,p)<100/k)dot(p,p.cop?6:2.1,p.cop?'#28cfff':'#fff9e3');
    sim.city.cores.forEach((v,i)=>{if(!sim.collected.has(i))dot(v,5,'#ffda35');});
    c.restore();c.beginPath();c.moveTo(110,94);c.lineTo(122,124);c.lineTo(110,119);c.lineTo(98,124);c.closePath();
    c.fillStyle='#ff2441';c.strokeStyle='#fff';c.lineWidth=3;c.fill();c.stroke();
}
const bubbles=Array.from({length:3},()=>{
    const el=document.createElement('div');el.className='bubble';$('bubbles').append(el);return el;
});
function hud(){
    const h=sim.hero;
    if(savedCount!==sim.collected.size)save();
    $('health').querySelector('i').style.transform='scaleX('+h.hp/100+')';
    $('health').querySelector('b').textContent=Math.ceil(h.hp);
    $('progress').querySelector('span').textContent=sim.collected.size+' / '+sim.city.cores.length;
    $('area').textContent=district(h.x,h.z);
    $('damage').style.opacity=sim.red*2;
    $('wanted').textContent=sim.police?'★'.repeat(Math.ceil(sim.heat/10)):'';
    buttons.shot.querySelector('span').textContent=sim.weapon?'Gravi':'Blitz';
    buttons.fly.classList.toggle('on',h.fly);buttons.fly.querySelector('span').textContent=h.fly?'Landen':'Flug';
    for(const k in sim.cool)buttons[k].classList.toggle('busy',sim.cool[k]>.05);
    const pool=sim.people.filter(p=>p.talk>0&&!p.down&&dist(p,h)<17&&sim.city.clear(h,p))
        .sort((a,b)=>dist(h,a)-dist(h,b));
    let count=0;const shown=[];
    if(h.y<4)for(const p of pool){
        const f=view.project(p,2.52);
        if(!f||f.y<innerHeight*.16||shown.some(v=>Math.abs(v.x-f.x)<innerHeight*.33&&Math.abs(v.y-f.y)<innerHeight*.1))continue;
        const el=bubbles[count++];el.hidden=false;el.textContent=p.phrase;
        el.classList.toggle('alert',p.mood!=='calm');
        el.style.left=clamp(f.x,innerHeight*.16,innerWidth-innerHeight*.16)+'px';el.style.top=f.y+'px';
        shown.push(f);if(count===bubbles.length)break;
    }
    for(;count<bubbles.length;count++)bubbles[count].hidden=true;
    const p=sim.pull?.p||sim.target(),f=p&&view.project(p,1.21);
    $('focus').hidden=!f||h.y>4;
    if(f){$('focus').style.left=f.x+'px';$('focus').style.top=f.y+'px';}
    $('message').hidden=sim.hintFor<=0&&!sim.pull;
    $('message').textContent=sim.pull?limbs[sim.pull.limb]+' · Wischen & loslassen':sim.hint;
    map();
}
let slow=0,frameId=0;
function frame(now){
    if(mode!=='play')return;
    const elapsed=(now-last)/1000,dt=clamp(elapsed,.001,.1);last=now;
    const key=k=>pressed.has(k)?1:0;
    sim.yaw+=(key('ArrowRight')-key('ArrowLeft'))*2.7*dt;
    const input={x:stick.x+key('KeyD')-key('KeyA'),z:stick.z+key('KeyW')-key('KeyS')};
    if(shootPointer!==null||key('KeyF'))sim.act('shot');
    const n=Math.ceil(dt*45);
    for(let j=0;j<n;j++)sim.tick(dt/n,input);
    view.render(sim);hud();
    if(elapsed>.044)slow++;else slow=Math.max(0,slow-1);
    if(slow>=20&&view.ratio===1){
        view.ratio=.78;view.gl.shadowMap.enabled=false;view.resize();
    }
    frameId=requestAnimationFrame(frame);
}
