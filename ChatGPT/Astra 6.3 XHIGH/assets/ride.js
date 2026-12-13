'use strict';
// World coordinates and distances are in metres. Heading 0 points towards -Z.
const Ride = (() => {
  const TAU = Math.PI * 2, SIZE = 160;
  const bikes = [
    {name:'Stadtrad', price:0, speed:24, accel:2.55, trail:.64, color:'#388b80', desc:'Aufrecht und gemütlich'},
    {name:'Landstreicher', price:55, speed:30, accel:3.1, trail:.81, color:'#d6843e', desc:'Schnell auf Schotter'},
    {name:'Gipfelwind', price:145, speed:34, accel:3.65, trail:.98, color:'#6f80bd', desc:'Volles Tempo auf Wiesen'},
    {name:'Abendrot', price:280, speed:44, accel:4.2, trail:.7, color:'#c64e48', desc:'Für lange Straßenetappen'}
  ];
  const clamp=(v,lo,hi)=>Math.min(hi,Math.max(lo,v));
  const norm=a=>Math.atan2(Math.sin(a),Math.cos(a));
  function random(x,z,s=1){
    let h=Math.imul(x,1597334677)^Math.imul(z,3812015801)^Math.imul(s,1274126177);
    return ()=>{
      h=(h+0x6d2b79f5)|0;
      let t=Math.imul(h^h>>>15,1|h);
      t^=t+Math.imul(t^t>>>7,61|t);
      return ((t^t>>>14)>>>0)/4294967296;
    };
  }
  function track(z){ return 9*Math.sin(z*.031)+4.8*Math.sin(z*.066); }
  function lane(x){ return 8*Math.sin(x*.036)-5*Math.sin(x*.055); }
  function height(x,z){
    return 1.65*Math.sin(x*.023+z*.017)+1.15*Math.sin(z*.034-x*.013)
      +.45*Math.sin(x*.074+z*.036)+.32*Math.cos(z*.081-x*.048);
  }
  function road(x,z){
    const u=x-track(z), v=z-lane(x);
    return {dx:u-SIZE*Math.round(u/SIZE), dz:v-SIZE*Math.round(v/SIZE)};
  }
  function village(i,j){
    const rng=random(i,j,47);
    const exists=(i===0&&j===0)||rng()<.58;
    let x=i*SIZE,z=j*SIZE;
    for(let n=0;n<6;n++){ x=i*SIZE+track(z); z=j*SIZE+lane(x); }
    const a=['Linden','Falken','Apfel','Wiesen','Berg','Korn','Wald','Buchen','Hirsch','Mühlen','Eichen','Birken'];
    const b=['au','feld','hain','tal','dorf','bach','ruh','garten','berg','ried'];
    const name= !i&&!j?'Lindenau':a[Math.floor(rng()*a.length)]+b[Math.floor(rng()*b.length)];
    return {exists,name,x,z};
  }
  const spawn=68;
  function fresh(){return {
    x:track(spawn),z:spawn,heading:.32,speed:0,turn:0,km:0,progress:0,quest:1,
    coins:0,bike:0,owned:[0],music:true,shadows:true,assist:true
  };}
  function restore(json){
    const state=fresh();
    if(!json) return state;
    try{
      const data=JSON.parse(json);
      for(const k of Object.keys(state)){
        if(typeof data[k]==='boolean' && typeof state[k]==='boolean') state[k]=data[k];
        if(typeof state[k]==='number' && Number.isFinite(data[k])) state[k]=data[k];
      }
      state.owned=bikes.map((_,i)=>i).filter(i=>!i || Array.isArray(data.owned)&&data.owned.includes(i));
      if(!state.owned.includes(state.bike)) state.bike=0;
      state.quest=clamp(Math.floor(state.quest),1,1000);
      state.turn=state.speed=0;
    } catch(e){ return fresh(); }
    return state;
  }
  const goal=q=>.4*1.25**(q-1);
  const reward=q=>30+5*q;
  function advance(s,metres,notify){
    s.km+=metres/1000;
    s.progress+=metres/1000;
    while(s.progress+1e-12>=goal(s.quest)){
      s.progress=Math.max(0,s.progress-goal(s.quest));
      const payout=reward(s.quest);
      s.coins+=payout;
      s.quest++;
      notify(payout);
    }
  }
  function select(s,i){
    if(!bikes[i]) return false;
    if(!s.owned.includes(i)){
      if(s.coins<bikes[i].price) return false;
      s.coins-=bikes[i].price;
      s.owned.push(i);
    }
    s.bike=i;
    return true;
  }
  // Follow the closer road tangent only when already aligned. Steering overrides it.
  function assistAngle(s,r){
    const north=Math.abs(Math.cos(s.heading))>.707;
    const sign=north?Math.sign(Math.cos(s.heading)):Math.sign(Math.sin(s.heading));
    const gap=north?r.dx:r.dz;
    if(Math.abs(gap)>3.1) return 0;
    const ahead=sign*(4+s.speed*.45);
    const target=north?Math.atan2(track(s.z-ahead)-track(s.z)-gap,ahead):
      Math.atan2(ahead,gap+lane(s.x)-lane(s.x+ahead));
    const delta=norm(target-s.heading);
    return Math.abs(delta)<.77?clamp(delta*2.7,-.85,.85):0;
  }
  function step(s,input,dt,blocked,notify){
    const bike=bikes[s.bike], r=road(s.x,s.z);
    const open=clamp((Math.min(Math.abs(r.dx),Math.abs(r.dz))-2.3)*.65,0,1);
    const limit=bike.speed/3.6*(1-open*(1-bike.trail));
    if(input.brake) s.speed=Math.max(input.reverse?-1.65:0,s.speed-dt*6.4);
    else if(input.drive) s.speed+=clamp(limit-s.speed,-3.3*dt,bike.accel*dt);
    else s.speed-=clamp(s.speed,-1.7*dt,dt*(.49+.12*Math.abs(s.speed)+open*1.4));
    s.turn+=(input.steer-s.turn)*(1-Math.exp(-dt*9));
    const steer=s.turn*(1.72-Math.min(1,Math.abs(s.speed)/12)*.77);
    const auto=s.assist && s.speed>.7 && Math.abs(s.turn)<.04 && !input.steer?assistAngle(s,r):0;
    s.heading=norm(s.heading+dt*(steer+auto));
    const dx=Math.sin(s.heading)*s.speed*dt, dz=-Math.cos(s.heading)*s.speed*dt;
    const x=s.x+dx,z=s.z+dz;
    if(!blocked(x,z)){s.x=x;s.z=z;advance(s,Math.hypot(dx,dz),notify);}
    else s.speed=0;
  }
  return {fresh,restore,step,advance,select,bikes,goal,reward,clamp,norm,random,track,lane,road,height,village,SIZE,TAU};
})();
if(typeof module!=='undefined') module.exports=Ride;
