"use strict";
const T=THREE;
const vec=(x=0,y=0,z=0)=>new T.Vector3(x,y,z);
const geometry={
    box:new T.BoxGeometry(), ball:new T.DodecahedronGeometry(.5),
    wedge:new T.CylinderGeometry(.02,.5,1,6), tube:new T.CylinderGeometry(.5,.5,1,10),
    gem:new T.OctahedronGeometry(.5), ring:new T.TorusGeometry(.5,.024,5,40)
};
const matte=new T.MeshLambertMaterial({flatShading:true});
const bright=new T.MeshBasicMaterial();
const up=vec(0,1,0),temp=new T.Object3D(),color=new T.Color();
// One instanced draw per shape and material, independent of the number of characters.
class Batch {
    constructor(scene,dynamic=false){
        this.scene=scene;this.dynamic=dynamic;this.pools={};
    }
    reset(){for(const q of Object.values(this.pools))q.count=0;}
    put(kind,c,x,y,z,w,h,d,rx=0,ry=0,rz=0){
        temp.rotation.set(rx,ry,rz,'YXZ');
        this.write(kind,c,x,y,z,w,h,d);
    }
    line(c,a,b,width,kind='box',depth=width){
        const v=vec().subVectors(b,a),l=v.length();
        if(l<.0001)return;
        temp.quaternion.setFromUnitVectors(up,v.multiplyScalar(1/l));
        this.write(kind,c,(a.x+b.x)/2,(a.y+b.y)/2,(a.z+b.z)/2,width,l,depth);
    }
    write(kind,c,x,y,z,w,h,d){
        let q=this.pools[kind];
        if(!q) q=this.pools[kind]={count:0,matrices:[],colors:[]};
        temp.position.set(x,y,z);temp.scale.set(w,h,d);temp.updateMatrix();
        temp.matrix.toArray(q.matrices,q.count*16);
        color.set(c).toArray(q.colors,q.count*3);q.count++;
    }
    flush(){
        for(const [name,q] of Object.entries(this.pools)){
            const glow=name[0]==='+';
            if(!q.mesh||q.count>q.capacity){
                if(q.mesh){this.scene.remove(q.mesh);q.mesh.dispose();}
                q.capacity=this.dynamic?Math.max(32,q.count*2):q.count;
                const m=q.mesh=new T.InstancedMesh(geometry[glow?name.slice(1):name],
                    glow?bright:matte,q.capacity);
                m.instanceColor=new T.InstancedBufferAttribute(new Float32Array(q.capacity*3),3);
                m.castShadow=m.receiveShadow=!glow;
                m.frustumCulled=!this.dynamic;
                this.scene.add(m);
            }
            const m=q.mesh;
            m.count=q.count;m.instanceMatrix.array.set(q.matrices);m.instanceColor.array.set(q.colors);
            m.instanceMatrix.needsUpdate=m.instanceColor.needsUpdate=true;
        }
    }
}
const ink=0x19162d,red=0xf32643,yellow=0xffcb38,white=0xfff4da,blue=0x28ddff;
function buildCity(scene,city){
    const rng=randomStream(768), pick=arr=>arr[Math.floor(rng()*arr.length)];
    let batch=new Batch(scene);
    function box(c,x,y,z,w,h,d,ry=0){batch.put('box',c,x,y,z,w,h,d,0,ry);}
    function ball(c,x,y,z,w,h,d){batch.put('ball',c,x,y,z,w,h,d);}
    const glass=[0x304066,0x394977,0x566189,0x256082];
    const palette=[0xff8261,0xffcf78,0xc0e4dd,0xf5bdac,0xe68c9e,0x9ecee0,0xfff1cc];
    const signs=['TACO','PIXEL','SODA','MOTEL','KINO','SUNSET','PIZZA','REX','RADIO','KIOSK'];
    const boards=signs.map((s,i)=>{
        const cv=document.createElement('canvas');cv.width=512;cv.height=128;
        const c=cv.getContext('2d');c.fillStyle=['#e82a48','#252040','#008ca5'][i%3];c.fillRect(0,0,512,128);
        c.strokeStyle='#ffdc58';c.lineWidth=7;c.strokeRect(7,7,498,114);
        c.fillStyle='#fff7e2';c.textAlign='center';c.font='100px Bangers, sans-serif';c.fillText(s,256,101,456);
        const tex=new T.CanvasTexture(cv);tex.colorSpace=T.SRGBColorSpace;
        return new T.MeshBasicMaterial({map:tex});
    });
    function palm(x,z,scale=1){
        const h=(4+rng()*2)*scale,lean=rng()*1.5-.75;
        batch.line(0x9e5948,vec(x,0,z),vec(x+lean,h,z),.33*scale,'tube');
        batch.put('tube',0x633f43,x+lean,h-.18,z,.54,.52,.54);
        for(let i=0;i<8;i++){
            const a=i*PI/4+lean,dx=sin(a)*scale,dz=cos(a)*scale;
            const y=h+(.5+(i%2)*.55)*scale;
            const v=vec(x+lean+dx*1.52,y,z+dz*1.52);
            const c=[0x159473,0x49b963,0x7ccc59,0x27a771][i%4];
            batch.line(c,vec(x+lean,h,z),v,.84*scale,'gem');
            batch.line(c,v,vec(x+lean+dx*2.7,y-.9*scale,z+dz*2.7),.76*scale,'wedge');
        }
    }
    function tree(x,z){
        const h=3+rng()*2;
        box(0x985444,x,h*.4,z,.56,h*.8,.56);
        ball(0x258c77,x,h-.55,z,4,3.8,4);
        ball(0x60b74e,x-.5,h+.5,z,4.3,3.6,4.3);
        ball(0xa6d752,x-1,h+1.4,z+.25,2.7,2.5,2.7);
    }
    function building({x,z,w,d,h,type}){
        if(type==='wheel'){
            for(const i of [-1,1]) for(const j of [-1,1])
                batch.line(white,vec(x+i*5,0,z+j*2),vec(x,12,z+j),.5);
            return;
        }
        if(type==='dock'){
            box(pick([red,blue,yellow]),x,h/2,z,w*2,h,d*2);
            for(let k=-3;k<=3;k++)box(ink,x+k,h/2,z,.06,h-.3,d*2+.05);
            return;
        }
        const body=pick(palette),trim=pick(glass),glassColor=pick(glass);
        box(body,x,h/2,z,w*2,h,d*2);
        box(white,x,h-.12,z,w*2+.48,.35,d*2+.48);
        box(trim,x,h+.09,z,w*2+.36,.13,d*2+.36);
        box(0x8493a3,x+1,h+.7,z,3,1.3,2);
        if(h>15){
            box(trim,x,h+1,z,w,1.8,d);box(white,x,h+3,z,.18,4,.18);
            batch.put('+ball',red,x,h+5,z,.45,.45,.45);
        }
        box(trim,x,1.5,z,w*2+.1,3,d*2+.1);
        box(white,x,3.2,z,w*2+.6,.3,d*2+.6);
        for(let y=4.8;y<h;y+=3){
            box(glassColor,x,y,z,w*2+.08,1.85,d*2+.08);
            box(0x85b8c5,x,y+.74,z,w*2+.13,.19,d*2+.13);
        }
        for(const i of [-1,1]){
            for(let j=-2;j<=2;j++){
                box(body,x+j*w*.43,h/2+1.65,z+i*d,.32,h-3.3,.24);
                box(body,x+i*w,h/2+1.65,z+j*d*.43,.24,h-3.3,.32);
                box(j===0?0x3379a1:0x65afbe,x+j*2.3,1.43,z+i*(d+.064),2,2.54,.07);
                box(0x4a92ab,x+i*(w+.07),1.43,z+j*2.3,.06,2.4,1.99);
            }
            const sign=new T.Mesh(new T.PlaneGeometry(5.4,1.35),pick(boards));
            sign.position.set(x,3.38,z+i*(d+.35));sign.rotation.y=i>0?0:PI;batch.scene.add(sign);
            for(let j=-6;j<=6;j++)
                batch.put('box',j%2?white:body,x+j*.84,2.63,z+i*(d+.62),.845,.17,1.3,i*.3);
        }
    }
    box(0x29b6cd,0,-1.2,0,950,1.6,950);
    box(0xffda8c,0,-.55,0,362,.98,362);
    box(0x50516a,0,-.16,0,302,.32,302);
    for(let i=-3;i<=3;i++){
        for(let k=-148;k<=148;k+=4){
            if(Math.abs(k%48)<7||Math.abs(k%48)>41)continue;
            for(const j of [-1,1]){
                box(0xffc963,i*48+.1*j,.014,k,.085,.02,2.1);
                box(0xffc963,k,.014,i*48+.1*j,2.1,.02,.085);
            }
        }
        for(let j=-3;j<=3;j++)for(const r of [-1,1])for(let q=-4;q<=4;q++){
            box(white,i*48+q,.018,j*48+r*6,.52,.018,2);
            box(white,i*48+r*6,.018,j*48+q,2,.018,.52);
        }
    }
    for(let i=0;i<4;i++){
        const a=i*PI/2;
        for(let j=-7;j<=7;j++){
            const u=j*22+rng()*3;
            palm(cos(a)*u+sin(a)*155,sin(a)*u-cos(a)*155,1.2);
            const x=cos(a)*u+sin(a)*168,z=sin(a)*u-cos(a)*168;
            box(white,x,1.25,z,.13,2.5,.13);
            batch.put('wedge',pick([red,blue,yellow]),x,2.75,z,4.6,1.25,4.6);
            box(pick([red,blue,yellow]),x-1,.012,z+1,1.3,.12,2.4,a);
            box(0xa6f4eb,cos(a)*u+sin(a)*181,sin(j)*.04-.37,sin(a)*u-cos(a)*181,22.2,.06,2,a);
            const ht=10+rng()*55;
            batch.put('wedge',0x6199a2,cos(a)*u*2+sin(a)*285,ht*.27,sin(a)*u*2-cos(a)*285,104,ht,98);
        }
    }
    batch.flush();
    const sectors=[];
    for(const {x,z,type} of city.blocks){
        const detail=new T.Group(),simple=new T.Group();
        scene.add(detail,simple);sectors.push({x,z,detail,simple});
        batch=new Batch(detail);
        box(0xb9acb4,x,.035,z,37.4,.09,37.4);
        if(type==='park'||type==='wheel'){
            for(const i of [-1,1])for(const j of [-1,1]){
                box(0x88c95b,x+i*8,.085,z+j*8,13,.065,13);
                tree(x+i*11,z+j*10);
                tree(x+i*5,z+j*12);
                for(let k=0;k<8;k++)ball(k%2?0xff756a:0xffe684,x+i*(4+rng()*9),.29,z+j*(3+rng()*3),.4,.4,.4);
            }
            if(type==='park'){
                batch.put('tube',white,x,.34,z,7,.6,7);
                batch.put('tube',blue,x,.64,z,6.45,.07,6.45);
                batch.put('tube',0xffb95c,x,1.6,z,.82,2,.82);
                batch.put('ball',yellow,x,3,z,2.4,2.4,2.4);
            }
        }
        for(const b of city.walls)if(Math.abs(x-b.x)<15&&Math.abs(z-b.z)<15)building(b);
        for(const i of [-1,1]){
            palm(x+16*i,z-9*i);
            const xx=x+17*i,zz=z+16*i;
            box(ink,xx,2.25,zz,.17,4.5,.17);
            box(ink,xx+.86*i,4.45,zz,1.8,.18,.2);
            batch.put('+box',0xffeb9c,xx+1.76*i,4.34,zz,.92,.19,.48);
            box(0x90757d,x+18.45*i,.09,z,.5,.18,36.9);
            box(0x90757d,x,.09,z+18.45*i,36.9,.18,.5);
            for(let k=-4;k<=4;k++){
                box(k%2?white:red,x+18.54*i,.13,z+k*4,.31,.16,3.95);
                box(k%2?white:red,x+k*4,.13,z+18.54*i,3.95,.16,.31);
            }
        }
        batch.flush();
        batch=new Batch(simple);
        box(type==='park'?0x88c95b:0xb9acb4,x,.035,z,37.4,.09,37.4);
        for(const wall of city.walls){
            if(wall.type==='wheel'||Math.abs(x-wall.x)>15||Math.abs(z-wall.z)>15)continue;
            const {x:bx,z:bz,h,w,d}=wall;
            box(type==='dock'?0xee7258:0x9ca8c4,bx,h/2,bz,w*2,h,d*2);
            for(let u=3;u<=h;u+=3)box(white,bx,u,bz,w*2+.16,.64,d*2+.16);
        }
        if(type==='park')for(const i of [-1,1])for(const j of [-1,1])
            ball(0x59be67,x+i*11,4,z+j*11,6,6,6);
        batch.flush();
    }
    return sectors;
}
function makeSky(scene){
    const sky=new T.Mesh(new T.SphereGeometry(450,28,18),new T.ShaderMaterial({
        side:T.BackSide,depthWrite:false,
        vertexShader:'varying vec3 dir; void main(){dir=position; gl_Position=projectionMatrix*modelViewMatrix*vec4(position,1.);}',
        fragmentShader:`varying vec3 dir; void main(){
            vec3 d=normalize(dir);
            vec3 col=mix(vec3(1.,.79,.65),vec3(.18,.68,.94),smoothstep(.0,.56,d.y));
            col=mix(col,vec3(.18,.39,.85),smoothstep(.5,1.,d.y));
            float sun=length(d-normalize(vec3(.43,.34,-1.)));
            col+=vec3(.36,.19,.075)*exp(-sun*4.);
            gl_FragColor=vec4(mix(col,vec3(1.,.98,.72),1.-smoothstep(.137,.14,sun)),1.);
        }`
    }));scene.add(sky);return sky;
}
