'use strict';

const $=id=>document.getElementById(id);
const saveKey='landwind.tour.v1';
let saved;
try{saved=window.Landwind?window.Landwind.readTour():localStorage.getItem(saveKey);}catch(e){}
const state=Ride.restore(saved);
const music=$('music');
music.volume=.59;
let mode='loading',land,previous='home',cruise=false;
let brakeTime=0,simTime=0,elapsed=0,lastTime=0,lastUI=0,lastSave=0;
let bellContext,toastEnd=0,helpEnd=0,helpDone=state.km>.04;
let slowFrames=0,fastFrames=0,scale=1;
const pointers=new Map(),keys=new Set();
const icon=name=>'<svg><use href="#i-'+name+'"/></svg>';
const localNumber=(n,d=2)=>n.toFixed(d).replace('.',',');
const distance=n=>n<1?Math.round(n*1000)+' m':localNumber(n)+' km';
function save(){
  try{
    const json=JSON.stringify(state);
    if(window.Landwind)window.Landwind.writeTour(json);
    else localStorage.setItem(saveKey,json);
  }catch(e){}
  lastSave=elapsed;
}
function cash(){
  document.querySelectorAll('.cash').forEach(el=>el.textContent=state.coins);
}
function ring(){
  try{
    if(!bellContext)bellContext=new AudioContext();
    const ctx=bellContext;
    ctx.resume();
    for(const [freq,level,offset] of [[1210,.12,0],[2420,.045,0],[3140,.04,.01],[1506,.08,.105],[3012,.03,.105]]){
      const o=ctx.createOscillator(),v=ctx.createGain(),start=ctx.currentTime+offset;
      o.frequency.value=freq;v.gain.setValueAtTime(0,start);
      v.gain.linearRampToValueAtTime(level,start+.009);
      v.gain.exponentialRampToValueAtTime(.0001,start+1.35);
      o.connect(v);v.connect(ctx.destination);o.start(start);o.stop(start+1.4);
    }
  }catch(e){}
}
function sound(){
  $('homeMusic').innerHTML=icon(state.music?'song':'off');
  if(state.music&&!document.hidden)music.play().catch(()=>{});
  else music.pause();
}
function notify(text){
  $('toast').textContent=text;
  $('toast').hidden=false;toastEnd=elapsed+3.45;
}
function complete(amount){
  notify('Etappe '+(state.quest-1)+' geschafft!   +'+amount+' Münzen');
  cash();save();if(state.music)ring();
}
function hud(){
  const target=Ride.goal(state.quest);
  $('stage').textContent='Etappe '+state.quest;
  $('meters').textContent=target<1?
    Math.floor(state.progress*1000)+' / '+distance(target):
    localNumber(state.progress)+' / '+distance(target);
  $('progress').style.transform='scaleX('+Ride.clamp(state.progress/target,0,1)+')';
  $('speed').firstChild.textContent=Math.round(state.speed*3.6);
  const v=Ride.village(Math.round(state.x/Ride.SIZE),Math.round(state.z/Ride.SIZE));
  const inside=v.exists&&Math.hypot(state.x-v.x,state.z-v.z)<72;
  $('place').lastElementChild.textContent=inside?v.name:'Freies Land';
  $('toast').hidden=elapsed>=toastEnd;
  $('coach').hidden=helpDone||elapsed>helpEnd;
  if(!$('coach').hidden){
    $('coach').textContent=state.km<.004?'Zum Treten die gelbe Taste gedrückt halten':
      '„Tempo“ hält die Fahrt. Bremsen schaltet es aus.';
  }
  if(state.km>.04)helpDone=true;
}
function release(){
  pointers.clear();keys.clear();brakeTime=0;
  document.querySelectorAll('.held').forEach(el=>el.classList.remove('held'));
}
function setCruise(on){
  cruise=on;$('auto').classList.toggle('on',on);
  $('auto').setAttribute('aria-pressed',String(on));
}
function pauseInfo(){
  $('total').textContent=localNumber(state.km)+' km';
  $('bikeName').textContent=Ride.bikes[state.bike].name;
  $('next').textContent='Noch '+distance(Ride.goal(state.quest)-state.progress)+' bis zu deiner Belohnung von '+Ride.reward(state.quest)+' Münzen.';
  for(const [id,key] of [['musicBtn','music'],['steerBtn','assist'],['qualityBtn','shadows']]){
    $(id).classList.toggle('on',state[key]);
    $(id).setAttribute('aria-pressed',String(state[key]));
  }
}
function screen(name){
  release();
  if(name!=='hud'){setCruise(false);state.speed=0;state.turn=0;}
  if(name==='garage')previous=mode;
  mode=name;
  for(const id of ['loading','home','hud','garage','break'])$(id).hidden=id!==name;
  if(name==='home'){
    $('start').firstChild.textContent=state.km>.01?'Weiterfahren':'Losfahren';
    $('subtitle').textContent=state.km>.01?localNumber(state.km)+' km  ·  '+Ride.bikes[state.bike].name:'Eine Radtour ins Grüne';
    $('homeMusic').innerHTML=icon(state.music?'song':'off');
  }
  if(name==='break')pauseInfo();
  if(name==='garage')buildShop();
  if(name==='hud'){
    helpEnd=elapsed+10;cash();hud();sound();
  }
  save();
  lastTime=performance.now();
  needsFrame=true;
}
function bicycle(i){
  const c=Ride.bikes[i].color, high=i===1||i===2, racing=i===3;
  const wheels=[33,127].map(x=>{
    let spokes='';
    for(let n=0;n<8;n++){
      const a=n*Math.PI/8,dx=26*Math.cos(a),dy=26*Math.sin(a);
      spokes+='<path d="M'+(x-dx)+' '+(54-dy)+'l'+dx*2+' '+dy*2+'"/>';
    }
    return '<g stroke="#a9b5ad" stroke-width=".8">'+spokes+'</g><circle cx="'+x+'" cy="54" r="26" stroke-width="'+[4,4.5,6,3][i]+'"/><circle cx="'+x+'" cy="54" r="23" stroke="#ad9880" stroke-width="1"/>';
  }).join('');
  return '<svg class="art" viewBox="0 0 160 90" style="stroke:#233d36;stroke-width:3">'+wheels+
    '<path d="M33 54L62 27 75 55H33M75 55L111 26 127 54M62 27L'+(i===0?'70 46 108 30':'109 22')+'M75 55L55 13" stroke="'+c+'" stroke-width="'+(high?5:3.7)+'"/>'+
    '<path d="M48 13h16M111 26L'+(racing?'108 14h12q11 6 0 10':'103 9h12')+'" stroke="#694638" stroke-width="4"/><circle cx="75" cy="55" r="7" stroke-width="2"/><path d="M75 55l7 11h6" stroke-width="2"/>'+
    (i===0?'<path d="M12 21H47L34 53M18 22L33 53" stroke-width="2"/>':'')+'</svg>';
}
function buildShop(){
  cash();
  $('shopHint').textContent='Etappe '+state.quest+'  ·  Fahre '+distance(Ride.goal(state.quest))+' für '+Ride.reward(state.quest)+' Münzen.';
  $('bikes').innerHTML=Ride.bikes.map((b,i)=>{
    const selected=i===state.bike,owned=state.owned.includes(i);
    const label=selected?icon('check')+'Aktiv':owned?'Auswählen':'<i class="coin"></i>'+b.price;
    return '<article class="bike '+(selected?'selected':'')+'"><strong>'+b.name+'</strong>'+bicycle(i)+
      '<b>'+b.speed+' km/h</b><small>'+b.desc+'</small><button data-index="'+i+'" '+
      (selected||(!owned&&b.price>state.coins)?'disabled':'')+'>'+label+'</button></article>';
  }).join('');
  document.querySelectorAll('[data-index]').forEach(button=>button.onclick=()=>{
    if(Ride.select(state,Number(button.dataset.index))){buildShop();save();if(state.music)ring();}
  });
}
function goBack(){
  if(mode==='garage')screen(previous);
  else if(mode==='break')screen('hud');
  else if(mode==='hud')screen('break');
  else if(mode==='home'&&window.Landwind)window.Landwind.closeGame();
}
function suspendRide(){
  if(mode==='hud')screen('break');
  release();music.pause();save();
}
function rescue(){
  const r=Ride.road(state.x,state.z);
  if(Math.abs(r.dx)<Math.abs(r.dz)){
    state.x-=r.dx;
    const sign=Math.cos(state.heading)>=0?1:-1;
    state.heading=Math.atan2(Ride.track(state.z-sign)-Ride.track(state.z),sign);
  }else{
    state.z-=r.dz;
    const sign=Math.sin(state.heading)>=0?1:-1;
    state.heading=Math.atan2(sign,Ride.lane(state.x)-Ride.lane(state.x+sign));
  }
  screen('hud');
}
$('rescue').onclick=rescue;
$('start').onclick=() => screen('hud');
$('homeShop').onclick=$('shop').onclick=()=>screen('garage');
$('closeShop').onclick=$('resume').onclick=$('continue').onclick=goBack;
$('pause').onclick=()=>screen('break');
$('backHome').onclick=()=>screen('home');
$('auto').onclick=()=>{setCruise(!cruise);helpDone=true;notify(cruise?'Tempomat an':'Tempomat aus');};
$('bell').onclick=ring;
$('homeMusic').onclick=$('musicBtn').onclick=()=>{state.music=!state.music;sound();pauseInfo();save();};
$('steerBtn').onclick=()=>{state.assist=!state.assist;pauseInfo();save();};
$('qualityBtn').onclick=()=>{
  state.shadows=!state.shadows;
  if(!state.shadows)scale=Math.min(.8,scale);
  land.resize(scale);pauseInfo();save();
};
const keyMap={ArrowUp:'drive',KeyW:'drive',ArrowDown:'brake',KeyS:'brake',
  ArrowLeft:'left',KeyA:'left',ArrowRight:'right',KeyD:'right'};
function down(name){return Array.from(pointers.values()).includes(name)||Array.from(keys).some(k=>keyMap[k]===name);}
for(const id of ['drive','brake','left','right']){
  const btn=$(id);
  btn.onpointerdown=e=>{
    e.preventDefault();
    btn.setPointerCapture(e.pointerId);
    pointers.set(e.pointerId,id);
    btn.classList.add('held');
    if(id==='brake')setCruise(false);
  };
  btn.onlostpointercapture=btn.onpointerup=btn.onpointercancel=e=>{
    pointers.delete(e.pointerId);
    if(!down(id))btn.classList.remove('held');
  };
}
window.addEventListener('keydown',e=>{
  if(e.code==='Escape'&&!e.repeat)goBack();
  if(mode!=='hud')return;
  if(keyMap[e.code]){
    keys.add(e.code);e.preventDefault();
    if(keyMap[e.code]==='brake')setCruise(false);
  }
  if(e.code==='KeyC'&&!e.repeat)$('auto').click();
  if(e.code==='KeyB'&&!e.repeat)ring();
});
window.addEventListener('keyup',e=>keys.delete(e.code));
window.addEventListener('blur',release);
window.addEventListener('pagehide',suspendRide);
document.addEventListener('visibilitychange',()=>{if(document.hidden)suspendRide();});
window.addEventListener('contextmenu',e=>e.preventDefault());

let needsFrame=true;
function simulate(dt){
  const brake=down('brake');
  brakeTime=brake&&state.speed<.01?brakeTime+dt:0;
  if(brake&&cruise)setCruise(false);
  const inputs={drive:cruise||down('drive'),brake,reverse:brakeTime>.56,steer:+down('right')-down('left')};
  while(dt>.000001){
    const part=Math.min(dt,1/60);
    Ride.step(state,inputs,part,land.blocked,complete);
    dt-=part;
  }
}
function tick(now){
  const delta=Math.max(0,(now-lastTime)/1000);
  lastTime=now;
  const dt=Math.min(.1,delta);
  const riding=mode==='hud';
  if(!document.hidden && (riding||needsFrame)){
    if(riding){
      simTime+=dt;elapsed+=dt;
      simulate(dt);
      if(elapsed-lastUI>.075){hud();lastUI=elapsed;}
      if(elapsed-lastSave>3)save();
      // Match the pixel budget to the device without altering the physics clock.
      slowFrames=delta>.042?slowFrames+1:Math.max(0,slowFrames-1);
      fastFrames=delta<.021?fastFrames+1:0;
      if(slowFrames>30 && scale>.64){scale=Math.max(.62,scale-.13);land.resize(scale);slowFrames=0;}
      if(fastFrames>240 && scale<1 && state.shadows){scale=Math.min(1,scale+.1);land.resize(scale);fastFrames=0;}
    }
    land.render(simTime,dt,riding||mode==='break');
    needsFrame=false;
  }
  requestAnimationFrame(tick);
}
window.addEventListener('resize',()=>{needsFrame=true;});
function loadError(){
  $('loading').hidden=false;
  $('loading').lastElementChild.textContent='Die 3D-Grafik konnte nicht geladen werden. Bitte aktualisiere Android System WebView und starte Landwind neu.';
}
try{
  land=makeLandscape($('view'),state);
  $('view').addEventListener('webglcontextrestored',()=>location.reload());
  window.addEventListener('load',()=>{
    try{
      land.render(0,.1,false);
      screen('home');
      needsFrame=false;
      requestAnimationFrame(tick);
    }catch(error){console.error(error);loadError();}
  });
}catch(error){console.error(error);loadError();}
