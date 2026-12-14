"use strict";
const clothes=[0xff6342,0x24bab9,0xffcb37,0x9571ed,0xe3497d,0x527fed,0x9aca40,0xfff1de];
const skin=[0xffb686,0x9b503c,0xe08452,0xffc798,0x783c34];
const hair=[0x392136,0x7d3434,0xffb844,0x2a2335,0xbf4f40];
const outfit=p=>p.cop?0x284aa3:clothes[p.id%clothes.length];
const tone=p=>skin[(p.id*3)%skin.length];
function actor(b,s,p,hero=false){
    const t=s.clock,flight=hero&&p.fly;
    const down=p.down?Math.min(1,p.down*4):0;
    const y=p.y+.15-((p.missing&12)===12&&!down?.55:0)+Math.abs(sin(p.walk))*(p.speed&&!flight?.075:0);
    const a=-p.yaw, turn=cos(a), lean=sin(a);
    const captive=s.pull?.p===p, mask=p.missing|(captive?1<<s.pull.limb:0);
    const size=hero?1.13:1;
    const pitch=down*PI*.5;
    const point=(u,v,w)=>{
        const vv=v*cos(pitch)-w*sin(pitch),ww=w*cos(pitch)+v*sin(pitch);
        return vec(p.x+(turn*u+lean*ww)*size,y+vv*size+down*.2,p.z+(-lean*u+turn*ww)*size);
    };
    function part(c,u,v,w,dx,dy,dz,rx=0,rz=0,kind='box'){
        const f=point(u,v,w);
        b.put(kind,c,f.x,f.y,f.z,dx*size,dy*size,dz*size,rx+pitch,a,rz);
    }
    const shirt=hero?0x302d49:p.flash>0?red:outfit(p),pants=hero?ink:0x343451,face=hero?ink:tone(p);
    const stride=p.speed&&!down&&!captive?sin(p.walk)*.36:0;
    const shadowY=hero?s.city.floor(p.x,p.z,.46)+.147:.148;
    b.put('tube',0x474158,p.x,shadowY,p.z+down*.81,.93,.01,down?1.86:.61);
    part(shirt,0,1.08,0,hero?.73:.59,.74,.39);
    part(pants,0,.73,0,.54,.2,.36);
    part(ink,0,.81,0,.61,.09,.4);
    if(!(mask&16)){
        part(face,0,1.69,0,.52,.52,.48);
        if(hero){
            part(white,0,1.67,-.244,.5,.38,.06);
            for(const i of [-1,1]){
                part(ink,i*.125,1.7,-.29,.21,.115,.05,0,i*.34);
                part(red,i*.125,1.7,-.324,.16,.052,.03,0,i*.34,'+box');
                part(0x483a59,i*.23,1.89,0,.15,.4,.46,-.44,-i*.34);
            }
            for(let i=-2;i<=2;i++)part(ink,i*.111,2.01,.04,.22,.46-Math.abs(i)*.07,.35,.64,-i*.36,'wedge');
        }else{
            part(p.cop?0x1c2a61:hair[p.id%5],0,1.94,.035,.56,.18,.55);
            if(p.cop||p.id%4===0){
                part(p.cop?0x234fbb:outfit(p),0,1.995,.02,.57,.17,.55);
                part(ink,0,1.917,-.29,.54,.046,.2);
                if(p.cop)part(yellow,0,2,-.27,.1,.11,.05);
            }else if(p.id%3===0)part(hair[p.id%5],0,1.65,.23,.58,.64,.19);
            for(const i of [-1,1]){
                part(ink,.117*i,1.72,-.245,.055,p.panic?.106:.074,.025);
                if(p.talk>0)part(ink,.117*i,1.806,-.25,.134,.026,.027,0,i*(p.anger?.34:-.32));
            }
            part(ink,0,1.56,-.247,p.panic?.11:.14,p.talk>0?.086:.028,.02);
            part(p.cop?yellow:white,-.135,1.25,-.2,.105,.125,.02);
        }
    }
    for(const i of [-1,1]){
        const idx=i===1?0:1;
        if(!(mask&(1<<(idx+2)))){
            let w=flight?.42:i*stride;
            const knee=point(i*.155,.36+Math.abs(w)*.21,w*.48-.073);
            b.line(pants,point(i*.15,.74,0),knee,.227*size);
            b.line(hero?0x3e3b58:pants,knee,point(i*.17,.09+Math.abs(w)*.37,w),.22*size);
            part(ink,i*.17,.105+Math.abs(w)*.37,w-.048,.255,.19,.365);
            part(hero?red:white,i*.17,.038+Math.abs(w)*.37,w-.048,.26,.06,.37);
        }
        if(!(mask&(1<<idx))){
            const power=hero&&(i===1&&(s.pull||s.cool.shot>0)||s.cool.pulse>3);
            const panic=!hero&&(captive||p.panic>0&&!p.anger);
            const x=i*(hero?.52:.405),w=power?-.75:flight?.52:-i*stride-.13;
            const v=power?1.35:panic?1.97:flight?.82:.81+Math.abs(w)*.24;
            const elbow=point(x*1.09,(1.19+v)/2,w*.36+.052);
            b.line(shirt,point(x*.84,1.34,0),elbow,hero?.29:.21);
            b.line(hero?ink:face,elbow,point(x,v,w),hero?.275:.185);
            part(hero?red:face,x,v,w,hero?.31:.2,hero?.29:.216,hero?.33:.215);
            if(hero){
                part(yellow,i*.457,1.31,0,.25,.085,.45,0,i*.2);
                part(0xff7850,x,v,w+.15,.23,.16,.085,0,0,'+box');
                if(i===1&&!s.pull){
                    const c=s.weapon?0xc585ff:blue;
                    part(ink,x,v,w-.17,.25,.25,.43);
                    part(c,x,v+.05,w-.22,.276,.058,.29,0,0,'+box');
                    part(c,x,v+.17,w-.2,.17,.16,.18,0,t*3,'+gem');
                }
            }
        }
    }
    if(!hero)return;
    part(ink,0,1.189,.17,.55,.49,.11);
    part(yellow,.013,1.22,.241,.1,.28,.036,0,-.52,'+box');
    part(yellow,-.04,1.07,.241,.098,.2,.037,0,-.51,'+box');
    part(yellow,0,1.15,.244,.21,.067,.04,0,.09,'+box');
    part(red,0,1.48,0,.675,.23,.59);
    part(0xff4b31,0,1.55,0,.68,.072,.6);
    let prev=point(-.19,1.48,.21);
    for(let i=1;i<=8;i++){
        const next=point(-.19-i*.1,1.45+sin(t*5-i*.8)*.076-i*(p.speed?.004:.04),.2+i*.14);
        b.line(i%3?red:0xff4435,prev,next,.185-i*.009,'box',.09);
        prev=next;
    }
}
function piece(b,p,k,v,a){
    const {x,y,z}=v;
    if(k===4){
        b.put('box',tone(p),x,y,z,.51,.5,.47,a,0,a);
        b.put('box',p.cop?0x2744a3:hair[p.id%5],x,y+.19,z,.53,.17,.5,a,0,a);
    }else{
        const d=vec(.26*sin(a),.26*cos(a),0);
        const mid=vec(x,y,z);
        b.line(k<2?outfit(p):0x353351,mid,mid.clone().add(d),.23);
        b.line(k<2?tone(p):ink,mid,mid.clone().sub(d),.226);
    }
}
function drawEffects(b,s){
    const h=s.hero,t=s.clock;
    if(s.pull){
        const g=s.pull,p=g.p,k=g.limb,v=s.tip(g);
        piece(b,p,k,v,1.48+g.t*2);
        // Strands of different lengths sag and snap separately.
        for(let i=0;i<8;i++){
            if(g.t>.51+i*.018)continue;
            let prev=vec(p.x+cos(s.yaw)*(k===4?0:(k%2?1:-1)*.25),k===4?1.6:k<2?1.43:.85,p.z);
            for(let j=1;j<=6;j++){
                const l=j/6,bulge=sin(l*PI);
                const next=vec(p.x+(v.x-p.x)*l+cos(s.yaw)*.06*sin(i*3+j*.6),
                    (k===4?1.6:k<2?1.43:.85)*(1-l)+v.y*l-bulge*(.08+i*.066)+.038*sin(i+t*13),
                    p.z+(v.z-p.z)*l+sin(s.yaw)*.076*i);
                b.line(i%2?0xffbe38:0xff5240,prev,next,(.069-.049*g.t)*(1-.55*bulge),'+tube');
                prev=next;
            }
        }
        b.line(0xff3657,vec(h.x+.56*cos(h.yaw),h.y+1.67,h.z+.56*sin(h.yaw)),vec(v.x,v.y,v.z),.018,'+box');
        b.put('+ring',0xffcc48,v.x,v.y,v.z,.86,.86,.7,0,-s.yaw);
    }
    for(const f of s.fx){
        const k=f.t/f.max,r=1-k;
        if(f.type==='drop'||f.type==='spark'){
            const y=f.y+f.vy*f.t-8*f.t*f.t;
            b.put(f.type==='drop'?'box':'+gem',f.type==='drop'?0xe21437:yellow,
                f.x+f.vx*f.t,Math.max(.18,y),f.z+f.vz*f.t,f.size*r,f.size*1.5*r,f.size*r,k*6,0,k*2);
        }else if(f.type==='echo'){
            b.put('+box',0xff5564,f.x,f.y+1.3,f.z,.15,.96*r,.13);
        }else if(f.type==='wave'||f.type==='orb'){
            const d=(f.type==='orb'?12:24)*k;
            b.put('+ring',f.type==='orb'?0xcd8eff:0xffde55,f.x,f.y+.29,f.z,d,d,1,PI/2);
            b.put('+ring',white,f.x,f.y+.43,f.z,d*.92,d*.92,.66,PI/2);
        }else{
            const cop=f.type==='stun';
            b.line(cop?red:f.grav?0xc76cff:blue,
                vec(f.x+(cop?0:.58*cos(h.yaw)),f.y+(cop?1.23:1.55),f.z+(cop?0:.58*sin(h.yaw))),
                vec(f.end.x,f.end.y,f.end.z),(.03+r*.12)*(f.grav?2:1),'+box');
        }
    }
    for(const v of s.bits)piece(b,v,v.limb,v,v.y>.14?v.t*9:PI/2);
    for(const v of s.stains)b.put('tube',0xa70c33,v.x,.144,v.z,v.r*2.7,.012,v.r*2);
    s.city.cores.forEach((v,i)=>{
        if(s.collected.has(i)||dist(h,v)>110)return;
        const y=1.6+sin(t*2+i)*.15;
        b.put('+gem',yellow,v.x,y,v.z,.61,1.15,.61,0,t);
        b.put('+ring',white,v.x,y,v.z,1.38,1.38,.6,0,t*.7);
    });
}
function scenery(b,s){
    for(let i=0;i<12;i++){
        const a=i*PI/6+s.clock*.16,x=-120+sin(a)*10,z=72,y=12+cos(a)*10;
        b.line(i%2?red:yellow,vec(-120,12,z),vec(x,y,z),.17);
        b.line(white,vec(x,y,z),vec(-120+sin(a+PI/6)*10,12+cos(a+PI/6)*10,z),.38);
        b.put('box',i%2?red:blue,x,y-1.25,z,2.05,1.38,2.4);
        b.put('box',ink,x,y-1,z,2.09,.47,2.5);
    }
    for(const car of s.traffic){
        const {id:i,sign:d,x,z}=car;
        if(!Number.isFinite(x))continue;
        if(Math.hypot(s.hero.x-x,s.hero.z-z)<105){
            let yaw=i%4<2?PI/2:0;
            b.put('box',clothes[i%8],x,.65,z,2,.75,4.15,0,yaw);
            b.put('box',0x273b58,x,1.17,z,1.8,.72,2.6,0,yaw);
            b.put('box',clothes[i%8],x,1.58,z,1.84,.12,2.62,0,yaw);
            for(const u of [-1,1])for(const v of [-1,1]){
                const xx=cos(yaw)*u,sx=sin(yaw)*v,zz=cos(yaw)*v,sz=sin(yaw)*u;
                b.put('tube',ink,x+xx+sx*1.3,.38,z+zz*1.3-sz,.73,.23,.73,0,yaw,PI/2);
                b.put('+box',v===d?white:red,x+xx*.68+sx*2.1,.78,z+zz*2.1-sz*.68,.48,.18,.09,0,yaw);
            }
        }
    }
}
class Renderer {
    constructor(canvas,sim){
        this.gl=new T.WebGLRenderer({canvas,antialias:true,alpha:false,powerPreference:'high-performance'});
        this.scene=new T.Scene();this.scene.fog=new T.FogExp2(0xffd5ba,.0084);
        this.camera=new T.PerspectiveCamera(54,1,.065,550);
        this.sky=makeSky(this.scene);
        this.scene.add(new T.HemisphereLight(0xfff3ef,0xffc3e2,1.72));
        this.sun=new T.DirectionalLight(0xffefd0,2.23);
        const sun=this.sun;
        sun.castShadow=true;sun.shadow.mapSize.set(1024,1024);
        Object.assign(sun.shadow.camera,{left:-38,right:38,top:38,bottom:-38,near:1,far:156});
        sun.shadow.camera.updateProjectionMatrix();sun.shadow.normalBias=.035;sun.shadow.bias=-.00022;
        this.gl.shadowMap.enabled=true;this.gl.shadowMap.type=T.PCFShadowMap;
        this.scene.add(sun,sun.target);
        this.sectors=buildCity(this.scene,sim.city);
        this.batch=new Batch(this.scene,true);this.ratio=1;
        this.resize();
    }
    resize(){
        this.camera.aspect=innerWidth/innerHeight;this.camera.updateProjectionMatrix();
        this.gl.setPixelRatio(Math.min(devicePixelRatio,1400/innerWidth,2)*this.ratio);
        this.gl.setSize(innerWidth,innerHeight,false);
    }
    render(s){
        const b=this.batch,h=s.hero,sun=this.sun,c=this.camera;
        b.reset();scenery(b,s);drawEffects(b,s);
        for(const p of s.people)if(dist(p,h)<54)actor(b,s,p);
        actor(b,s,h,true);b.flush();
        sun.position.set(h.x-34,66,h.z+28);sun.target.position.set(h.x,0,h.z);
        const a=s.yaw,k=h.y/38,tilt=s.pitch+k*.6;
        const shake=s.shake*.37;
        const target=vec(h.x,h.y+1.54,h.z);
        let x=h.x,y=target.y,z=h.z;
        const range=5.15+k*9;
        const shoulder=(1-k)*1.02;
        for(let i=1;i<=18;i++){
            const l=i*range/18,off=shoulder*i/18;
            const xx=h.x-sin(a)*l*cos(tilt)+cos(a)*off,zz=h.z+cos(a)*l*cos(tilt)+sin(a)*off;
            const yy=Math.max(.56,target.y+l*sin(tilt)+.34*i/18);
            if(s.city.floor(xx,zz,.21)>yy)break;
            x=xx;y=yy;z=zz;
        }
        c.position.set(x+shake*sin(s.clock*85),y+shake*cos(s.clock*104),z);
        if(Math.hypot(x-h.x,z-h.z)<1)c.position.y+=1.55;
        const offset=shoulder*.56;
        c.lookAt(h.x+sin(a)*1.6+cos(a)*offset,target.y-.18-k*3,h.z-cos(a)*1.6+sin(a)*offset);
        this.sky.position.copy(c.position);
        for(const sector of this.sectors){
            const near=dist(h,sector)<(this.ratio===1?89:65);
            sector.detail.visible=near;sector.simple.visible=!near;
        }
        this.gl.render(this.scene,c);
    }
    project(p,y){
        const v=vec(p.x,y,p.z).project(this.camera);
        if(v.z>1||v.z<0||Math.abs(v.x)>.95||Math.abs(v.y)>.94)return null;
        return {x:(v.x+1)*innerWidth/2,y:(1-v.y)*innerHeight/2};
    }
}
