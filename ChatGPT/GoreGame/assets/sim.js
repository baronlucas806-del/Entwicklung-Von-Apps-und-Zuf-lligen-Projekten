"use strict";
// World units are metres. Forward at yaw zero is -Z.
const PI=Math.PI, sin=Math.sin, cos=Math.cos, clamp=(a,b,c)=>Math.min(c,Math.max(b,a));
const dist=(a,b)=>Math.hypot(a.x-b.x,a.z-b.z);
const wrap=a=>Math.atan2(sin(a),cos(a));
const dir=(a,b)=>Math.atan2(b.x-a.x,a.z-b.z);
function randomStream(seed) {
    return ()=>((seed=Math.imul(seed,1664525)+1013904223>>>0)/4294967296);
}
const limbs=['Arm links','Arm rechts','Bein links','Bein rechts','Kopf'];
const lines={
    calm:['Bin gleich da!','Erst mal Kaffee.','Was für ein Tag!','Endlich Feierabend.','Ab zum Strand!','Hey, alles klar?'],
    surprised:['Kannst du fliegen?!','Wow!','Was war das?','Hast du das gesehen?'],
    scared:['Weg hier!','Hilfe!','Renn!','Was geht hier ab?!','Nicht schon wieder!'],
    angry:['Lass mich los!','Hey, spinnst du?!','Finger weg!','Jetzt reicht’s!'],
    pain:['Aua!','Das tut weh!','Oh nein!','Ich brauche Hilfe!'],
    police:['Stopp! Polizei!','Bleib stehen!','Hier drüben!','Verstärkung!']
};
const weapons=['Plasmablitz','Graviwerfer'];
function district(x,z) {
    if(Math.max(Math.abs(x),Math.abs(z))>145) return 'Goldstrand';
    if(x < -55) return z < 0?'Hafen 09':'Westpark';
    if(x > 55) return z < 0?'Neon Heights':'Palmenkai';
    return z < -55?'Nordring':z > 55?'Südmarkt':'Sunset City';
}
class City {
    constructor(){
        const rng=randomStream(38749);
        this.blocks=[]; this.walls=[]; this.props=[]; this.cores=[];
        for(let i=-3;i<3;i++) for(let j=-3;j<3;j++){
            const x=i*48+24,z=j*48+24;
            const type=(i===-3 && j<0)?'dock':(i===-3&&j===1)?'wheel':
                ((i===0&&j===-1)||(i===-2&&j===1)||(i===2&&j===2)||((i+j+6)%5===0))?'park':'city';
            this.blocks.push({x,z,type});
            if(type==='city'){
                for(const u of [-1,1]) for(const v of [-1,1]){
                    const tower=(i>0&&j<0)||rng()<.22;
                    const h=tower?18+Math.floor(rng()*6)*3:6+Math.floor(rng()*3)*3;
                    this.walls.push({x:x+u*7.8,z:z+v*7.8,w:5.7+rng()*1.8,d:6.2+rng(),h,type});
                }
            }else if(type==='dock'){
                for(let k=-1;k<=1;k++)for(let v of [-1,1])
                    this.walls.push({x:x+k*10,z:z+v*8,w:3.6,d:1.9,h:k===0?6:3,type});
            }else if(type==='wheel') this.walls.push({x,z,w:10,d:2,h:23,type});
            for(const sign of [-1,1]){
                this.props.push({x:x+16*sign,z:z-9*sign,w:.28,d:.28,h:4.7});
                if(type==='park'||type==='wheel')for(const v of [-1,1]){
                    this.props.push({x:x+sign*11,z:z+v*10,w:.3,d:.3,h:4},
                        {x:x+sign*5,z:z+v*12,w:.3,d:.3,h:4});
                }
            }
            if(type==='park')this.props.push({x,z,w:2.9,d:2.9,h:2.9});
            if((i+j)%2===0) this.cores.push({x:x-17,z:z+17});
        }
        this.solid=this.walls.concat(this.props);
    }
    floor(x,z,r=.3){
        let y=0;
        for(const b of this.solid) if(Math.abs(x-b.x)<b.w+r&&Math.abs(z-b.z)<b.d+r) y=Math.max(y,b.h+.34);
        return y;
    }
    clear(a,b,y=1){
        // Clip the segment in the horizontal plane against building footprints.
        for(const w of this.walls){
            if(w.h<y) continue;
            const dx=b.x-a.x||1e-8,dz=b.z-a.z||1e-8;
            const x0=(w.x-w.w-a.x)/dx,x1=(w.x+w.w-a.x)/dx;
            const z0=(w.z-w.d-a.z)/dz,z1=(w.z+w.d-a.z)/dz;
            if(Math.max(Math.min(x0,x1),Math.min(z0,z1),0)<Math.min(Math.max(x0,x1),Math.max(z0,z1),1))return false;
        }
        return true;
    }
    move(o,dx,dz){
        const steps=Math.max(1,Math.ceil(Math.hypot(dx,dz)/.36));
        let blocked=false;
        for(let n=0;n<steps;n++){
            let x=clamp(o.x+dx/steps,-177,177),z=clamp(o.z+dz/steps,-177,177);
            if(this.floor(x,o.z,.46)<=o.y+.01)o.x=x;else blocked=true;
            if(this.floor(o.x,z,.46)<=o.y+.01)o.z=z;else blocked=true;
            if(Math.abs(z)===177||Math.abs(x)===177)blocked=true;
        }
        return blocked;
    }
}
class Simulation {
    constructor(save={},play=()=>{}){
        this.city=new City(); this.random=randomStream(809); this.play=play;
        this.police=save.police!==false; this.collected=new Set(save.cores||[]);
        this.people=[]; this.fx=[]; this.bits=[]; this.stains=[];
        this.clock=0; this.heat=0; this.spawnIn=0; this.hint=''; this.hintFor=0;
        this.weapon=0; this.yaw=0; this.pitch=.2; this.shake=0; this.red=0;
        this.hero={x:0,z:10,y:0,yaw:0,walk:0,speed:0,hp:100,fly:false};
        this.cool={dash:0,pulse:0,shot:0,grip:0};
        this.nextID=0; this.pull=null; this.locked=null;
        this.traffic=Array.from({length:16},(_,i)=>({id:i,along:i%4<2,
            lane:(i%7-3)*48+(i%2?1:-1)*2.36,position:i*63%298-149,sign:i%2?1:-1}));
        for(const [x,z] of [[1.65,4],[-3.3,1],[-5.7,-2],[6.5,8],[.8,-9],[-6.3,14],[7.5,-13]]){
            this.add(x,z);
        }
        this.people[0].yaw=3.36; this.say(this.people[0],'calm');
        for(let i=0;i<130;i++) this.populate();
    }
    state(){return {police:this.police,cores:[...this.collected]};}
    note(s,t=2){this.hint=s; this.hintFor=t;}
    add(x,z,cop=false){
        const id=this.nextID++;
        const p={id,x,z,y:0,yaw:this.random()*6.28,walk:0,speed:0,cop,life:cop?3:2,
            missing:0,down:0,panic:0,anger:this.random()<.3,retarget:1+3*this.random(),
            talk:0,mood:'calm',vx:0,vz:0,attack:1.6,rest:0,phrase:'',flash:0};
        this.people.push(p);
        if(cop)this.say(p,'police');
        return p;
    }
    populate(close=false){
        const h=this.hero;
        for(let k=0;k<12;k++){
            let a=this.random()*PI*2, r=21+this.random()*25;
            let x=close?h.x+r*sin(a):this.random()*336-168,z=close?h.z+r*cos(a):this.random()*336-168;
            if(this.random()<.5)x=Math.round(x/48)*48+(this.random()<.5?6:-6);
            else z=Math.round(z/48)*48+(this.random()<.5?6:-6);
            if(Math.max(Math.abs(x),Math.abs(z))<176&&!this.city.floor(x,z,1)&&Math.hypot(x-h.x,z-h.z)>14){
                this.add(x,z);break;
            }
        }
    }
    say(p,mood){
        if(p.down)return;
        p.mood=mood;p.phrase=lines[mood][Math.floor(this.random()*lines[mood].length)];p.talk=2.2;
    }
    policeOn(on){
        this.police=on;
        if(!on){
            this.heat=0;
            if(this.pull?.p.cop)this.pull=null;
            if(this.locked?.cop)this.locked=null;
            this.people=this.people.filter(p=>!p.cop);
            this.fx=this.fx.filter(f=>f.type!=='stun');
        }
    }
    alarm(p,amount=1){
        if(this.police){this.heat=Math.min(30,this.heat+amount*6);this.spawnIn=Math.min(this.spawnIn,1);}
        let talk=0;
        for(const q of this.people){
            if(q===p||q.down||q.cop||dist(q,p)>15)continue;
            if(!q.panic&&talk++<2)this.say(q,'scared');
            q.panic=4+this.random()*4;
        }
    }
    spawnPatrol(){
        const h=this.hero;
        for(let i=0;i<24;i++){
            const a=this.yaw+this.random()*3-1.5,r=12+this.random()*7;
            const x=h.x+sin(a)*r,z=h.z-cos(a)*r;
            if(!this.city.floor(x,z,1)&&Math.max(Math.abs(x),Math.abs(z))<176&&this.city.clear(h,{x,z})){
                this.add(x,z,true); this.play('siren');return;
            }
        }
    }
    target(range=19,angle=.78){
        const h=this.hero;
        let best=null,score=Infinity;
        for(const p of this.people){
            if(p.down||p.missing===31)continue;
            const d=dist(h,p),a=Math.abs(wrap(dir(h,p)-this.yaw));
            if(Math.hypot(d,h.y)>range||(a>angle&&d>2.2)||!this.city.clear(h,p))continue;
            if(this.locked===p)return p;
            const s=d*(.65+a)+a*4;
            if(s<score){score=s;best=p;}
        }
        return best;
    }
    effect(type,o,max,extra={}){
        this.fx.push({type,x:o.x,y:o.y||0,z:o.z,t:0,max,...extra});
    }
    particles(o,count,blood=false){
        for(let i=0;i<count;i++){
            let a=this.random()*6.28,s=this.random()*5+.8;
            this.effect(blood?'drop':'spark',o,.35+this.random()*.5,
                {vx:sin(a)*s,vz:cos(a)*s,vy:1+this.random()*5,size:.04+this.random()*.09});
        }
    }
    hurt(p,damage,push){
        if(p.down)return;
        const a=dir(this.hero,p);
        p.vx=sin(a)*push;p.vz=-cos(a)*push;p.panic=6;p.flash=.14;
        p.life-=damage;this.alarm(p);this.say(p,p.anger?'angry':'pain');
        this.particles({...p,y:1},9,true);
        if(p.life<=0)this.fall(p);
    }
    fall(p){
        p.down=.01;p.talk=0;
        this.stains.push({x:p.x,z:p.z,r:.48}); if(this.stains.length>52)this.stains.shift();
        if(this.pull?.p===p)this.pull=null;
    }
    startPull(){
        if(this.pull||this.cool.grip>0||this.hero.hp<=0)return;
        const p=this.target();
        if(!p){this.note('Schau zu einer Person in deiner Nähe.',1.4);return;}
        let limb=0;while(p.missing&(1<<limb))limb++;
        this.locked=p;
        this.pull={p,limb,t:0,release:false,dx:0,dy:0};
        this.say(p,p.anger?'angry':'scared');this.play('grip');
    }
    select(dx,dy){
        const b=this.pull;
        if(!b||b.release||Math.hypot(dx,dy)<.26)return;
        const choice=dy<-.65&&Math.abs(dx)<.38?4:(dy>.35?2:0)+(dx>0?1:0);
        if(!(b.p.missing&(1<<choice)))b.limb=choice;
        b.dx=clamp(dx,-1,1);b.dy=clamp(dy,-1,1);
    }
    release(){if(this.pull){this.pull.release=true;this.pull.t=Math.max(.02,this.pull.t);}}
    tear(b){
        const p=b.p,k=b.limb;
        p.missing|=1<<k; this.alarm(p,2);
        this.say(p,'pain');p.panic=8;p.flash=.2;
        const a=this.yaw+(k%2?1:-1)*1.3;
        const point=this.tip(b);
        this.bits.push({...point,limb:k,id:p.id,cop:p.cop,t:0,vx:sin(a)*5,vy:3,vz:-cos(a)*5});
        if(this.bits.length>45)this.bits.shift();
        this.particles(point,22,true);this.particles({...p,y:1},16,true);
        this.stains.push({x:p.x,z:p.z,r:.25});if(this.stains.length>52)this.stains.shift();
        if(k===4)this.fall(p);
        this.shake=.2;this.pull=null;this.cool.grip=.25;this.play('snap');
    }
    tip(b){
        const {p,limb:k}=b;
        const stretch=clamp(b.t/.6,0,1), side=k===4?0:(k%2?1:-1);
        const s=(side*(.4+1.3*stretch)+b.dx*.55*stretch);
        const depth=stretch*Math.min(2.4,dist(p,this.hero)*.55);
        return {x:p.x+cos(this.yaw)*s-sin(this.yaw)*depth,
            y:(k===4?1.7:k<2?1.28:.55)+(k===4?1.7:k<2?.76:.33)*stretch-b.dy*.42*stretch,
            z:p.z+sin(this.yaw)*s+cos(this.yaw)*depth};
    }
    act(name){
        const h=this.hero;
        if(h.hp<=0||this.cool[name]>0)return;
        if(name==='fly'){
            h.fly=!h.fly;this.play('fly');
            this.note(h.fly?'Flugmodus · Nochmals tippen zum Landen':'Landung',1.45);
        }else if(name==='dash'){
            this.cool.dash=1.1;this.play('dash');this.shake=.05;
            for(let i=0;i<17;i++){
                this.effect('echo',h,.18+i*.009);
                if(this.city.move(h,sin(this.yaw)*.65,-cos(this.yaw)*.65))break;
            }
        }else if(name==='pulse'){
            this.cool.pulse=3.5;this.play('wave');this.shake=.28;
            this.effect('wave',h,.6);
            for(const p of this.people)if(!p.down&&Math.hypot(dist(h,p),h.y)<12&&this.city.clear(h,p))this.hurt(p,1,29);
        }else if(name==='switch'){
            this.weapon=1-this.weapon;this.play('pick');this.note(weapons[this.weapon],1);
        }else if(name==='shot'&&!this.pull){
            const grav=this.weapon===1;
            this.cool.shot=grav?.88:.26;this.play(grav?'wave':'zap');
            const p=this.target(50,.52);
            let end=p?{x:p.x,y:1,z:p.z}:{...h,y:h.y+1.3};
            if(!p) for(let d=0;d<50;d++){
                end.x+=sin(this.yaw);end.z-=cos(this.yaw);end.y-=this.pitch*.4;
                if(this.city.floor(end.x,end.z)>end.y)break;
            }
            this.effect('bolt',h,.18,{end,grav});this.particles(end,8);this.shake=.06;
            if(grav){
                this.effect('orb',end,.46);
                for(const q of this.people)if(!q.down&&dist(q,end)<6&&this.city.clear(end,q))this.hurt(q,2,12);
            }else if(p)this.hurt(p,1,6);
        }
    }
    tickPerson(p,dt){
        const h=this.hero,d=dist(p,h);
        p.flash-=dt;p.talk-=dt;p.retarget-=dt;p.panic=Math.max(0,p.panic-dt);
        if(p.down)p.down+=dt;
        if(d>65||this.pull?.p===p){p.speed=0;return;}
        if(p.down)p.speed=0;
        else if(p.cop){
            p.yaw=dir(p,h);p.speed=d>3?5:0;p.attack-=dt;
            if(d<9&&h.y<5&&p.attack<0&&h.hp>0&&this.city.clear(p,h)){
                p.attack=1.6;h.hp=Math.max(0,h.hp-12);this.red=.3;this.shake=.12;
                this.effect('stun',p,.21,{end:{...h,y:h.y+1}});
                this.play('stun');this.say(p,'police');
                if(!h.hp){this.respawn=2.5;this.note('K. O.  ·  Zurück zum Start',2.4);this.pull=null;}
            }
        }else if(p.panic>0){
            p.yaw=dir(h,p)+.38*sin(this.clock*2+p.id);
            p.speed=3.9;
        }else{
            if(p.retarget<0){
                p.retarget=1.8+this.random()*4;p.yaw+=(this.random()-.5)*2;
                p.rest=this.random()<.26?1:0;
                if(d<13&&this.random()<.22&&p.talk<=0)this.say(p,'calm');
            }
            p.speed=p.rest?0:1.08;
            if(d<7&&h.fly&&p.talk<-4)this.say(p,'surprised');
        }
        if(p.missing&12)p.speed*=(p.missing&12)===12?.08:.46;
        p.walk+=dt*p.speed*4;
        if(this.city.move(p,(sin(p.yaw)*p.speed+p.vx)*dt,(-cos(p.yaw)*p.speed+p.vz)*dt)){
            p.yaw+=PI*.65;
            if(p.cop||p.panic)this.city.move(p,cos(p.yaw-PI*.65)*dt*p.speed,sin(p.yaw-PI*.65)*dt*p.speed);
        }
        p.vx*=Math.exp(-dt*5);p.vz*=Math.exp(-dt*5);
    }
    moveTraffic(dt){
        const h=this.hero;
        for(const car of this.traffic){
            const pos=car.position,across=car.lane;
            car.x=car.along?pos:across;car.z=car.along?across:pos;
            const ahead=car.sign*((car.along?h.x:h.z)-pos);
            const inLane=Math.abs((car.along?h.z:h.x)-across)<1.53;
            if(h.y<1.6&&inLane&&ahead>=0&&ahead<4.2)continue;
            car.position+=car.sign*dt*(6+car.id%4);
            if(Math.abs(car.position)>149)car.position=-car.sign*149;
        }
    }
    tick(dt,input){
        this.clock+=dt;this.hintFor-=dt;this.shake=Math.max(0,this.shake-dt);this.red=Math.max(0,this.red-dt);
        for(const k in this.cool)this.cool[k]=Math.max(0,this.cool[k]-dt);
        this.moveTraffic(dt);
        const h=this.hero,a=this.yaw;
        if(h.hp>0){
            let dx=input.x,dz=input.z;
            const len=Math.hypot(dx,dz);
            h.speed=Math.min(1,len)*(h.fly?22:7.8);
            if(len){dx/=len;dz/=len;}
            const vx=cos(a)*dx+sin(a)*dz,vz=sin(a)*dx-cos(a)*dz;
            const facing=this.pull?dir(h,this.pull.p):(this.cool.shot>0||!len?a:Math.atan2(vx,-vz));
            h.yaw+=wrap(facing-h.yaw)*Math.min(1,dt*16);
            h.walk+=dt*h.speed*1.65;
            this.city.move(h,vx*h.speed*dt,vz*h.speed*dt);
            const ground=this.city.floor(h.x,h.z,.46);
            const alt=h.fly?38+sin(this.clock*2)*.24:ground;
            h.y=Math.max(ground,h.y+clamp(alt-h.y,-26*dt,21*dt));
            if(this.red<=0&&this.heat<=0)h.hp=Math.min(100,h.hp+7*dt);
            this.city.cores.forEach((v,i)=>{
                if(!this.collected.has(i)&&dist(h,v)<2.1&&h.y<3){
                    this.collected.add(i);this.play('pick');h.hp=100;this.effect('wave',h,.35);
                    this.note(this.collected.size===this.city.cores.length?'Alle Kerne gefunden!':'Energiekern  +  Voll geheilt');
                }
            });
        }else if((this.respawn-=dt)<=0){
            this.people=this.people.filter(p=>!p.cop);this.heat=0;
            Object.assign(h,{x:0,z:10,y:0,yaw:0,fly:false,hp:100});this.yaw=0;this.pitch=.2;
        }
        if(this.pull){
            const b=this.pull;
            if(dist(b.p,h)>24||h.y>5||!this.city.clear(h,b.p)){this.pull=null;}
            else{
                b.p.yaw=dir(b.p,h);
                b.t=b.release?b.t+dt:Math.min(.5,b.t+dt*.72);
                if(b.t>=.64)this.tear(b);
            }
        }
        this.heat=Math.max(0,this.heat-dt);this.spawnIn-=dt;
        this.people=this.people.filter(p=>p.down<16&&(!p.cop||(this.heat>0&&dist(h,p)<58)));
        if(this.pull&&!this.people.includes(this.pull.p))this.pull=null;
        if(this.locked&&(this.locked.down||!this.people.includes(this.locked)||dist(h,this.locked)>25))this.locked=null;
        let cops=0,local=0;
        for(const p of this.people){
            if(p.cop&&!p.down)cops++;if(!p.cop&&dist(h,p)<42&&!p.down)local++;
            this.tickPerson(p,dt);
        }
        if(local<15&&this.people.length<205)this.populate(true);
        if(this.people.length>=200)this.people=this.people.filter(p=>p.cop||dist(h,p)<85);
        if(this.police&&cops<Math.ceil(this.heat/10)&&this.spawnIn<=0){this.spawnPatrol();this.spawnIn=2.4;}
        for(const o of this.bits){
            o.t+=dt;
            if(o.y>.13){
                o.x+=dt*o.vx;o.z+=dt*o.vz;o.y=Math.max(.13,o.y+dt*o.vy);o.vy-=dt*16;
            }
        }
        this.bits=this.bits.filter(o=>o.t<20);
        for(const f of this.fx)f.t+=dt;
        this.fx=this.fx.filter(f=>f.t<f.max);
    }
}
if(typeof module!=='undefined')module.exports={City,Simulation,district};
