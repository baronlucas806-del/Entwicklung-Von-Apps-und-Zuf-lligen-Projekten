'use strict';

function makeLandscape(canvas,state){
  const T=THREE;
  const {height,road,track,lane,village,random,clamp,SIZE,TAU}=Ride;
  const renderer=new T.WebGLRenderer({canvas,antialias:true,alpha:false,powerPreference:'high-performance'});
  renderer.shadowMap.enabled=true;
  renderer.shadowMap.type=T.PCFShadowMap;
  const scene=new T.Scene(),camera=new T.PerspectiveCamera(63,1,.045,650);
  const loader=new T.TextureLoader();
  const noise=loader.load('soil.png');
  noise.wrapS=noise.wrapT=T.RepeatWrapping;
  noise.anisotropy=Math.min(4,renderer.capabilities.getMaxAnisotropy());
  const V=T.Vector3, color=new T.Color(), dummy=new T.Object3D();
  const sunDir=new V(-.395,.51,-1).normalize();
  const haze=0xffedc6;
  scene.background=new T.Color(haze);
  scene.fog=new T.FogExp2(haze,.0088);
  scene.add(new T.HemisphereLight(0xfff9f0,0xacc896,1.81));
  const sunlight=new T.DirectionalLight(0xffe6bc,3.8);
  sunlight.castShadow=true;
  sunlight.shadow.mapSize.set(1024,1024);
  Object.assign(sunlight.shadow.camera,{left:-27,right:27,top:27,bottom:-27,near:1,far:115});
  sunlight.shadow.normalBias=.034;
  sunlight.shadow.bias=-.00036;
  sunlight.shadow.camera.updateProjectionMatrix();
  scene.add(sunlight,sunlight.target);

  // The same noise tile supplies high-frequency grit and broad, drifting cloud banks.
  const skyMat=new T.ShaderMaterial({
    side:T.BackSide,depthWrite:false,
    uniforms:{tex:{value:noise},sun:{value:sunDir},clock:{value:0}},
    vertexShader:`
      varying vec3 ray;
      void main(){ ray=position; gl_Position=projectionMatrix*modelViewMatrix*vec4(position,1.); }
    `,
    fragmentShader:`
      varying vec3 ray;
      uniform sampler2D tex;
      uniform vec3 sun;
      uniform float clock;
      void main(){
        vec3 dir=normalize(ray);
        float h=clamp(dir.y,0.,1.);
        float d=max(0.,dot(dir,sun));
        vec3 col=mix(vec3(1.,.86,.57),vec3(.39,.72,.94),smoothstep(.0,.32,h));
        col=mix(col,vec3(.075,.35,.72),smoothstep(.23,.88,h));
        vec2 uv=dir.xz/(h+.08)*.114+vec2(.0009*clock,0.);
        float cloud=texture2D(tex,uv).g*.75+texture2D(tex,uv*2.7).b*.25;
        float puff=smoothstep(.49,.72,cloud)*smoothstep(.055,.20,h);
        col=mix(col,vec3(.97,.94,.87),puff*.85);
        col+=vec3(1.,.63,.24)*pow(d,6.)*.56;
        col+=vec3(1.,.88,.5)*pow(d,170.)+.95*smoothstep(.99951,.99968,d);
        gl_FragColor=vec4(col,1.);
        #include <colorspace_fragment>
      }
    `
  });
  const sky=new T.Mesh(new T.SphereGeometry(490,36,22),skyMat);
  sky.renderOrder=-5;
  scene.add(sky);
  // Distant mountain belts stay at the horizon. Ridged noise creates rock spurs.
  const alps=new T.Group();
  scene.add(alps);
  function range(layer){
    const count=280,rows=22,points=[],colors=[],indices=[];
    const rng=random(layer,12,65);
    const seed=Array.from({length:count},()=>rng()-.5);
    function sample(i,w){
      const a=Math.floor(i/w)*w, t=(i-a)/w;
      return seed[a%count]*(1-t)+seed[(a+w)%count]*t;
    }
    const low=new T.Color([0x6a9db7,0x578d85,0x598457][layer]);
    const high=new T.Color([0x6184a0,0x6e9795,0xa0a968][layer]);
    for(let i=0;i<=count;i++){
      const a=i/count*TAU;
      const base=sample(i,28)*.18+sample(i,10)*.13+sample(i,4)*.06+seed[i%count]*.027;
      const slope=[.19,.13,.075][layer]+base*(1-layer*.24)+.045*Math.sin(a*6+layer);
      for(let j=0;j<=rows;j++){
        const f=j/rows;
        const r=(355-layer*76)*(1-.4*f+.055*Math.sin(a*26+f*2)+sample(i,5)*.167);
        const y=r*((slope+.1)*f-.10+Math.sin(20*a+f*5)*.012+rng()*.012);
        points.push(r*Math.sin(a),y,-r*Math.cos(a));
        color.copy(low).lerp(high,f);
        if(layer===0 && y/r>.165+rng()*.065+Math.sin(a*18)*.033)
          color.lerp(new T.Color(0xfffbef),.93);
        color.multiplyScalar(.8+.36*rng());
        colors.push(color.r,color.g,color.b);
        if(i>0&&j>0){
          const n=i*(rows+1)+j, b=n-rows-1;
          indices.push(n,b,b-1,n,b-1,n-1);
        }
      }
    }
    const g=new T.BufferGeometry();
    g.setAttribute('position',new T.Float32BufferAttribute(points,3));
    g.setAttribute('color',new T.Float32BufferAttribute(colors,3));
    g.setIndex(indices);g.computeVertexNormals();
    const m=new T.MeshLambertMaterial({vertexColors:true,side:T.DoubleSide,fog:false,flatShading:true});
    m.onBeforeCompile=sh=>{
      sh.fragmentShader=sh.fragmentShader.replace('#include <opaque_fragment>',
        'outgoingLight=mix(outgoingLight,vec3(.88,.9,.95),'+[.41,.28,.18][layer]+');\n#include <opaque_fragment>');
    };
    alps.add(new T.Mesh(g,m));
  }
  for(let i=0;i<3;i++)range(i);

  // Plane follows the camera. Vertices use the same height function as collisions.
  const terrainMat=new T.MeshLambertMaterial({color:0xffffff});
  terrainMat.onBeforeCompile=sh=>{
    sh.uniforms.soil={value:noise};
    sh.vertexShader='varying vec2 worldXZ;\n'+sh.vertexShader.replace(
      '#include <begin_vertex>','#include <begin_vertex>\nworldXZ=(modelMatrix*vec4(position,1.)).xz;');
    sh.fragmentShader='varying vec2 worldXZ; uniform sampler2D soil;\n'+sh.fragmentShader.replace('#include <color_fragment>',`
      vec2 p=worldXZ;
      vec2 offset=vec2(9.*sin(.031*p.y)+4.8*sin(.066*p.y),8.*sin(.036*p.x)-5.*sin(.055*p.x));
      vec2 gap=abs(mod(p-offset+80.,160.)-80.);
      float dist=min(gap.x,gap.y);
      vec3 fine=texture2D(soil,p*.225).rgb;
      vec3 broad=texture2D(soil,p*.021).rgb;
      vec3 mid=texture2D(soil,p*.087).rgb;
      float patches=clamp(broad.g*.8+mid.b*.38+fine.r*.18-.15,0.,1.);
      vec3 meadow=mix(vec3(.085,.193,.026),vec3(.55,.65,.112),patches);
      meadow=mix(meadow,vec3(.71,.56,.14),smoothstep(.58,.78,broad.b)*.7);
      meadow*=.55+.47*fine.r+.52*mid.r;
      float edge=dist+.42*(fine.g-.5)+.74*(mid.b-.5)+.38*(fine.r-.5);
      float wheel=1.-smoothstep(.14,.55,abs(dist-1.08+mid.g*.12));
      vec3 path=mix(vec3(.42,.266,.143),vec3(.91,.712,.468),.24+wheel*.28+fine.g*.24+mid.g*.26);
      path*=.63+.59*fine.r+.18*mid.r;
      path=mix(path,meadow,smoothstep(.4,.83,mid.b)*(1.-smoothstep(.0,.53,dist))*.71);
      diffuseColor.rgb=mix(path,meadow,smoothstep(2.12,2.88,edge));
    `);
  };
  const plane=new T.PlaneGeometry(396,396,198,198);
  plane.rotateX(-Math.PI/2);
  const ground=new T.Mesh(plane,terrainMat);
  ground.receiveShadow=true;ground.frustumCulled=false;
  scene.add(ground);
  function alignTerrain(x,z){
    ground.position.set(x,0,z);
    const pos=plane.attributes.position;
    for(let i=0;i<pos.count;i++)pos.setY(i,height(x+pos.getX(i),z+pos.getZ(i)));
    pos.needsUpdate=true;
    plane.computeVertexNormals();
  }
  // One draw per geometry/material, independent of the number of nearby villages.
  class Batch {
    constructor(geo,mat,casts=true,receives=true){
      this.geo=geo;this.mat=mat;this.casts=casts;this.receives=receives;
      this.size=0;this.grow(64);
    }
    grow(n){
      const old=this.mesh;
      this.mesh=new T.InstancedMesh(this.geo,this.mat,n);
      this.mesh.frustumCulled=false;
      this.mesh.castShadow=this.casts;this.mesh.receiveShadow=this.receives;
      if(old){
        this.mesh.instanceMatrix.array.set(old.instanceMatrix.array);
        if(old.instanceColor){
          this.mesh.setColorAt(0,color);
          this.mesh.instanceColor.array.set(old.instanceColor.array);
        }
        scene.remove(old);old.dispose();
      }
      this.mesh.count=0;scene.add(this.mesh);
    }
    put(x,y,z,w,h,d,c,ry=0,rx=0,rz=0){
      if(this.size===this.mesh.instanceMatrix.count)this.grow(this.size*2);
      dummy.position.set(x,y,z);dummy.scale.set(w,h,d);
      dummy.rotation.set(rx,ry,rz,'YXZ');dummy.updateMatrix();
      this.mesh.setMatrixAt(this.size,dummy.matrix);
      this.mesh.setColorAt(this.size++,color.set(c));
    }
    upload(){
      const m=this.mesh;
      m.count=this.size;
      m.instanceMatrix.needsUpdate=true;
      if(m.instanceColor)m.instanceColor.needsUpdate=true;
    }
  }
  const solid=new T.MeshLambertMaterial();
  const card=name=>{
    const texture=loader.load(name+'.png');
    texture.colorSpace=T.SRGBColorSpace;
    const mat=new T.MeshLambertMaterial({map:texture,alphaTest:.42,side:T.DoubleSide});
    // Consistent lighting across crossed foliage planes
    mat.onBeforeCompile=sh=>{
      sh.vertexShader=sh.vertexShader.replace('#include <defaultnormal_vertex>',
        'vec3 transformedNormal=mat3(viewMatrix)*vec3(0.,1.,0.);');
      sh.fragmentShader=sh.fragmentShader.replace('normal *= faceDirection;', '');
      sh.fragmentShader=sh.fragmentShader.replace('#include <opaque_fragment>',
        'outgoingLight+=diffuseColor.rgb*.24;\n#include <opaque_fragment>');
    };
    return new Batch(new T.PlaneGeometry(),mat,name==='leaf'||name==='pine',true);
  };
  // Tiled terracotta with offset rows, and plaster with fine surface variation.
  const plaster=new T.MeshLambertMaterial();
  plaster.onBeforeCompile=sh=>{
    sh.uniforms.grain={value:noise};
    sh.vertexShader='varying vec3 worldPoint;\n'+sh.vertexShader.replace('#include <begin_vertex>',
      '#include <begin_vertex>\nworldPoint=(modelMatrix*instanceMatrix*vec4(position,1.)).xyz;');
    sh.fragmentShader='varying vec3 worldPoint;uniform sampler2D grain;\n'+sh.fragmentShader.replace(
      '#include <color_fragment>',`
        #include <color_fragment>
        vec2 faceUV=vec2(worldPoint.x+worldPoint.z,worldPoint.y);
        vec3 texel=texture2D(grain,faceUV*.235).rgb;
        diffuseColor.rgb*=.79+texel.r*.22+texel.g*.2;
      `);
  };
  const tiling=new T.MeshLambertMaterial();
  tiling.onBeforeCompile=sh=>{
    sh.uniforms.grain={value:noise};
    sh.vertexShader='varying vec2 tileUV;\n'+sh.vertexShader.replace('#include <begin_vertex>',
      '#include <begin_vertex>\ntileUV=uv*vec2(13.,29.);');
    sh.fragmentShader='varying vec2 tileUV;uniform sampler2D grain;\n'+sh.fragmentShader.replace(
      '#include <color_fragment>',`
        #include <color_fragment>
        vec2 t=tileUV;
        t.y+=mod(floor(t.x),2.)*.5;
        vec2 tile=fract(t);
        float shade=.85+.23*sin(tile.y*3.14159)-.26*(1.-smoothstep(.0,.13,tile.x));
        float tileColor=texture2D(grain,(floor(t)+.5)/256.).r;
        diffuseColor.rgb*=mix(1.,shade*(.77+.5*tileColor),1.-smoothstep(20.,59.,1./gl_FragCoord.w));
      `);
  };
  const roofTiles=new Batch(new T.BoxGeometry(),tiling);
  const box=new Batch(new T.BoxGeometry(),plaster);
  const pole=new Batch(new T.CylinderGeometry(.42,.52,1,7),solid);
  const stone=new Batch(new T.DodecahedronGeometry(.55),solid);
  const cone=new Batch(new T.ConeGeometry(.7,1,4,1,false,Math.PI/4),solid);
  const foliage=card('leaf'), pine=card('pine'),grass=card('grass'),flowers=card('flowers'), wild=card('wild');
  const batches=[box,roofTiles,pole,stone,cone,foliage,pine,grass,flowers,wild];
  const people=new Batch(new T.BoxGeometry(),solid);
  const heads=new Batch(new T.IcosahedronGeometry(.54,1),solid);
  const dynamic=new Batch(new T.BoxGeometry(),solid);
  // A soft contact shadow under trunks & buildings complements the near shadow map.
  const baleMaterial=new T.MeshLambertMaterial();
  baleMaterial.onBeforeCompile=sh=>{
    sh.uniforms.grain={value:noise};
    sh.vertexShader='varying vec3 bale;\n'+sh.vertexShader.replace('#include <begin_vertex>',
      '#include <begin_vertex>\nbale=position;');
    sh.fragmentShader='varying vec3 bale;uniform sampler2D grain;\n'+sh.fragmentShader.replace('#include <color_fragment>',`
      #include <color_fragment>
      float straw=texture2D(grain,vec2(bale.x+bale.z,bale.y)*.65).r;
      float ring=sin(86.*length(bale.xz)+3.*straw);
      diffuseColor.rgb*=.69+.61*straw+.17*ring;
    `);
  };
  const bales=new Batch(new T.CylinderGeometry(.5,.5,1,18),baleMaterial);
  batches.push(bales);
  const shadeData=new Uint8Array(64*64*4);
  for(let i=0;i<4096;i++){
    const dx=(i%64-31.5)/32,dz=(Math.floor(i/64)-31.5)/32;
    shadeData[i*4+3]=Math.floor(113*Math.max(0,1-dx*dx-dz*dz)**2);
  }
  const shadeTex=new T.DataTexture(shadeData,64,64);shadeTex.needsUpdate=true;
  const shade=new Batch(new T.PlaneGeometry(),new T.MeshBasicMaterial({map:shadeTex,transparent:true,depthWrite:false}),false,false);
  batches.push(shade);
  function shadow(x,z,w,d){
    const dx=(height(x+.5,z)-height(x-.5,z)),dz=height(x,z+.5)-height(x,z-.5);
    shade.put(x,height(x,z)+.043,z,w,d,1,0x000000,0,-Math.PI/2-Math.atan(dz),Math.atan(dx));
  }
  const pick=(rng,arr)=>arr[Math.floor(rng()*arr.length)];
  let npcs=[],barriers=[],mills=[],cx=Infinity,cz=Infinity;
  function blocked(x,z){
    for(const o of barriers){
      if(Math.abs(x-o.x)<o.w&&Math.abs(z-o.z)<o.d)return true;
    }
    return false;
  }
  function chalet(x,z,side,rng,tall,kind){
    const y=height(x,z),ry=-side*Math.PI/2;
    const w=5.1+rng()*1.7,d=5.4+rng()*1.6,h=tall?5.55:3.26;
    const body=pick(rng,[0xffedc4,0xffeddf,0xecc598,0xffdfaf,0xeccf9d,0xf2e5ce]);
    const roof=pick(rng,kind?[0x684d45,0x53545a,0x843d2d]:[0xb55434,0x9c4630,0xae5032,0x794435]);
    const trim=pick(rng,[0x316160,0x4f6342,0x82412e,0x375d66]);
    const timber=0x5c3626;
    function part(a,b,c,sx,sy,sz,col,roll=0){
      const batch=roll&&sz>2?roofTiles:box;
      batch.put(x-c*side,y+b,z+a*side,sx,sy,sz,col,ry,0,roll);
    }
    barriers.push({x,z,w:d/2+.38,d:w/2+.38});
    shadow(x,z,d*1.72,w*1.72);
    part(0,(h-.8)*.5,0,w,h+.8,d,body);
    part(0,-.17,0,w+.12,1,d+.12,0x95836b);
    part(0,h-.05,0,w+.16,.17,d+.18,timber);
    if(tall)part(0,2.95,0,w+.1,.16,d+.12,timber);
    for(const a of [-1,1]){
      for(const b of [-1,1])part(a*(w/2-.055),h/2,b*(d/2-.044),.16,h,.16,timber);
    }
    const slope=.72;
    for(let i=0;i<9;i++){
      part(0,h+i*w*slope/18,0,(.91-i/9)*w,w*slope/8,d-.02,body);
    }
    const run=w/2+.59;
    for(const sideRoof of [-1,1]){
      part(sideRoof*run/2,h+(w/2-run/2)*slope,0,run*Math.hypot(1,slope)+.16,.22,d+1.24,roof,-sideRoof*Math.atan(slope));
      part(sideRoof*run,h-.49,0,.14,.22,d+1.3,timber);
      for(const face of [-1,1]){
        part(sideRoof*run/2,h+(w/2-run/2)*slope-.065,face*(d/2+.6),run*Math.hypot(1,slope)+.1,.19,.15,timber,-sideRoof*Math.atan(slope));
      }
    }
    part(0,h+w*.36+.09,0,.24,.21,d+1.29,roof);
    part(-w*.24,h+1,-1,.59,3.8,.66,0xa05e45);
    part(-w*.24,h+2.9,-1,.76,.19,.78,0x653b2e);
    const front=d/2;
    // Keep silhouettes and large windows in distant settlements.
    if(Math.hypot(x-cx,z-cz)>86){
      for(const a of [-1,1]){
        part(a*w*.303,1.63,front+.05,1.32,1.36,.1,trim);
        for(const b of [-1,1])part(a*w/2,1.63,b*d*.224,.12,1.34,1.04,timber);
      }
      return;
    }
    part(0,1.15,front+.03,1.05,2.28,.13,trim);
    part(0,1.68,front+.108,.62,.65,.08,0x395055);
    part(.34,1,front+.16,.1,.1,.12,0xffd77e);
    part(0,.14,front+.37,1.6,.33,.79,0xb6a387);
    part(0,2.46,front+.26,1.66,.15,.86,timber);
    part(0,h+.66,front,.72,.72,.12,trim);
    for(const a of [-1,1]){
      for(let j=0;j<(tall?2:1);j++){
        const wx=a*w*.303,wy=1.65+j*2.53;
        part(wx,wy,front+.05,1.15,1.39,.13,0xfff2d6);
        part(wx,wy,front+.124,.94,1.18,.05,0x354854);
        part(wx,wy,front+.16,.062,1.2,.04,0xffefcf);
        part(wx,wy,front+.16,.98,.066,.04,0xffefcf);
        for(const b of [-1,1])part(wx+b*.754,wy,front+.073,.36,1.32,.08,trim);
        part(wx,wy-.72,front+.2,1.29,.22,.38,timber);
        part(wx,wy-.52,front+.25,1.24,.23,.33,0x4c732d);
        for(let l=-1;l<=1;l++)part(wx+.36*l,wy-.43,front+.39,.25,.23,.16,l?0xed5351:0xffae89);
        for(const b of [-1,1]){
          part(a*w/2,wy,b*d*.224,.12,1.34,1.04,timber);
          part(a*(w/2+.076),wy,b*d*.224,.064,1.12,.84,0x465b63);
          part(a*(w/2+.119),wy,b*d*.224,.04,.056,.84,0xffebcc);
          part(a*(w/2+.119),wy,b*d*.224,.04,1.12,.06,0xffebcc);
        }
      }
    }
  }
  function fence(x,z,length,angle){
    const dx=Math.cos(angle),dz=-Math.sin(angle),n=Math.ceil(length/2.3);
    const y0=height(x,z), y1=height(x+length*dx,z+length*dz);
    for(let i=0;i<=n;i++){
      const a=x+i*length*dx/n,b=z+i*length*dz/n;
      box.put(a,height(a,b)+.47,b,.145,1.23,.145,0x8e643e,angle);
    }
    for(const h of [.42,.87])
      box.put(x+dx*length/2,(y0+y1)/2+h,z+dz*length/2,length,.123,.082,0xb48b5e,angle,0,Math.atan((y1-y0)/length));
  }
  function mill(x,z,rng){
    const y=height(x,z);
    pole.put(x,y+3.1,z,4.35,7.3,4.35,0xf6e0bc);
    cone.put(x,y+8,z,4.8,3,4.8,0x8d4836,Math.PI/4);
    box.put(x,y+1,z+2.18,1.12,2.29,.21,0x624737);
    stone.put(x,y+6.5,z+2.46,.74,.74,.74,0x563f29);
    mills.push({x,y:y+6.5,z:z+2.55,offset:rng()*TAU});
    barriers.push({x,z,w:2.55,d:2.55});
  }
  function lamp(x,z){
    const y=height(x,z);
    pole.put(x,y+1.69,z,.13,3.68,.13,0x3d413b);
    pole.put(x,y+.28,z,.26,.7,.26,0x3d413b);
    box.put(x,y+3.49,z,.449,.1,.449,0x363b35);
    box.put(x,y+3.78,z,.328,.48,.328,0xffdc86);
    cone.put(x,y+4.16,z,.57,.34,.57,0x43403b);
    for(const a of [-.16,.16])for(const b of [-.16,.16])box.put(x+a,y+3.78,z+b,.044,.51,.044,0x423e32);
  }
  function bench(x,z,side){
    const y=height(x,z);
    box.put(x,y+.485,z,.56,.11,1.96,0x98603c);
    box.put(x+side*.26,y+.86,z,.087,.33,1.96,0xa86640);
    for(const a of [-.76,.76]){
      box.put(x+side*.23,y+.47,z+a,.085,1.12,.084,0x425048);
      box.put(x-side*.23,y+.205,z+a,.085,.56,.084,0x425048);
    }
  }
  function person(x,z,mode,side,rng){
    const shirt=pick(rng,[0xd87853,0x357c80,0xe0a941,0x7f659d,0xca6660,0x77a5b9,0xeee7d3]);
    const skin=pick(rng,[0xf1ba87,0xb97953,0xf3cb9c,0x905738]);
    const hair=pick(rng,[0x594030,0x412b24,0xbe874b,0x514031,0xbdafa3]);
    npcs.push({x,z,mode,side,shirt,skin,hair,t:rng()*100,hat:rng()>.48,pace:rng()*.3+.83});
  }
  function crossroads(i,j){
    const v=village(i,j),rng=random(i,j,93),style=rng()<.5;
    const X=i*SIZE,Z=j*SIZE;
    const sx=v.x+4.1,sz=v.z+4.4,sy=height(sx,sz);
    pole.put(sx,sy+1.22,sz,.17,2.8,.17,0x805736);
    for(const b of [-1,1]){
      box.put(sx+.23*b,sy+2.16+.19*b,sz,1.41,.295,.13,0xc49155,b*.25);
      box.put(sx+.92*b,sy+2.16+.19*b,sz-b*.21,.201,.201,.12,0xc49155,b*.25,0,.785);
    }
    if(!v.exists){
      mill(v.x+34,v.z-28,rng);
      for(const side of [-1,1]){
        const x=X+track(v.z+22)+side*7;
        fence(x,v.z+21,13,-Math.PI/2);
      }
      return;
    }
    for(const side of [-1,1]){
      for(const row of [-1,1]){
        const lots=2+Math.floor(rng()*2);
        for(let a=0;a<lots;a++){
          const z=v.z+row*(13+a*12);
          const x=X+track(z)+side*(10.9+rng()*1.34);
          if(Math.abs(road(x,z).dz)<6.4)continue;
          chalet(x,z,side,rng,(a===0||rng()<.28),style);
          if(a===1){
            const bx=X+track(z)+side*4.6;
            bench(bx,z,side);
            person(bx,z,'sit',side,rng);
          }
          if(a===0){
            const fx=X+track(z)+side*6.4;
            fence(fx,z-4.9,3.8,-Math.PI/2);
            person(fx-side*.78,z-2.85,'work',side,rng);
            for(let f=0;f<6;f++)flowers.put(fx-side*.26,height(fx,z-4+f*.55)+.293,z-4+f*.55,.76,.74,1,0xffffff,Math.PI/2);
          }
        }
        const lampZ=v.z+row*18;
        lamp(X+track(lampZ)+side*3.97,lampZ);
        person(X,v.z+row*(side===1?17:24),'walk',side,rng);
      }
    }
    mill(v.x-31,v.z-25,rng);
  }
  function animateNPCs(t,x0,z0){
    people.size=heads.size=dynamic.size=0;
    for(const p of npcs){
      const time=p.t+t*p.pace, walk=p.mode==="walk"||p.mode==="cross", sit=p.mode==='sit', work=p.mode==='work';
      let x=p.x,z=p.z,yaw=-p.side*Math.PI/2;
      if(p.mode==="cross"){
        x+=11*Math.sin(time*.107);
        z+=lane(x)+p.side*3.04;
        yaw=Math.atan2(.5,lane(x+.25)-lane(x-.25))+(Math.cos(time*.107)<0?Math.PI:0);
      }else if(walk){
        const d=Math.sin(time*.107);
        z+=11*d;
        x+=track(z)+p.side*3.04;
        yaw=Math.atan2(track(z+.25)-track(z-.25),.5)+(Math.cos(time*.107)<0?Math.PI:0);
      }else if(work)yaw+=Math.PI;
      if(Math.hypot(x0-x,z0-z)>76)continue;
      const y=height(x,z),co=Math.cos(yaw),si=Math.sin(yaw);
      const swing=walk?Math.sin(time*5.25)*.46:0;
      const hip=sit?.61:.9+Math.abs(swing)*.077;
      const bend=work?.34+.27*Math.sin(time*1.81):.02;
      function part(batch,a,b,c,w,h,d,col,rx=0){
        batch.put(x+co*a+si*c,y+b,z+co*c-si*a,w,h,d,col,yaw,rx);
      }
      const pants=0x35485a;
      const lean=Math.sin(bend),rise=Math.cos(bend);
      part(people,0,hip+.26*rise,lean*.26,.44,.6,.275,p.shirt,bend);
      part(heads,0,hip+.73*rise,lean*.73,.331,.422,.343,p.skin);
      part(heads,0,hip+.835*rise,lean*.73-.029,.365,.282,.37,p.hair);
      if(Math.hypot(x0-x,z0-z)<26){
        for(const side of [-1,1])
          part(people,side*.063,hip+.743*rise,.73*lean+.151,.028,.034,.024,0x372721,bend);
        part(people,0,hip+.69*rise,.73*lean+.163,.057,.058,.053,p.skin,bend);
      }
      if(p.hat)part(people,0,hip+.869*rise,lean*.73,.49,.055,.49,0xdda95f,bend);
      for(const side of [-1,1]){
        if(sit){
          part(people,side*.12,hip,.21,.17,.17,.51,pants);
          part(people,side*.12,hip-.25,.429,.153,.53,.152,pants);
        }else part(people,side*.117,hip-.41*Math.cos(swing),side*.4*Math.sin(swing),.164,.85,.18,pants,-side*swing);
        part(people,side*.117,sit?.1:hip-.81*Math.cos(swing),sit?.49:side*.8*Math.sin(swing)+.056,.18,.14,.286,0x372b24);
        const arm=work?.85+lean*.63:sit?.79:-side*swing;
        const upper=hip+.466*rise;
        part(people,side*.278,upper-.14*Math.cos(arm),lean*.46+.14*Math.sin(arm),.133,.347,.16,p.shirt,-arm);
        part(people,side*.278,upper-.422*Math.cos(arm),lean*.46+.422*Math.sin(arm),.11,.319,.117,p.skin,-arm);
        if(work && side===1){
          part(people,.28,.66,1.04+lean*.33,.043,1.4,.046,0x865535,-.29);
          part(people,.28,.065,.855+lean*.33,.34,.11,.08,0x444843);
        }
      }
    }
    // Swallows circle over the fields, with staggered wing beats.
    for(let i=0;i<8;i++){
      const a=t*.104+i*.093,beat=Math.sin(t*5.7+i*2.7)*.53+.15;
      const r=37+Math.cos(i*49)*6;
      const x=x0+r*Math.sin(a),z=z0-r*Math.cos(a),y=10+i*.53+Math.sin(t*.66+i)*.58;
      dynamic.put(x,y,z,.32,.073,.085,0x453e36,-a);
      for(const wing of [-1,1]){
        dynamic.put(x+wing*.166*Math.sin(-a),y+.16*Math.sin(beat),z+wing*.166*Math.cos(a),
          .099,.037,.39,0x413b35,-a,-wing*beat);
      }
    }
    for(const m of mills){
      for(let i=0;i<4;i++){
        const a=t*.39+i*Math.PI/2+m.offset;
        dynamic.put(m.x+Math.cos(a)*2.34,m.y+Math.sin(a)*2.34,m.z,4.68,.144,.15,0x754f34,0,0,a);
        dynamic.put(m.x+Math.cos(a)*3-.364*Math.sin(a),m.y+Math.sin(a)*3+.364*Math.cos(a),m.z,3.06,.64,.075,0xffedc1,0,0,a);
      }
    }
    people.upload();heads.upload();dynamic.upload();
  }
  function tree(x,z,rng,evergreen,distance){
    const y=height(x,z),h=5.1+rng()*5.4;
    pole.put(x,y+h*.242,z,h*.054,h*.553,h*.057,0x684933);
    if(distance<63)shadow(x,z,4.2,4.2);
    if(distance<59)barriers.push({x,z,w:h*.026+.25,d:h*.026+.25});
    if(evergreen){
      const tint=pick(rng,[0x548156,0x719649,0x4b7757,0x5e8646]);
      for(let j=0;j<3;j++)
        pine.put(x,y+h*.595,z,h*.712,h*1.14,1,tint,j*1.047);
    }else{
      const tint=pick(rng,[0x9dbd44,0x8db642,0x6ba34a,0xb4bf45,0x81b039,0x659435,0xccb543]);
      for(let j=0;j<4;j++){
        const a=j*2.39, b=h*.16;
        const u=x+b*Math.cos(a),v=z+b*Math.sin(a);
        const center=y+h*(.566+j*.08);
        if(distance<60)pole.put((x+u)/2,y+h*(.46+j*.04),(z+v)/2,.18,h*.37,.18,0x644232,-a,0,-.52);
        for(let l=0;l<(distance>89?1:2);l++)
          foliage.put(u,center,v,h*.524,h*.49,1,tint,a+l*1.57,.13*(l?1:-1),j*.22);
      }
    }
  }
  function tuft(x,z,rng,isFlower,dist){
    const batch=isFlower?(rng()>.44?flowers:wild):grass;
    const h=(isFlower?.46:.23)*(.64+rng()*.92);
    const y=height(x,z)+h*.41,angle=rng()*3;
    const tint=isFlower?0xffffff:pick(rng,[0xfff9cd,0xeeffb9,0xffffd4,0xffe591]);
    for(let i=0;i<(dist<22?2:1);i++)batch.put(x,y,z,h*(isFlower?1.38:2.2),h,1,tint,angle+i*1.57);
  }
  function populate(x,z){
    for(const b of batches)b.size=0;
    barriers=[];npcs=[];mills=[];
    alignTerrain(x,z);
    for(let i=Math.round(x/SIZE)-1;i<=Math.round(x/SIZE)+1;i++)
      for(let j=Math.round(z/SIZE)-1;j<=Math.round(z/SIZE)+1;j++){
        if(Math.hypot(i*SIZE-x,j*SIZE-z)<193)crossroads(i,j);
      }
    // Work in seeded 20 m cells. Only the active neighbourhood lives in memory.
    for(let i=x/20-7;i<=x/20+6;i++)for(let j=z/20-7;j<=z/20+6;j++){
      const u=i*20,v=j*20;
      const dist=Math.hypot(u+10-x,v+10-z);
      if(dist>134)continue;
      const rng=random(i,j,73);
      const field=random(Math.floor(i/3),Math.floor(j/3),117)()>.715;
      const forest=field?0:.55+.28*Math.sin(u*.052+v*.035)+.21*Math.sin(v*.04-u*.029);
      const conifers=Math.sin(u*.028+v*.027)>.27;
      if(field){
        const hay=random(i,j,725);
        for(let n=0;n<2;n++){
          const a=u+4+hay()*12,b=v+4+hay()*12;
          const r=road(a,b);
          if(Math.min(Math.abs(r.dx),Math.abs(r.dz))<8 || (Math.abs(r.dx)<20&&Math.abs(r.dz)<46))continue;
          const yaw=hay()*.33+.67;
          bales.put(a,height(a,b)+.68,b,1.46,1.65,1.46,0xe3ad49,yaw,Math.PI/2);
          if(dist<66){shadow(a,b,3.8,3.8);barriers.push({x:a,z:b,w:.91,d:.91});}
        }
      }
      for(let n=0;n<1+forest**2*9;n++){
        const a=u+rng()*20,b=v+rng()*20;
        const r=road(a,b);
        if(Math.min(Math.abs(r.dx),Math.abs(r.dz))<4.64)continue;
        if(Math.abs(r.dx)<19&&Math.abs(r.dz)<45&&village(Math.round(a/SIZE),Math.round(b/SIZE)).exists)continue;
        if(blocked(a,b))continue;
        tree(a,b,random(i,j,510+n),conifers||rng()<.22,dist);
      }
      if(dist>75)continue;
      for(let n=0;n<5;n++){
        const a=u+rng()*20,b=v+rng()*20;
        const r=road(a,b);
        if(Math.min(Math.abs(r.dx),Math.abs(r.dz))<3.6)continue;
        const k=.23+rng()*.86;
        stone.put(a,height(a,b)+k*.13,b,k,k*.87,k*1.4,pick(rng,[0x958e77,0x97a353,0x90a443,0x688d42]),rng()*3,.23,.5);
      }
      if(dist>56)continue;
      const green=random(i,j,230);
      for(let n=0;n<79;n++){
        const a=u+green()*20,b=v+green()*20;
        const r=road(a,b);
        if(Math.min(Math.abs(r.dx),Math.abs(r.dz))>2.73)
          tuft(a,b,random(i,j,811+n),n%5===0,dist);
      }
    }
    // Mixed verges, roadside walkers and pasture fences, even between villages.
    for(let axis=0;axis<2;axis++){
      const along=axis?x:z, across=axis?z:x, row=Math.round(across/SIZE);
      const origin=row*SIZE;
      if(Math.abs(origin-across)>78)continue;
      for(let j=Math.floor(along/20)-4;j<=Math.floor(along/20)+4;j++){
        const rng=random(row,j,179+axis);
        const t=j*20;
        const gap=Math.abs(t-SIZE*Math.round(t/SIZE));
        if(gap>47&&rng()>.26){
          if(!axis)person(origin,t,'walk',rng()>.5?1:-1,rng);
          else person(t,origin,'cross',rng()>.5?1:-1,rng);
        }
        if(gap>48&&rng()>.32){
          const sign=rng()>.5?1:-1;
          const path=axis?lane:track, a=path(t),b=path(t+13);
          const f=origin+a+sign*5.7;
          fence(axis?t:f,axis?f:t,Math.hypot(13,b-a),axis?-Math.atan2(b-a,13):-Math.atan2(13,b-a));
        }
        for(let n=0;n<50;n++){
          const k=t+rng()*20;
          const f=origin+(axis?lane(k):track(k))+(rng()>.5?1:-1)*(2.68+rng()**2*1.83);
          const a=axis?k:f,b=axis?f:k;
          if(Math.hypot(a-x,b-z)>61)continue;
          const r=road(a,b);
          if(Math.min(Math.abs(r.dx),Math.abs(r.dz))<2.61)continue;
          tuft(a,b,random(j,n,413+axis),n%4===0,Math.hypot(a-x,b-z));
        }
      }
    }
    for(const b of batches)b.upload();
  }

  // A separate handlebar camera keeps metalwork clear of near clipping.
  const cockpit=new T.Scene(),eye=new T.PerspectiveCamera(63,1,.02,3);
  const bar=new T.Group();
  cockpit.add(bar,new T.HemisphereLight(0xfff5dc,0xa79473,1.9));
  const glint=new T.DirectionalLight(0xffecbc,3.55);
  glint.position.set(-2,3,1);cockpit.add(glint);
  const steel=new T.MeshPhongMaterial({color:0xbac7c7,specular:0xffffff,shininess:67});
  const black=new T.MeshPhongMaterial({color:0x263336,specular:0x718283,shininess:28});
  const brass=new T.MeshPhongMaterial({color:0xe4a740,specular:0xfff1ba,shininess:44});
  const leather=new T.MeshPhongMaterial({color:0x864525,specular:0x87674c,shininess:35});
  const frame=new T.MeshPhongMaterial({color:0x388b80,shininess:58});
  const materials=[steel,black,brass,leather,frame];
  function mount(geo,mat,x=0,y=0,z=0){
    const mesh=new T.Mesh(geo,materials[mat]);mesh.position.set(x,y,z);bar.add(mesh);return mesh;
  }
  function tube(points,r,mat){
    return mount(new T.TubeGeometry(new T.CatmullRomCurve3(points.map(p=>new V(...p))),Math.max(3,points.length*4),r,10,false),mat);
  }
  tube([[0,-.51,-.555],[0,-.262,-.637]],.033,4);
  tube([[0,-.318,-.62],[0,-.226,-.648]],.021,0);
  tube([[0,-.269,-.61],[0,-.26,-.555]],.024,1);
  tube([[-.367,-.209,-.449],[-.23,-.216,-.502],[-.144,-.26,-.554],[0,-.26,-.555],[.144,-.26,-.554],[.23,-.216,-.502],[.367,-.209,-.449]],.014,0);
  tube([[-.035,-.26,-.555],[.035,-.26,-.555]],.023,4);
  for(const s of [-1,1]){
    const grip=d=>[d*s,-.218+(d-.23)*.055,-.504+(d-.23)*.402];
    tube([grip(.23),grip(.39)],.024,3);
    for(let i=0;i<10;i++)tube([grip(.248+i*.014),grip(.25+i*.014)],.0246,1);
    for(const d of [.225,.383])tube([grip(d),grip(d+.012)],.0252,2);
    tube([grip(.207),grip(.227)],.024,1);
    tube([grip(.214),[.231*s,-.225,-.579],[.287*s,-.218,-.567],[.348*s,-.213,-.551]],.008,1);
    tube([[.226*s,-.224,-.57],[.134*s,-.204,-.708],[-.034*s,-.259,-.727],[-.023*s,-.44,-.632]],.0033,1);
    tube([[.177*s,-.241,-.535],[.147*s,-.257,-.551]],.017,1);
  }
  tube([[-.157,-.228,-.543],[-.157,-.178,-.543]],.006,1);
  const bell=mount(new T.SphereGeometry(.035,24,12),2,-.157,-.19,-.543);
  bell.scale.y=.74;
  tube([[-.19,-.184,-.54],[-.205,-.17,-.515]],.005,1);
  const lampCap=mount(new T.CylinderGeometry(.025,.025,.048,16),1,0,-.223,-.651);
  lampCap.rotation.x=Math.PI/2;
  const pollenGeo=new T.BufferGeometry();
  const dust=Array.from({length:170},()=>[Math.random()*34-17,Math.random()*4,Math.random()*34-17]).flat();
  pollenGeo.setAttribute('position',new T.Float32BufferAttribute(dust,3));
  const pollen=new T.Points(pollenGeo,new T.PointsMaterial({color:0xfff2ae,size:.029,transparent:true,opacity:.73,depthWrite:false}));
  scene.add(pollen);
  let width=0,quality=1;
  function resize(scale=quality){
    quality=scale;
    const w=innerWidth,h=innerHeight;
    width=w;
    const pixelRatio=Math.min(devicePixelRatio,Math.sqrt(1500000/(w*h)))*quality;
    renderer.setPixelRatio(pixelRatio);renderer.setSize(w,h,false);
    camera.aspect=eye.aspect=w/h;
    camera.fov=clamp(107/camera.aspect,54,75);
    eye.fov=63;
    camera.updateProjectionMatrix();eye.updateProjectionMatrix();
  }
  resize();
  window.addEventListener('resize',()=>resize());
  renderer.autoClear=false;
  let roll=0,bob=0,pitch=0;
  function render(t,dt,riding){
    const {x,z,heading,speed,turn}=state;
    const cellX=Math.round(x/20)*20,cellZ=Math.round(z/20)*20;
    if(cellX!==cx||cellZ!==cz){
      cx=cellX;cz=cellZ;populate(cx,cz);
    }
    if(innerWidth!==width)resize();
    const f=Math.min(1,Math.abs(speed)/5),sx=Math.sin(heading),sz=-Math.cos(heading);
    const y=height(x,z);
    bob+=dt*speed*1.35;
    roll+=(-turn*f*.086-roll)*(1-Math.exp(-dt*5));
    pitch+=((height(x+sx*2,z+sz*2)-y)*.28-pitch)*(1-Math.exp(-dt*4));
    camera.position.set(x,y+1.65+Math.sin(bob*2)*f*.014,z);
    camera.rotation.set(-.042+pitch,-heading,roll+Math.sin(bob)*.004*f,'YXZ');
    sky.position.copy(camera.position);alps.position.set(x,-2,z);
    skyMat.uniforms.clock.value=t;
    pollen.position.set(x,y+.28*Math.sin(t*.63),z);
    pollen.rotation.y=t*.022;
    sunlight.target.position.set(x+sx*10,y,z+sz*10);
    sunlight.position.copy(sunlight.target.position).addScaledVector(sunDir,59);
    sunlight.castShadow=state.shadows;
    animateNPCs(t,x,z);
    renderer.clear();
    renderer.render(scene,camera);
    if(riding){
      renderer.clearDepth();
      frame.color.set(Ride.bikes[state.bike].color);
      leather.color.set([0x864525,0x743c1f,0x253037,0x432829][state.bike]);
      bar.rotation.set(Math.sin(bob*2)*f*.007,-turn*.18,turn*.034+Math.sin(bob)*f*.008);
      bar.position.y=-.012+Math.sin(bob)*.004*f;
      renderer.render(cockpit,eye);
    }
  }
  return {render,blocked,resize,renderer};
}
