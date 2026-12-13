'use strict';
/* Sonnenpfad – gemütliches Open-World-Fahrradspiel (Three.js r158, WebGL) */
const T = THREE;

// ---------------------------------------------------------------- Hilfen
const lerp = (a, b, t) => a + (b - a) * t;
const clamp = (v, a, b) => Math.max(a, Math.min(b, v));
const smooth = (e0, e1, x) => { const t = clamp((x - e0) / (e1 - e0), 0, 1); return t * t * (3 - 2 * t); };
function hash2(x, y, s) {
  let h = Math.imul(x | 0, 374761393) ^ Math.imul(y | 0, 668265263) ^ Math.imul((s | 0) + 1, 1442695041) ^ 0x5bd1e995;
  h = Math.imul(h ^ (h >>> 13), 1274126177); h ^= h >>> 16;
  return (h >>> 0) / 4294967296;
}
function vnoise(x, y, s) {
  const xi = Math.floor(x), yi = Math.floor(y), xf = x - xi, yf = y - yi;
  const u = xf * xf * (3 - 2 * xf), v = yf * yf * (3 - 2 * yf);
  const a = hash2(xi, yi, s), b = hash2(xi + 1, yi, s), c = hash2(xi, yi + 1, s), d = hash2(xi + 1, yi + 1, s);
  const ab = a + (b - a) * u, cd = c + (d - c) * u;
  return ab + (cd - ab) * v;
}
function fbm(x, y, o, s) { let sum = 0, amp = 0.5, f = 1, n = 0; for (let i = 0; i < o; i++) { sum += amp * vnoise(x * f, y * f, s + i * 17); n += amp; amp *= 0.5; f *= 2.03; } return sum / n; }
function rng(seed) { let s = seed >>> 0 || 1; return () => { s = Math.imul(s ^ (s >>> 15), 2246822507) + 0x9e3779b9 >>> 0; s ^= s >>> 13; return (s >>> 0) / 4294967296; }; }
const srgb = (hex) => new T.Color(hex);

// ---------------------------------------------------------------- Welt-Funktionen
const WATER = -6, CH = 64, SEG = 32, RAD = 3, VC = 240;
let P_SURF = 0, P_FLAT = 0, VD = 1e9, VK = 0;

function pathField(x, z) { return vnoise(x * 0.0042, z * 0.0042, 7) * 0.72 + vnoise(x * 0.011, z * 0.011, 8) * 0.28; }
function pathCalc(x, z) {
  const e = 0.7, n = pathField(x, z);
  const gx = (pathField(x + e, z) - n) / e, gz = (pathField(x, z + e) - n) / e;
  const d = Math.abs(n - 0.5) / (Math.sqrt(gx * gx + gz * gz) + 1e-6);
  P_SURF = 1 - smooth(1.3, 2.4, d);
  P_FLAT = 1 - smooth(2.0, 7.0, d);
}
function hillsH(x, z) {
  const h = fbm(x * 0.0035, z * 0.0035, 3, 1);
  const m = Math.max(0, fbm(x * 0.0012 + 40, z * 0.0012 - 20, 3, 2) - 0.52);
  return (h - 0.5) * 36 + m * m * 900;
}

const PREF = ['Linden', 'Birken', 'Eichen', 'Sonnen', 'Mühl', 'Rosen', 'Wiesen', 'Tannen', 'Buchen', 'Holler', 'Klee', 'Ahorn', 'Weiden', 'Erlen', 'Fichten', 'Brunn'];
const SUFF = ['au', 'bach', 'feld', 'hausen', 'dorf', 'tal', 'heim', 'rode', 'wald', 'berg', 'hof', 'winkel'];
const vcache = new Map();
function villageCell(cx, cz) {
  const key = cx + ',' + cz;
  let v = vcache.get(key);
  if (v !== undefined) return v;
  v = null;
  if (hash2(cx, cz, 99) < 0.6) {
    let best = -1, bx = 0, bz = 0;
    for (let i = 0; i < 16; i++) {
      const x = (cx + 0.2 + 0.6 * hash2(cx, cz, 100 + i)) * VC, z = (cz + 0.2 + 0.6 * hash2(cx, cz, 200 + i)) * VC;
      pathCalc(x, z);
      const s = P_SURF - Math.abs(hillsH(x, z) - 6) * 0.01;
      if (s > best) { best = s; bx = x; bz = z; }
    }
    const hh = hillsH(bx, bz);
    if (hh > WATER + 2 && hh < 45) {
      v = { key, x: bx, z: bz, h: hh, r: 30, seed: (hash2(cx, cz, 5) * 1e9) | 0,
        name: PREF[(hash2(cx, cz, 11) * PREF.length) | 0] + SUFF[(hash2(cx, cz, 12) * SUFF.length) | 0],
        built: false, colliders: [] };
    }
  }
  vcache.set(key, v);
  return v;
}
function nearestVillage(x, z) {
  const cx = Math.floor(x / VC), cz = Math.floor(z / VC);
  let best = null, bd = 1e9;
  for (let i = -1; i <= 1; i++) for (let j = -1; j <= 1; j++) {
    const v = villageCell(cx + i, cz + j);
    if (v) { const d = Math.hypot(x - v.x, z - v.z); if (d < bd) { bd = d; best = v; } }
  }
  VD = bd;
  return best;
}
function heightAt(x, z) {
  const v = nearestVillage(x, z);
  let h = hillsH(x, z);
  pathCalc(x, z);
  h += (fbm(x * 0.045, z * 0.045, 2, 3) - 0.5) * 1.8 * (1 - P_FLAT);
  if (P_FLAT > 0) h = lerp(h, Math.max(h, WATER + 0.8), P_FLAT);
  VK = 0;
  if (v && VD < v.r + 16) { VK = 1 - smooth(v.r * 0.75, v.r + 16, VD); h = lerp(h, v.h, VK); }
  return h;
}

// ---------------------------------------------------------------- Renderer & Szene
const renderer = new T.WebGLRenderer({ antialias: true, powerPreference: 'high-performance' });
let pixelRatio = Math.min(window.devicePixelRatio || 1, 1.6);
renderer.setPixelRatio(pixelRatio);
renderer.setSize(innerWidth, innerHeight);
renderer.toneMapping = T.ACESFilmicToneMapping;
renderer.toneMappingExposure = 0.95;
renderer.shadowMap.enabled = true;
renderer.shadowMap.type = T.PCFSoftShadowMap;
document.body.prepend(renderer.domElement);

const scene = new T.Scene();
const camera = new T.PerspectiveCamera(62, innerWidth / innerHeight, 0.1, 1200);
const SUN_DIR = new T.Vector3(-0.55, 0.42, 0.72).normalize();
const HORIZON = srgb(0xd3e2ea), ZENITH = srgb(0x4a82c4), GROUNDC = srgb(0x93a08c), SUNC = srgb(0xffd9a0);
scene.fog = new T.Fog(HORIZON.clone(), 70, 215);

function makeSky(radius) {
  const mat = new T.ShaderMaterial({
    side: T.BackSide, depthWrite: false, fog: false,
    uniforms: { sunDir: { value: SUN_DIR }, zenith: { value: ZENITH }, horizon: { value: HORIZON }, ground: { value: GROUNDC }, sunColor: { value: SUNC } },
    vertexShader: 'varying vec3 vDir; void main(){ vDir = position; vec4 p = projectionMatrix * viewMatrix * modelMatrix * vec4(position,1.0); gl_Position = p.xyww; }',
    fragmentShader: `uniform vec3 sunDir, zenith, horizon, ground, sunColor; varying vec3 vDir;
      void main(){ vec3 d = normalize(vDir); float y = d.y;
        vec3 col = mix(horizon, zenith, pow(max(y,0.0), 0.5));
        col = mix(col, ground, smoothstep(0.0, -0.2, y));
        float s = max(dot(d, sunDir), 0.0);
        col += sunColor * (pow(s, 5.0) * 0.28 + pow(s, 60.0) * 0.6);
        col += sunColor * smoothstep(0.99935, 0.9997, s) * 10.0;
        gl_FragColor = vec4(col, 1.0);
        #include <tonemapping_fragment>
        #include <colorspace_fragment>
      }`
  });
  return new T.Mesh(new T.SphereGeometry(radius, 32, 16), mat);
}
const sky = makeSky(1000);
sky.frustumCulled = false;
scene.add(sky);
{ // Umgebungslicht aus dem Himmel (realistische Reflexionen)
  const pm = new T.PMREMGenerator(renderer);
  const envScene = new T.Scene(); envScene.add(makeSky(50));
  scene.environment = pm.fromScene(envScene, 0.04).texture;
}
const hemi = new T.HemisphereLight(0xbcd6ff, 0x5a5236, 0.45);
scene.add(hemi);
const sun = new T.DirectionalLight(0xffe6c4, 3.1);
sun.castShadow = true;
sun.shadow.mapSize.set(2048, 2048);
Object.assign(sun.shadow.camera, { left: -55, right: 55, top: 55, bottom: -55, near: 1, far: 320 });
sun.shadow.bias = -0.0004; sun.shadow.normalBias = 0.05;
scene.add(sun, sun.target);

const water = new T.Mesh(new T.PlaneGeometry(900, 900), new T.MeshStandardMaterial({ color: 0x1b4656, roughness: 0.05, metalness: 0.1, transparent: true, opacity: 0.86 }));
water.rotation.x = -Math.PI / 2;
water.receiveShadow = true;
scene.add(water);

// ---------------------------------------------------------------- Geteilte Geometrien & Materialien
const shared = (g) => { g.userData.shared = true; return g; };
function blobGeo(detail, seed) {
  const g = new T.IcosahedronGeometry(1, detail), p = g.attributes.position, v = new T.Vector3();
  for (let i = 0; i < p.count; i++) {
    v.fromBufferAttribute(p, i);
    const k = 1 + (vnoise(v.x * 2.2 + seed, v.y * 2.2 + v.z * 1.7, seed) - 0.5) * 0.55;
    p.setXYZ(i, v.x * k, v.y * k, v.z * k);
  }
  g.computeVertexNormals();
  return g;
}
function tuftGeo() {
  const pos = [], col = [], nor = [], base = srgb(0x35621e), tip = srgb(0xa9c255), r = rng(7);
  for (let b = 0; b < 7; b++) {
    const a = r() * Math.PI, ox = (r() - 0.5) * 0.3, oz = (r() - 0.5) * 0.3, h = 0.3 + r() * 0.4, w = 0.05, ln = (r() - 0.5) * 0.3;
    const cx = Math.cos(a) * w, cz = Math.sin(a) * w;
    pos.push(ox - cx, 0, oz - cz, ox + cx, 0, oz + cz, ox + ln, h, oz + ln * 0.6);
    col.push(base.r, base.g, base.b, base.r, base.g, base.b, tip.r, tip.g, tip.b);
    nor.push(0, 1, 0, 0, 1, 0, 0, 1, 0);
  }
  const g = new T.BufferGeometry();
  g.setAttribute('position', new T.Float32BufferAttribute(pos, 3));
  g.setAttribute('color', new T.Float32BufferAttribute(col, 3));
  g.setAttribute('normal', new T.Float32BufferAttribute(nor, 3));
  return g;
}
const GEO = {
  trunk: shared(new T.CylinderGeometry(0.13, 0.24, 2.6, 7).translate(0, 1.3, 0)),
  crown: shared(blobGeo(2, 3).scale(2.0, 1.8, 2.0).translate(0, 3.8, 0)),
  pineTrunk: shared(new T.CylinderGeometry(0.12, 0.22, 2.0, 6).translate(0, 1.0, 0)),
  pineA: shared(new T.ConeGeometry(2.0, 4.2, 9).translate(0, 3.4, 0)),
  pineB: shared(new T.ConeGeometry(1.4, 3.2, 9).translate(0, 5.6, 0)),
  birchTrunk: shared(new T.CylinderGeometry(0.09, 0.14, 3.6, 6).translate(0, 1.8, 0)),
  birchCrown: shared(blobGeo(2, 9).scale(1.25, 1.9, 1.25).translate(0, 4.4, 0)),
  rock: shared(blobGeo(1, 21)),
  tuft: shared(tuftGeo()),
  flower: shared(new T.IcosahedronGeometry(0.075, 0).translate(0, 0.32, 0)),
  box: shared(new T.BoxGeometry(1, 1, 1)),
  cyl: shared(new T.CylinderGeometry(1, 1, 1, 10)),
  sphere: shared(new T.SphereGeometry(1, 14, 10)),
};
const MAT = {
  terrain: new T.MeshStandardMaterial({ vertexColors: true, roughness: 0.96 }),
  bark: new T.MeshStandardMaterial({ color: 0x5a4332, roughness: 0.95 }),
  birch: new T.MeshStandardMaterial({ color: 0xe8e4dc, roughness: 0.8 }),
  leaf: new T.MeshStandardMaterial({ color: 0xffffff, roughness: 0.85 }),
  rock: new T.MeshStandardMaterial({ color: 0x8a8580, roughness: 0.9 }),
  grass: new T.MeshStandardMaterial({ vertexColors: true, roughness: 0.9, side: T.DoubleSide }),
  flower: new T.MeshStandardMaterial({ color: 0xffffff, roughness: 0.6 }),
  glass: new T.MeshStandardMaterial({ color: 0x2a3a48, roughness: 0.08, metalness: 0.4 }),
  wood: new T.MeshStandardMaterial({ color: 0x6b4a2f, roughness: 0.85 }),
  darkwood: new T.MeshStandardMaterial({ color: 0x4a3322, roughness: 0.9 }),
  stone: new T.MeshStandardMaterial({ color: 0x9a948a, roughness: 0.95 }),
  soil: new T.MeshStandardMaterial({ color: 0x5a3f2a, roughness: 1 }),
  crop: new T.MeshStandardMaterial({ color: 0x5f8f33, roughness: 0.8 }),
  hay: new T.MeshStandardMaterial({ color: 0xd8b860, roughness: 0.9 }),
};
const windTime = { value: 0 };
MAT.grass.onBeforeCompile = (sh) => {
  sh.uniforms.uTime = windTime;
  sh.vertexShader = 'uniform float uTime;\n' + sh.vertexShader.replace('#include <begin_vertex>',
    `#include <begin_vertex>
     #ifdef USE_INSTANCING
       float ph = instanceMatrix[3].x * 0.35 + instanceMatrix[3].z * 0.27;
     #else
       float ph = 0.0;
     #endif
     transformed.x += sin(uTime * 1.6 + ph) * 0.09 * position.y;
     transformed.z += cos(uTime * 1.3 + ph) * 0.06 * position.y;`);
};
const matCache = new Map();
function stdMat(hex, rough = 0.85) { const k = hex + ':' + rough; if (!matCache.has(k)) matCache.set(k, new T.MeshStandardMaterial({ color: hex, roughness: rough })); return matCache.get(k); }

function mesh(geo, mat, x, y, z, sx, sy, sz, parent) {
  const m = new T.Mesh(geo, mat);
  m.position.set(x, y, z); m.scale.set(sx, sy, sz);
  m.castShadow = true; m.receiveShadow = true;
  if (parent) parent.add(m);
  return m;
}
const _Y = new T.Vector3(0, 1, 0), _d = new T.Vector3();
function placeTube(m, a, b, r) {
  _d.subVectors(b, a); const len = _d.length() || 1e-4;
  m.position.addVectors(a, b).multiplyScalar(0.5);
  m.quaternion.setFromUnitVectors(_Y, _d.multiplyScalar(1 / len));
  m.scale.set(r, len, r);
}
function tube(a, b, r, mat, parent) { const m = mesh(GEO.cyl, mat, 0, 0, 0, 1, 1, 1, parent); placeTube(m, a, b, r); return m; }
const V = (x, y, z) => new T.Vector3(x, y, z);

// ---------------------------------------------------------------- Terrain-Farben
const C = {
  grassA: srgb(0x4f7a2a), grassB: srgb(0x6e8f33), dry: srgb(0xa59a52), sand: srgb(0xcbb98d), rock: srgb(0x7d7770),
  snow: srgb(0xf2f4f7), dirt: srgb(0x9a7f5a), dirt2: srgb(0x86704f), plaza: srgb(0xa58f6c), forest: srgb(0x3e5f23),
};
const tmpC = new T.Color();
function mixC(out, c, k) { out.r += (c.r - out.r) * k; out.g += (c.g - out.g) * k; out.b += (c.b - out.b) * k; }

// ---------------------------------------------------------------- Chunks
const chunks = new Map();
const npcs = [];

function instanced(geo, mat, list, colors, shadow = true) {
  if (!list.length) return null;
  const im = new T.InstancedMesh(geo, mat, list.length);
  for (let i = 0; i < list.length; i++) { im.setMatrixAt(i, list[i]); if (colors) im.setColorAt(i, colors[i]); }
  im.instanceMatrix.needsUpdate = true;
  if (colors && im.instanceColor) im.instanceColor.needsUpdate = true;
  im.castShadow = shadow; im.receiveShadow = true;
  if (im.computeBoundingSphere) im.computeBoundingSphere(); else im.frustumCulled = false;
  return im;
}
const _m = new T.Matrix4(), _q = new T.Quaternion(), _s = new T.Vector3(), _p = new T.Vector3(), _e = new T.Euler();
function mat4(x, y, z, ry, s, sy) { _e.set(0, ry, 0); _q.setFromEuler(_e); _p.set(x, y, z); _s.set(s, sy || s, s); return new T.Matrix4().compose(_p, _q, _s); }

function buildChunk(cx, cz) {
  const key = cx + ',' + cz, group = new T.Group(), ox = cx * CH, oz = cz * CH, st = CH / SEG, G = SEG + 3;
  const hs = new Float32Array(G * G);
  const N = (SEG + 1) * (SEG + 1), pos = new Float32Array(N * 3), nor = new Float32Array(N * 3), col = new Float32Array(N * 3);
  const surf = new Float32Array(N), vdist = new Float32Array(N);
  for (let j = 0; j < G; j++) for (let i = 0; i < G; i++) {
    const x = ox + (i - 1) * st, z = oz + (j - 1) * st;
    hs[j * G + i] = heightAt(x, z);
    if (i >= 1 && j >= 1 && i <= SEG + 1 && j <= SEG + 1) { const k = (j - 1) * (SEG + 1) + (i - 1); surf[k] = P_SURF; vdist[k] = VD; }
  }
  const nv = new T.Vector3();
  for (let j = 0; j <= SEG; j++) for (let i = 0; i <= SEG; i++) {
    const k = j * (SEG + 1) + i, gi = (j + 1) * G + (i + 1), x = ox + i * st, z = oz + j * st, h = hs[gi];
    pos[k * 3] = x; pos[k * 3 + 1] = h; pos[k * 3 + 2] = z;
    nv.set(hs[gi - 1] - hs[gi + 1], 2 * st, hs[gi - G] - hs[gi + G]).normalize();
    nor[k * 3] = nv.x; nor[k * 3 + 1] = nv.y; nor[k * 3 + 2] = nv.z;
    tmpC.copy(C.grassA); mixC(tmpC, C.grassB, fbm(x * 0.03, z * 0.03, 2, 5));
    mixC(tmpC, C.dry, smooth(0.58, 0.78, vnoise(x * 0.008, z * 0.008, 6)) * 0.55);
    mixC(tmpC, C.forest, smooth(0.5, 0.7, fbm(x * 0.006, z * 0.006, 2, 30)) * 0.5);
    if (h < WATER + 1.6) mixC(tmpC, C.sand, smooth(WATER + 1.6, WATER + 0.4, h));
    mixC(tmpC, C.rock, smooth(0.86, 0.72, nv.y));
    if (h > 55 && nv.y > 0.7) mixC(tmpC, C.snow, smooth(55, 68, h));
    if (surf[k] > 0) { const d = vnoise(x * 0.4, z * 0.4, 44); tmpC.lerp(d > 0.5 ? C.dirt : C.dirt2, surf[k] * 0.95); }
    if (vdist[k] < 12) mixC(tmpC, C.plaza, smooth(12, 7, vdist[k]) * 0.9);
    col[k * 3] = tmpC.r; col[k * 3 + 1] = tmpC.g; col[k * 3 + 2] = tmpC.b;
  }
  const idx = new (N > 65535 ? Uint32Array : Uint16Array)(SEG * SEG * 6);
  let n = 0;
  for (let j = 0; j < SEG; j++) for (let i = 0; i < SEG; i++) {
    const a = j * (SEG + 1) + i, b = a + 1, c = a + SEG + 1, d = c + 1;
    idx[n++] = a; idx[n++] = c; idx[n++] = b; idx[n++] = b; idx[n++] = c; idx[n++] = d;
  }
  const geo = new T.BufferGeometry();
  geo.setAttribute('position', new T.BufferAttribute(pos, 3));
  geo.setAttribute('normal', new T.BufferAttribute(nor, 3));
  geo.setAttribute('color', new T.BufferAttribute(col, 3));
  geo.setIndex(new T.BufferAttribute(idx, 1));
  geo.computeBoundingSphere();
  const terr = new T.Mesh(geo, MAT.terrain); terr.receiveShadow = true; terr.castShadow = true;
  group.add(terr);

  // Vegetation
  const r = rng(hash2(cx, cz, 3) * 4e9), L = { trunk: [], crown: [], cc: [], pt: [], pine: [], bt: [], bc: [], bcc: [], rock: [], tuft: [], fl: [], flc: [] };
  const sample = (x, z) => { const hx = (x - ox) / st, hz = (z - oz) / st; const i = clamp(Math.round(hx), 0, SEG), j = clamp(Math.round(hz), 0, SEG); const k = j * (SEG + 1) + i; return k; };
  for (let gz = 0; gz < CH; gz += 6.5) for (let gx = 0; gx < CH; gx += 6.5) {
    const x = ox + gx + r() * 6, z = oz + gz + r() * 6, k = sample(x, z), h = pos[k * 3 + 1];
    if (surf[k] > 0.02 || vdist[k] < 36 || h < WATER + 0.8 || nor[k * 3 + 1] < 0.8) continue;
    const dens = smooth(0.38, 0.62, fbm(x * 0.006, z * 0.006, 2, 30)) * 0.85 + 0.06;
    if (r() > dens) continue;
    const s = 0.75 + r() * 0.6, ry = r() * 6.28, ty = h > 25 ? 0.75 : (r() < 0.45 ? 0 : (r() < 0.6 ? 1 : 2));
    const hy = heightAt(x, z) - 0.1;
    if (ty === 0) { const m = mat4(x, hy, z, ry, s, s * (0.9 + r() * 0.3)); L.trunk.push(m); L.crown.push(m); L.cc.push(new T.Color().setHSL(0.24 + r() * 0.07, 0.45 + r() * 0.2, 0.22 + r() * 0.1)); }
    else if (ty === 2) { const m = mat4(x, hy, z, ry, s * 0.9, s); L.bt.push(m); L.bc.push(m); L.bcc.push(new T.Color().setHSL(0.2 + r() * 0.06, 0.5, 0.3 + r() * 0.1)); }
    else { const m = mat4(x, hy, z, ry, s, s * (1 + r() * 0.3)); L.pt.push(m); L.pine.push(m); }
  }
  for (let i = 0; i < 9; i++) {
    const x = ox + r() * CH, z = oz + r() * CH, k = sample(x, z);
    if (surf[k] > 0.1 || vdist[k] < 30) continue;
    const s = 0.3 + r() * r() * 1.6; L.rock.push(mat4(x, heightAt(x, z) - s * 0.35, z, r() * 6, s, s * 0.7));
  }
  const fc = [0xffffff, 0xffe066, 0xb48ae6, 0xff7a6b, 0xf7a8d8].map(srgb);
  for (let i = 0; i < 650; i++) {
    const x = ox + r() * CH, z = oz + r() * CH, k = sample(x, z), h = pos[k * 3 + 1];
    if (surf[k] > 0.25 || h < WATER + 0.6 || nor[k * 3 + 1] < 0.8 || h > 52 || vdist[k] < 9) continue;
    const y = heightAt(x, z);
    if (i % 5 === 0 && vnoise(x * 0.05, z * 0.05, 77) > 0.55) { L.fl.push(mat4(x, y, z, 0, 0.8 + r() * 0.6)); L.flc.push(fc[(r() * fc.length) | 0]); }
    else L.tuft.push(mat4(x, y - 0.03, z, r() * 6.28, 0.8 + r() * 0.7, 0.7 + r() * 0.8));
  }
  [instanced(GEO.trunk, MAT.bark, L.trunk), instanced(GEO.crown, MAT.leaf, L.crown, L.cc),
   instanced(GEO.pineTrunk, MAT.bark, L.pt), instanced(GEO.pineA, stdMat(0x2f4a26, 0.9), L.pine), instanced(GEO.pineB, stdMat(0x35532b, 0.9), L.pine),
   instanced(GEO.birchTrunk, MAT.birch, L.bt), instanced(GEO.birchCrown, MAT.leaf, L.bc, L.bcc),
   instanced(GEO.rock, MAT.rock, L.rock), instanced(GEO.tuft, MAT.grass, L.tuft, null, false), instanced(GEO.flower, MAT.flower, L.fl, L.flc, false)
  ].forEach((m) => m && group.add(m));

  const chunk = { key, cx, cz, group, villages: [] };
  // Dörfer, deren Zentrum in diesem Chunk liegt
  const vcx = Math.floor((ox + CH / 2) / VC), vcz = Math.floor((oz + CH / 2) / VC);
  for (let i = -1; i <= 1; i++) for (let j = -1; j <= 1; j++) {
    const v = villageCell(vcx + i, vcz + j);
    if (v && !v.built && v.x >= ox && v.x < ox + CH && v.z >= oz && v.z < oz + CH) { buildVillage(v, group, key); chunk.villages.push(v); }
  }
  // Spaziergänger auf Wegen
  if (hash2(cx, cz, 61) < 0.45) {
    for (let t = 0; t < 12; t++) {
      const x = ox + r() * CH, z = oz + r() * CH; pathCalc(x, z);
      if (P_SURF > 0.7) { nearestVillage(x, z); if (VD > 45) { spawnNpc('path', x, z, group, key, r); break; } }
    }
  }
  scene.add(group);
  chunks.set(key, chunk);
}
function disposeChunk(ch) {
  scene.remove(ch.group);
  ch.group.traverse((o) => {
    if (o.isInstancedMesh) o.dispose();
    if (o.geometry && !o.geometry.userData.shared) o.geometry.dispose();
  });
  for (const v of ch.villages) { v.built = false; v.colliders = []; }
  for (let i = npcs.length - 1; i >= 0; i--) if (npcs[i].chunk === ch.key) npcs.splice(i, 1);
  chunks.delete(ch.key);
}

// ---------------------------------------------------------------- Dörfer
const WALLS = [0xf2ead8, 0xe9d8b4, 0xdcc8a6, 0xf6f1e7, 0xd4ae8e, 0xc9d2d4, 0xe6c9a8];
const ROOFS = [0x8a3b2b, 0x713a2a, 0x4b4b52, 0x9e5b3c, 0x5c3a29, 0x7d2f26];
function buildHouse(v, x, z, ry, r, parent) {
  const g = new T.Group(), w = 5 + r() * 2.8, d = 4.5 + r() * 2.2, hw = 2.9 + r() * 1.4, rh = 1.8 + r() * 1.0;
  const wall = stdMat(WALLS[(r() * WALLS.length) | 0], 0.92), roof = stdMat(ROOFS[(r() * ROOFS.length) | 0], 0.75);
  mesh(GEO.box, MAT.stone, 0, 0.25, 0, w + 0.2, 1.0, d + 0.2, g);
  mesh(GEO.box, wall, 0, hw / 2 + 0.5, 0, w, hw, d, g);
  const sh = new T.Shape(); sh.moveTo(-w / 2 - 0.45, 0); sh.lineTo(w / 2 + 0.45, 0); sh.lineTo(0, rh); sh.lineTo(-w / 2 - 0.45, 0);
  const rg = new T.ExtrudeGeometry(sh, { depth: d + 0.8, bevelEnabled: false }); rg.translate(0, 0, -(d + 0.8) / 2);
  const roofM = new T.Mesh(rg, roof); roofM.position.y = hw + 0.5; roofM.castShadow = roofM.receiveShadow = true; g.add(roofM);
  mesh(GEO.box, MAT.stone, w * 0.22, hw + 0.5 + rh * 0.75, -d * 0.15, 0.55, 1.6, 0.55, g);
  mesh(GEO.box, MAT.darkwood, -w * 0.18, 1.45, d / 2 + 0.03, 1.0, 1.9, 0.12, g);
  const wy = 0.5 + hw * 0.58;
  mesh(GEO.box, MAT.glass, w * 0.22, wy, d / 2 + 0.03, 0.9, 0.95, 0.08, g);
  for (const sx of [-1, 1]) for (const oz2 of [-0.22, 0.22]) mesh(GEO.box, MAT.glass, sx * (w / 2 + 0.03), wy, d * oz2 * 1.6, 0.08, 0.95, 0.85, g);
  mesh(GEO.box, MAT.glass, 0, hw + 0.5 + rh * 0.35, d / 2 + 0.38, 0.7, 0.6, 0.06, g);
  if (r() < 0.6) { // Blumenkasten
    mesh(GEO.box, MAT.wood, w * 0.22, wy - 0.6, d / 2 + 0.18, 1.0, 0.22, 0.25, g);
    mesh(GEO.box, stdMat([0xff6b6b, 0xffd166, 0xf78fb3][(r() * 3) | 0], 0.7), w * 0.22, wy - 0.42, d / 2 + 0.18, 0.95, 0.15, 0.2, g);
  }
  g.position.set(x, heightAt(x, z) - 0.35, z); g.rotation.y = ry;
  parent.add(g);
  v.colliders.push({ x, z, r: Math.max(w, d) * 0.62 });
}
function buildVillage(v, parent, key) {
  const r = rng(v.seed), n = 6 + ((r() * 5) | 0), spots = [];
  v.built = true; v.colliders = [];
  for (let k = 0; k < n; k++) {
    for (let t = 0; t < 5; t++) {
      const a = (k / n) * Math.PI * 2 + r() * 0.5 + t * 0.4, rad = 15 + r() * 12;
      const x = v.x + Math.cos(a) * rad, z = v.z + Math.sin(a) * rad;
      pathCalc(x, z);
      if (P_FLAT < 0.25 && !spots.some((s) => Math.hypot(s.x - x, s.z - z) < 9)) {
        spots.push({ x, z }); buildHouse(v, x, z, Math.atan2(v.x - x, v.z - z), r, parent); break;
      }
    }
  }
  const prop = (fn) => { for (let t = 0; t < 8; t++) { const a = r() * 6.28, rad = 6 + r() * 6, x = v.x + Math.cos(a) * rad, z = v.z + Math.sin(a) * rad; pathCalc(x, z); if (P_SURF < 0.05) return fn(x, z, a); } return null; };
  // Brunnen
  prop((x, z) => {
    const y = heightAt(x, z), g = new T.Group(); g.position.set(x, y, z); parent.add(g);
    mesh(GEO.cyl, MAT.stone, 0, 0.45, 0, 0.9, 0.9, 0.9, g); mesh(GEO.cyl, stdMat(0x1b3d4a, 0.05), 0, 0.88, 0, 0.75, 0.04, 0.75, g);
    for (const s of [-1, 1]) mesh(GEO.box, MAT.wood, s * 0.75, 1.5, 0, 0.12, 1.4, 0.12, g);
    const roof = mesh(GEO.box, MAT.darkwood, 0, 2.25, 0, 1.9, 0.12, 1.2, g); roof.rotation.z = 0.0;
    v.colliders.push({ x, z, r: 1.2 });
  });
  // Bänke mit Sitzenden
  const benches = 1 + ((r() * 2) | 0);
  for (let b = 0; b < benches; b++) prop((x, z, a) => {
    const y = heightAt(x, z), g = new T.Group(); g.position.set(x, y, z); g.rotation.y = a + Math.PI; parent.add(g);
    mesh(GEO.box, MAT.wood, 0, 0.45, 0, 1.6, 0.08, 0.45, g); mesh(GEO.box, MAT.wood, 0, 0.75, -0.22, 1.6, 0.4, 0.06, g);
    for (const s of [-0.7, 0.7]) mesh(GEO.box, MAT.darkwood, s, 0.22, 0, 0.08, 0.45, 0.4, g);
    if (r() < 0.85) { const n2 = spawnNpc('sit', x, z, parent, key, r); n2.rot = a + Math.PI; n2.baseY = y; }
  });
  // Holzstapel mit Arbeiter
  prop((x, z, a) => {
    const y = heightAt(x, z), g = new T.Group(); g.position.set(x, y, z); g.rotation.y = a; parent.add(g);
    for (let i = 0; i < 9; i++) { const l = mesh(GEO.cyl, MAT.bark, -0.9 + (i % 3) * 0.32, 0.17 + Math.floor(i / 3) * 0.3, 0, 0.15, 1.3, 0.15, g); l.rotation.x = Math.PI / 2; }
    mesh(GEO.cyl, MAT.bark, 0.9, 0.25, 0.4, 0.3, 0.5, 0.3, g);
    const w = spawnNpc('work', x + Math.cos(a) * 1.4, z - Math.sin(a) * 1.4, parent, key, r); w.rot = a - Math.PI / 2; w.tool = true;
  });
  // Gemüsegarten & Heuballen
  prop((x, z, a) => {
    const y = heightAt(x, z), g = new T.Group(); g.position.set(x, y, z); g.rotation.y = a; parent.add(g);
    mesh(GEO.box, MAT.soil, 0, 0.05, 0, 4, 0.2, 3, g);
    for (let i = 0; i < 4; i++) for (let j = 0; j < 5; j++) mesh(GEO.sphere, MAT.crop, -1.5 + i, 0.25, -1.1 + j * 0.55, 0.22, 0.2, 0.22, g);
    const w = spawnNpc('work', x + Math.cos(a) * 2.6, z - Math.sin(a) * 2.6, parent, key, r); w.rot = a + Math.PI / 2; w.hoe = true;
  });
  prop((x, z) => { const y = heightAt(x, z); for (let i = 0; i < 2; i++) { const h = mesh(GEO.cyl, MAT.hay, x + i * 1.3, y + 0.55, z, 0.6, 1.1, 0.6, parent); h.rotation.z = Math.PI / 2; } });
  // Spaziergänger im Dorf
  const walkers = 2 + ((r() * 3) | 0);
  for (let i = 0; i < walkers; i++) { const a = r() * 6.28; spawnNpc('walk', v.x + Math.cos(a) * 5, v.z + Math.sin(a) * 5, parent, key, r).home = v; }
}

// ---------------------------------------------------------------- NPCs
const SKIN = [0xf1c7a5, 0xd9a47e, 0xa8714f, 0x7a4b31, 0xf5d5bc];
const SHIRT = [0x3d6e9e, 0xb5473a, 0x5b8c4a, 0xe0b04c, 0x7a5c9e, 0xe8e2d4, 0x2f4f4f, 0xc76b98];
const PANTS = [0x2d3a4f, 0x4a3b2c, 0x555555, 0x6b5a3c, 0x23395b];
const HAIR = [0x2b1d14, 0x5a3b22, 0xc9a35b, 0x888888, 0x1a1a1a, 0x8a3b1f];
function makePerson(r) {
  const pick = (a) => stdMat(a[(r() * a.length) | 0], 0.85), g = new T.Group();
  const skin = pick(SKIN), shirt = pick(SHIRT), pants = pick(PANTS), hair = pick(HAIR);
  const legs = [];
  for (const s of [-1, 1]) {
    const hip = new T.Group(); hip.position.set(s * 0.11, 0.92, 0); g.add(hip);
    mesh(GEO.box, pants, 0, -0.23, 0, 0.17, 0.46, 0.19, hip);
    const knee = new T.Group(); knee.position.y = -0.46; hip.add(knee);
    mesh(GEO.box, pants, 0, -0.21, 0, 0.15, 0.42, 0.17, knee);
    mesh(GEO.box, stdMat(0x2a2420, 0.7), 0, -0.44, 0.05, 0.15, 0.08, 0.28, knee);
    legs.push({ hip, knee });
  }
  const torso = mesh(GEO.box, shirt, 0, 1.24, 0, 0.44, 0.62, 0.25, g);
  const arms = [];
  for (const s of [-1, 1]) {
    const sh = new T.Group(); sh.position.set(s * 0.29, 1.5, 0); g.add(sh);
    mesh(GEO.box, shirt, 0, -0.2, 0, 0.13, 0.4, 0.14, sh);
    mesh(GEO.box, skin, 0, -0.5, 0, 0.11, 0.24, 0.12, sh);
    arms.push(sh);
  }
  const head = new T.Group(); head.position.y = 1.7; g.add(head);
  mesh(GEO.sphere, skin, 0, 0.02, 0, 0.14, 0.16, 0.15, head);
  mesh(GEO.sphere, hair, 0, 0.08, -0.03, 0.15, 0.12, 0.15, head);
  return { g, legs, arms, head, torso };
}
function spawnNpc(type, x, z, parent, chunkKey, r) {
  const p = makePerson(r);
  parent.add(p.g);
  const n = { type, p, x, z, rot: r() * 6.28, chunk: chunkKey, t: r() * 10, state: 'idle', timer: r() * 3, tx: x, tz: z, speed: 0.9 + r() * 0.5, phase: 0, dir: r() < 0.5 ? 1 : -1, walked: 0, wave: 0, waveCd: 0, baseY: null };
  if (type === 'work') {
    const tool = new T.Group(); tool.position.y = -0.6; p.arms[1].add(tool);
    mesh(GEO.cyl, MAT.wood, 0, 0, 0.35, 0.03, 0.9, 0.03, tool).rotation.x = Math.PI / 2;
    mesh(GEO.box, MAT.stone, 0, -0.05, 0.78, 0.04, 0.2, 0.14, tool);
  }
  npcs.push(n);
  return n;
}
function updateNpc(n, dt, px, pz, pv) {
  const dpx = px - n.x, dpz = pz - n.z, dist = Math.hypot(dpx, dpz);
  if (dist > 95) { n.p.g.visible = false; return; }
  n.p.g.visible = true; n.t += dt;
  const P = n.p; let moving = false;
  if (n.waveCd > 0) n.waveCd -= dt;
  if (dist < 9 && pv > 1.5 && n.waveCd <= 0 && n.type !== 'work') { n.wave = 2.2; n.waveCd = 18; }
  if (n.type === 'walk') {
    if (n.state === 'walk') {
      const dx = n.tx - n.x, dz = n.tz - n.z, d = Math.hypot(dx, dz);
      if (d < 0.4) { n.state = 'idle'; n.timer = 2 + Math.random() * 5; }
      else { n.x += (dx / d) * n.speed * dt; n.z += (dz / d) * n.speed * dt; n.rot = turnTo(n.rot, Math.atan2(dx, dz), dt * 4); moving = true; }
    } else if ((n.timer -= dt) <= 0) {
      const h = n.home || n, a = Math.random() * 6.28, rr = 3 + Math.random() * 8;
      n.tx = h.x + Math.cos(a) * rr; n.tz = h.z + Math.sin(a) * rr; n.state = 'walk';
    }
  } else if (n.type === 'path') {
    const e = 0.7, f = pathField(n.x, n.z), gx = (pathField(n.x + e, n.z) - f) / e, gz = (pathField(n.x, n.z + e) - f) / e, gl = Math.hypot(gx, gz) + 1e-6;
    let tx = -gz / gl, tz = gx / gl;
    const fx = Math.sin(n.rot), fz = Math.cos(n.rot);
    if (tx * fx + tz * fz < 0) { tx = -tx; tz = -tz; }
    const off = (f - 0.5) / gl;
    const mx = tx - (gx / gl) * off * 0.6, mz = tz - (gz / gl) * off * 0.6;
    if (n.state === 'idle' && (n.timer -= dt) <= 0) n.state = 'walk';
    if (n.state === 'walk') {
      n.x += mx * n.speed * dt; n.z += mz * n.speed * dt; n.walked += n.speed * dt; moving = true;
      n.rot = turnTo(n.rot, Math.atan2(mx, mz), dt * 3);
      if (n.walked > 70) { n.walked = 0; n.rot += Math.PI; n.state = 'idle'; n.timer = 3; }
    }
  }
  // Pose
  const swing = moving ? Math.sin((n.phase += dt * n.speed * 5.2)) : 0;
  let y = n.baseY != null ? n.baseY : heightAt(n.x, n.z);
  P.legs[0].hip.rotation.x = swing * 0.55; P.legs[1].hip.rotation.x = -swing * 0.55;
  P.legs[0].knee.rotation.x = Math.max(0, -swing) * 0.7 * (moving ? 1 : 0);
  P.legs[1].knee.rotation.x = Math.max(0, swing) * 0.7 * (moving ? 1 : 0);
  P.arms[0].rotation.set(-swing * 0.45, 0, 0.05); P.arms[1].rotation.set(swing * 0.45, 0, -0.05);
  P.torso.rotation.x = 0; P.head.rotation.set(0, 0, 0);
  if (n.type === 'sit') {
    y -= 0.47;
    for (const l of P.legs) { l.hip.rotation.x = -1.5; l.knee.rotation.x = 1.5; }
    P.arms[0].rotation.x = -0.5; P.arms[1].rotation.x = -0.5;
    P.head.rotation.y = Math.sin(n.t * 0.4) * 0.5; P.head.rotation.x = Math.sin(n.t * 0.23) * 0.1;
  } else if (n.type === 'work') {
    const cyc = n.t % 11;
    if (cyc < 8) {
      if (n.hoe) { const s = Math.sin(n.t * 2.6); P.arms[1].rotation.x = -0.9 + s * 0.6; P.arms[0].rotation.x = -0.7 + s * 0.5; P.torso.rotation.x = 0.25; }
      else { const s = Math.sin(n.t * 3.4); P.arms[1].rotation.x = -1.6 + s * 1.4; P.arms[0].rotation.x = -1.2 + s * 1.0; P.torso.rotation.x = 0.12 + s * 0.08; }
    } else { P.arms[0].rotation.x = -2.6; P.arms[0].rotation.z = 0.5; P.head.rotation.x = -0.2; }
  }
  if (n.wave > 0) {
    n.wave -= dt;
    P.arms[1].rotation.set(0, 0, -2.6 + Math.sin(n.t * 9) * 0.35);
    P.head.rotation.y = clamp(Math.atan2(dpx, dpz) - n.rot, -1, 1);
  }
  P.g.position.set(n.x, y, n.z); P.g.rotation.y = n.rot;
}
function turnTo(a, b, k) { let d = b - a; while (d > Math.PI) d -= Math.PI * 2; while (d < -Math.PI) d += Math.PI * 2; return a + d * clamp(k, 0, 1); }

// ---------------------------------------------------------------- Fahrräder
const BIKES = [
  { id: 'holland', name: 'Altes Hollandrad', price: 0, vmax: 22, acc: 2.2, off: 0.72, color: 0x2f5d3a, tire: 0.035, step: true, lean: 0.12, desc: 'Gemütlich, treu, mit Körbchen.' },
  { id: 'trekking', name: 'Trekkingrad', price: 400, vmax: 27, acc: 2.8, off: 0.8, color: 0x2c5aa0, tire: 0.035, lean: 0.35, desc: 'Ausdauernd auf allen Wegen.' },
  { id: 'mtb', name: 'Mountainbike', price: 1200, vmax: 31, acc: 3.3, off: 0.98, color: 0xe0782a, tire: 0.058, lean: 0.45, desc: 'Fast so schnell im Gras wie auf dem Weg.' },
  { id: 'race', name: 'Rennrad', price: 2800, vmax: 42, acc: 3.8, off: 0.55, color: 0xc0302a, tire: 0.022, lean: 0.75, desc: 'Flitzt über Wege, mag kein Gras.' },
  { id: 'ebike', name: 'E-Bike Komfort', price: 6000, vmax: 45, acc: 5.2, off: 0.85, color: 0xe9e9e9, tire: 0.045, step: true, lean: 0.2, hill: 0.7, desc: 'Motor-Unterstützung – Berge? Kein Problem.' },
  { id: 'gold', name: 'Goldenes Retro-Rad', price: 14000, vmax: 52, acc: 5.8, off: 0.9, color: 0xd4af37, tire: 0.04, lean: 0.55, hill: 0.5, desc: 'Der Traum jeder Dorfbewohnerin.' },
];
const bike = { root: new T.Group(), parts: null };
scene.add(bike.root);
function buildBike(def) {
  if (bike.parts) { bike.root.remove(bike.parts.g); }
  const g = new T.Group(), frame = new T.MeshStandardMaterial({ color: def.color, roughness: 0.32, metalness: def.id === 'gold' ? 0.85 : 0.35 });
  const black = stdMat(0x1c1c1c, 0.8), steel = new T.MeshStandardMaterial({ color: 0xbfc3c7, roughness: 0.25, metalness: 0.9 });
  const R = 0.35;
  const wheel = (z) => {
    const w = new T.Group(); w.position.set(0, R, z);
    const tire = new T.Mesh(new T.TorusGeometry(R - def.tire, def.tire, 8, 32), black); tire.rotation.y = Math.PI / 2; tire.castShadow = true; w.add(tire);
    const rim = new T.Mesh(new T.TorusGeometry(R - def.tire * 2, 0.012, 4, 32), steel); rim.rotation.y = Math.PI / 2; w.add(rim);
    for (let i = 0; i < 8; i++) { const a = (i / 8) * Math.PI; const s = mesh(GEO.cyl, steel, 0, 0, 0, 0.004, (R - def.tire * 2) * 2, 0.004, w); s.rotation.x = a; s.castShadow = false; }
    mesh(GEO.cyl, steel, 0, 0, 0, 0.03, 0.1, 0.03, w).rotation.z = Math.PI / 2;
    return w;
  };
  const rear = wheel(-0.52); g.add(rear);
  const front = new T.Group(); front.position.set(0, 0, 0.44); g.add(front);
  const fw = wheel(0.08); front.add(fw);
  const BB = V(0, 0.33, -0.05), seat = V(0, 0.9, -0.25), headT = V(0, 0.92, 0.4), headB = V(0, 0.68, 0.43);
  tube(BB, seat, 0.022, frame, g);
  tube(BB, headB, 0.026, frame, g);
  tube(def.step ? V(0, 0.5, -0.12) : seat, def.step ? headB : headT, 0.022, frame, g);
  for (const s of [-1, 1]) { tube(BB, V(s * 0.06, R, -0.52), 0.013, frame, g); tube(seat, V(s * 0.06, R, -0.52), 0.012, frame, g); }
  tube(headB, headT, 0.03, frame, g);
  for (const s of [-1, 1]) tube(V(s * 0.05, 0.68, -0.01), V(s * 0.06, R, 0.08), 0.014, frame, front);
  const barY = def.lean > 0.6 ? 0.95 : 1.05;
  tube(V(0, 0.92, -0.04), V(0, barY, def.lean > 0.6 ? 0.06 : -0.08), 0.016, steel, front);
  tube(V(-0.27, barY, def.lean > 0.6 ? 0.06 : -0.12), V(0.27, barY, def.lean > 0.6 ? 0.06 : -0.12), 0.014, steel, front);
  for (const s of [-1, 1]) mesh(GEO.cyl, black, s * 0.25, barY, def.lean > 0.6 ? 0.06 : -0.12, 0.02, 0.1, 0.02, front).rotation.z = Math.PI / 2;
  mesh(GEO.box, black, 0, 0.96, -0.28, 0.14, 0.05, 0.26, g);
  tube(V(0, 0.9, -0.25), V(0, 0.95, -0.27), 0.012, steel, g);
  if (def.step) { // Körbchen + Schutzbleche
    mesh(GEO.box, stdMat(0x9b7a4c, 0.9), 0, 0.98, 0.2, 0.32, 0.2, 0.25, front);
    const fender = new T.Mesh(new T.TorusGeometry(R + 0.03, 0.03, 4, 16, Math.PI * 0.9), frame); fender.rotation.set(0, Math.PI / 2, 0); fender.position.set(0, R, -0.52); fender.rotation.z = 0.1; g.add(fender);
  }
  // Kurbel & Pedale
  const crank = new T.Group(); crank.position.copy(BB); g.add(crank);
  mesh(GEO.cyl, steel, 0, 0, 0, 0.09, 0.02, 0.09, crank).rotation.z = Math.PI / 2;
  const pedals = [];
  for (const s of [-1, 1]) { const arm = mesh(GEO.box, steel, s * 0.07, 0, s * 0.085, 0.02, 0.025, 0.17, crank); pedals.push(arm); }
  // Fahrer
  const rr = rng(4242), riderShirt = stdMat(0xe8dcc0, 0.9), skin = stdMat(0xe9b896, 0.8), pants = stdMat(0x34465e, 0.9);
  const lean = def.lean;
  const hip = V(0, 1.02, -0.27), shoulder = V(0, 1.02 + 0.55 * Math.cos(lean), -0.27 + 0.55 * Math.sin(lean));
  const torso = mesh(GEO.box, riderShirt, 0, 0, 0, 0.42, 0.6, 0.24, g); placeTube(torso, hip, shoulder, 1); torso.scale.set(0.42, 0.62, 0.24);
  const head = new T.Group(); head.position.copy(shoulder).add(V(0, 0.2, 0.04)); g.add(head);
  mesh(GEO.sphere, skin, 0, 0, 0, 0.13, 0.15, 0.14, head);
  mesh(GEO.sphere, stdMat(def.lean > 0.6 ? 0xffffff : 0x4a3322, 0.6), 0, 0.06, -0.02, 0.145, 0.11, 0.15, head);
  const legs = [];
  for (const s of [-1, 1]) {
    tube(V(s * 0.21, shoulder.y - 0.04, shoulder.z), V(s * 0.25, barY, (def.lean > 0.6 ? 0.06 : -0.12) + 0.44), 0.045, riderShirt, g);
    legs.push({ s, thigh: mesh(GEO.cyl, pants, 0, 0, 0, 1, 1, 1, g), shin: mesh(GEO.cyl, pants, 0, 0, 0, 1, 1, 1, g), foot: mesh(GEO.box, stdMat(0x2a2420, 0.7), 0, 0, 0, 0.1, 0.07, 0.22, g) });
  }
  bike.root.add(g);
  bike.parts = { g, rear, fw, front, crank, legs, hip, BB, def };
  void rr;
}
const _a = new T.Vector3(), _b = new T.Vector3(), _k = new T.Vector3();
function poseRider(crankAngle) {
  const P = bike.parts; P.crank.rotation.x = crankAngle;
  for (const L of P.legs) {
    const a = crankAngle + (L.s > 0 ? Math.PI : 0);
    _b.set(L.s * 0.13, P.BB.y - Math.sin(a) * 0.17, P.BB.z + Math.cos(a) * 0.17);
    _a.set(L.s * 0.11, P.hip.y, P.hip.z);
    const dy = _b.y - _a.y, dz = _b.z - _a.z; let d = Math.hypot(dy, dz); const l1 = 0.47, l2 = 0.47; d = Math.min(d, l1 + l2 - 0.01);
    const base = Math.atan2(dz, dy), ang = Math.acos(clamp((l1 * l1 + d * d - l2 * l2) / (2 * l1 * d), -1, 1));
    const kneeA = base + ang;
    _k.set(L.s * 0.12, _a.y + Math.cos(kneeA) * l1, _a.z + Math.sin(kneeA) * l1);
    placeTube(L.thigh, _a, _k, 0.075); placeTube(L.shin, _k, _b, 0.06);
    L.foot.position.set(_b.x, _b.y + 0.04, _b.z + 0.03);
  }
}

// ---------------------------------------------------------------- Spielstand
const SAVE_KEY = 'sonnenpfad_v1';
const save = Object.assign({ coins: 0, totalM: 0, questLvl: 0, questM: 0, owned: ['holland'], bike: 'holland', disc: [], music: true, coinM: 0 },
  (() => { try { return JSON.parse(localStorage.getItem(SAVE_KEY)) || {}; } catch (e) { return {}; } })());
function persist() { try { localStorage.setItem(SAVE_KEY, JSON.stringify(save)); } catch (e) { /* ok */ } }
const questKm = () => 1 * Math.pow(1.25, save.questLvl);
const curBike = () => BIKES.find((b) => b.id === save.bike) || BIKES[0];

// ---------------------------------------------------------------- Audio (generative Musik + Natur)
const Audio = {
  ctx: null, music: null, amb: null, roll: null, wind: null, next: 0, chord: 0, step: 0,
  start() {
    if (this.ctx) { this.ctx.resume(); return; }
    const AC = window.AudioContext || window.webkitAudioContext; if (!AC) return;
    const ctx = this.ctx = new AC();
    const out = ctx.createDynamicsCompressor(); out.connect(ctx.destination);
    const len = ctx.sampleRate * 3, ir = ctx.createBuffer(2, len, ctx.sampleRate);
    for (let c = 0; c < 2; c++) { const d = ir.getChannelData(c); for (let i = 0; i < len; i++) d[i] = (Math.random() * 2 - 1) * Math.pow(1 - i / len, 2.6); }
    const rev = ctx.createConvolver(); rev.buffer = ir; const wet = ctx.createGain(); wet.gain.value = 0.55; rev.connect(wet); wet.connect(out);
    this.music = ctx.createGain(); this.music.gain.value = save.music ? 0.32 : 0; this.music.connect(out); this.music.connect(rev);
    this.amb = ctx.createGain(); this.amb.gain.value = 0.5; this.amb.connect(out); this.amb.connect(rev);
    const nb = ctx.createBuffer(1, ctx.sampleRate * 2, ctx.sampleRate), nd = nb.getChannelData(0); for (let i = 0; i < nd.length; i++) nd[i] = Math.random() * 2 - 1;
    const noise = (freq, q, type) => { const s = ctx.createBufferSource(); s.buffer = nb; s.loop = true; const f = ctx.createBiquadFilter(); f.type = type; f.frequency.value = freq; f.Q.value = q; const g = ctx.createGain(); g.gain.value = 0; s.connect(f); f.connect(g); g.connect(this.amb); s.start(); return { f, g }; };
    this.wind = noise(500, 0.6, 'bandpass'); this.roll = noise(220, 0.8, 'lowpass');
    this.next = ctx.currentTime + 0.2;
    setInterval(() => this.tick(), 100);
  },
  note(freq, t, dur, vol, type, attack, dest) {
    const ctx = this.ctx, o = ctx.createOscillator(), g = ctx.createGain(), f = ctx.createBiquadFilter();
    o.type = type; o.frequency.value = freq; f.type = 'lowpass'; f.frequency.value = 1800;
    g.gain.setValueAtTime(0, t); g.gain.linearRampToValueAtTime(vol, t + attack); g.gain.exponentialRampToValueAtTime(0.0001, t + dur);
    o.connect(f); f.connect(g); g.connect(dest || this.music); o.start(t); o.stop(t + dur + 0.1);
  },
  tick() {
    const ctx = this.ctx; if (!ctx || ctx.state !== 'running') return;
    const mtof = (m) => 440 * Math.pow(2, (m - 69) / 12);
    const CHORDS = [[53, 57, 60, 64], [52, 55, 59, 62], [50, 53, 57, 60], [48, 55, 59, 62, 64]];
    const MEL = [72, 74, 76, 79, 81, 84, 86];
    const beat = 60 / 70 / 2;
    while (this.next < ctx.currentTime + 0.4) {
      const t = this.next;
      if (this.step % 16 === 0) {
        const ch = CHORDS[this.chord % CHORDS.length];
        for (const m of ch) { this.note(mtof(m), t, beat * 18, 0.05, 'sine', 1.8); this.note(mtof(m) * 1.003, t, beat * 18, 0.025, 'triangle', 2.2); }
        this.note(mtof(ch[0] - 12), t, beat * 14, 0.09, 'sine', 0.8);
        this.chord++;
      }
      if (Math.random() < 0.3) {
        this.mel = clamp((this.mel || 2) + ((Math.random() * 5) | 0) - 2, 0, MEL.length - 1);
        this.note(mtof(MEL[this.mel]), t, 1.6, 0.06, 'sine', 0.01); this.note(mtof(MEL[this.mel]) * 2, t, 0.6, 0.012, 'sine', 0.005);
      }
      if (Math.random() < 0.012) this.bird(t);
      this.step++; this.next += beat;
    }
  },
  bird(t) {
    const ctx = this.ctx, n = 2 + ((Math.random() * 4) | 0), base = 2600 + Math.random() * 1800, pan = ctx.createStereoPanner ? ctx.createStereoPanner() : null;
    if (pan) { pan.pan.value = Math.random() * 1.6 - 0.8; pan.connect(this.amb); }
    for (let i = 0; i < n; i++) {
      const o = ctx.createOscillator(), g = ctx.createGain(), s = t + i * 0.13;
      o.frequency.setValueAtTime(base, s); o.frequency.exponentialRampToValueAtTime(base * (1.3 + Math.random() * 0.4), s + 0.06);
      g.gain.setValueAtTime(0, s); g.gain.linearRampToValueAtTime(0.025, s + 0.01); g.gain.exponentialRampToValueAtTime(0.0001, s + 0.09);
      o.connect(g); g.connect(pan || this.amb); o.start(s); o.stop(s + 0.12);
    }
  },
  chime() {
    if (!this.ctx) return; const t = this.ctx.currentTime;
    [72, 76, 79, 84].forEach((m, i) => this.note(440 * Math.pow(2, (m - 69) / 12), t + i * 0.12, 1.8, 0.09, 'sine', 0.01, this.amb));
  },
  setSpeed(v) {
    if (!this.ctx) return; const t = this.ctx.currentTime;
    this.wind.g.gain.setTargetAtTime(0.03 + Math.min(v, 14) * 0.012, t, 0.3);
    this.wind.f.frequency.setTargetAtTime(380 + v * 25, t, 0.5);
    this.roll.g.gain.setTargetAtTime(Math.min(v, 12) * 0.012, t, 0.2);
  },
  toggleMusic() { save.music = !save.music; if (this.music) this.music.gain.setTargetAtTime(save.music ? 0.32 : 0, this.ctx.currentTime, 0.4); persist(); },
};
window.onAppPause = () => { persist(); if (Audio.ctx) Audio.ctx.suspend(); };
window.onAppResume = () => { if (Audio.ctx && started) Audio.ctx.resume(); };
document.addEventListener('visibilitychange', () => (document.hidden ? window.onAppPause() : window.onAppResume()));

// ---------------------------------------------------------------- HUD
const $ = (id) => document.getElementById(id);
const fmtKm = (m) => (m / 1000).toFixed(2).replace('.', ',');
let toastT = 0; const toastQ = [];
function toast(msg) { toastQ.push(msg); }
function updateHud(dt, v) {
  $('speed').innerHTML = Math.round(v * 3.6) + ' <small>km/h</small>';
  $('dist').textContent = 'Gesamt: ' + fmtKm(save.totalM) + ' km';
  $('coins').textContent = '🪙 ' + save.coins;
  const q = questKm();
  $('qtitle').textContent = 'Quest ' + (save.questLvl + 1) + ': Fahre ' + q.toFixed(2).replace('.', ',') + ' km';
  $('qfill').style.width = Math.min(100, (save.questM / (q * 1000)) * 100) + '%';
  $('qtext').textContent = fmtKm(save.questM) + ' / ' + q.toFixed(2).replace('.', ',') + ' km · Belohnung: ' + questReward() + ' 🪙';
  toastT -= dt;
  if (toastT <= 0) {
    if (toastQ.length) { $('toast').textContent = toastQ.shift(); $('toast').style.opacity = 1; toastT = 3.2; }
    else $('toast').style.opacity = 0;
  }
}
const questReward = () => Math.round(80 * questKm() + 20);
function renderShop() {
  const list = $('bikeList'); list.innerHTML = '';
  for (const b of BIKES) {
    const owned = save.owned.includes(b.id), sel = save.bike === b.id;
    const row = document.createElement('div'); row.className = 'bike';
    row.innerHTML = `<div class="sw" style="background:#${b.color.toString(16).padStart(6, '0')}"></div>
      <div class="info"><b>${b.name}</b><br>${b.desc}<br>Spitze ${b.vmax} km/h · Gelände ${Math.round(b.off * 100)} %${b.hill ? ' · Bergkraft' : ''}</div>`;
    const btn = document.createElement('button'); btn.className = 'btn ' + (owned ? (sel ? 'sel' : 'glass') : 'buy');
    btn.textContent = owned ? (sel ? 'Ausgewählt' : 'Auswählen') : b.price + ' 🪙';
    if (!owned && save.coins < b.price) btn.disabled = true;
    btn.onclick = () => {
      if (!owned) { if (save.coins < b.price) return; save.coins -= b.price; save.owned.push(b.id); Audio.chime(); toast('Neues Fahrrad: ' + b.name + ' 🎉'); }
      save.bike = b.id; buildBike(b); $('bikeName').textContent = '🚲 ' + b.name; persist(); renderShop();
    };
    row.appendChild(btn); list.appendChild(row);
  }
}
$('shopBtn').onclick = () => { renderShop(); $('shop').style.display = 'flex'; };
$('closeShop').onclick = () => { $('shop').style.display = 'none'; };
$('musicBtn').onclick = () => { Audio.toggleMusic(); $('musicBtn').style.opacity = save.music ? 1 : 0.5; };
$('musicBtn').style.opacity = save.music ? 1 : 0.5;

// ---------------------------------------------------------------- Steuerung
const input = { steer: 0, pedal: false, brake: false, cruise: false, keys: {} };
const touches = new Map();
const inRect = (el, x, y, pad) => { const r = el.getBoundingClientRect(); return x > r.left - pad && x < r.right + pad && y > r.top - pad && y < r.bottom + pad; };
addEventListener('pointerdown', (e) => {
  if (!started || e.target.closest('button, #shop, #start')) return;
  if (e.clientX < innerWidth * 0.45) touches.set(e.pointerId, { role: 'joy', x0: e.clientX, y0: e.clientY });
  else if (inRect($('cruise'), e.clientX, e.clientY, 10)) { input.cruise = !input.cruise; $('cruise').classList.toggle('on', input.cruise); }
  else if (inRect($('brake'), e.clientX, e.clientY, 14)) { touches.set(e.pointerId, { role: 'brake' }); input.cruise = false; $('cruise').classList.remove('on'); }
  else touches.set(e.pointerId, { role: 'pedal' });
});
addEventListener('pointermove', (e) => {
  const t = touches.get(e.pointerId); if (!t || t.role !== 'joy') return;
  t.dx = clamp(e.clientX - t.x0, -55, 55);
});
const endTouch = (e) => touches.delete(e.pointerId);
addEventListener('pointerup', endTouch); addEventListener('pointercancel', endTouch);
addEventListener('keydown', (e) => { input.keys[e.code] = true; if (e.code === 'KeyT') { input.cruise = !input.cruise; $('cruise').classList.toggle('on', input.cruise); } });
addEventListener('keyup', (e) => { input.keys[e.code] = false; });
function readInput() {
  let steer = 0, pedal = false, brake = false;
  for (const t of touches.values()) {
    if (t.role === 'joy') steer = (t.dx || 0) / 55;
    if (t.role === 'pedal') pedal = true;
    if (t.role === 'brake') brake = true;
  }
  const k = input.keys;
  if (k.ArrowLeft || k.KeyA) steer = -1; if (k.ArrowRight || k.KeyD) steer = 1;
  if (k.ArrowUp || k.KeyW) pedal = true; if (k.ArrowDown || k.KeyS || k.Space) { brake = true; input.cruise = false; $('cruise').classList.remove('on'); }
  input.steer = steer; input.pedal = pedal || input.cruise; input.brake = brake;
  $('knob').style.transform = `translateX(${steer * 40}px)`;
  $('pedal').classList.toggle('on', pedal); $('brake').classList.toggle('on', brake);
}

// ---------------------------------------------------------------- Spieler
const pl = { x: 0, z: 0, yaw: 0, v: 0, lean: 0, crank: 0, wheel: 0, steerV: 0, pitch: 0, coinAcc: 0 };
(function findStart() {
  for (let r = 0; r < 600; r += 4) for (let a = 0; a < 6.28; a += 0.3) {
    const x = Math.cos(a) * r, z = Math.sin(a) * r; pathCalc(x, z);
    if (P_SURF > 0.9 && hillsH(x, z) > WATER + 2) {
      const e = 0.7, f = pathField(x, z), gx = (pathField(x + e, z) - f) / e, gz = (pathField(x, z + e) - f) / e;
      pl.x = x; pl.z = z; pl.yaw = Math.atan2(-gz, gx); return;
    }
  }
})();
let started = false, lastSave = 0, discCheck = 0;
function collide(nx, nz) {
  const v = nearestVillage(nx, nz);
  if (v && v.built && VD < 45) for (const c of v.colliders) if (Math.hypot(nx - c.x, nz - c.z) < c.r) return true;
  return heightAt(nx, nz) < WATER - 0.35;
}
function updatePlayer(dt) {
  const def = curBike(), fx = Math.sin(pl.yaw), fz = Math.cos(pl.yaw);
  const hF = heightAt(pl.x + fx * 0.8, pl.z + fz * 0.8), hB = heightAt(pl.x - fx * 0.8, pl.z - fz * 0.8);
  const slope = (hF - hB) / 1.6;
  pathCalc(pl.x, pl.z); nearestVillage(pl.x, pl.z);
  const road = Math.max(P_SURF, VD < 12 ? 1 : 0);
  const vmax = (def.vmax / 3.6) * lerp(def.off, 1, road);
  let a = 0;
  if (input.pedal) a += def.acc * clamp(1 - pl.v / vmax, -1.5, 1);
  a -= 9.81 * slope * (1 - (def.hill || 0)) * 0.55;
  a -= 0.05 * pl.v + 0.006 * pl.v * pl.v * (1 - road * 0.5);
  if (input.brake) a -= 6;
  pl.v = clamp(pl.v + a * dt, 0, 75 / 3.6);
  pl.steerV = lerp(pl.steerV, input.steer, 1 - Math.exp(-dt * 6));
  pl.yaw -= pl.steerV * dt * (1.8 / (1 + pl.v * 0.09)) * Math.min(1, 0.25 + pl.v * 0.45);
  const nx = pl.x + Math.sin(pl.yaw) * pl.v * dt, nz = pl.z + Math.cos(pl.yaw) * pl.v * dt;
  if (collide(nx, nz)) pl.v *= 0.3; else { pl.x = nx; pl.z = nz; }
  const dm = pl.v * dt;
  save.totalM += dm; save.questM += dm; save.coinM += dm;
  while (save.coinM >= 100) { save.coinM -= 100; save.coins += 1; }
  if (save.questM >= questKm() * 1000) {
    const rew = questReward(); save.coins += rew; save.questM -= questKm() * 1000; save.questLvl++;
    toast('✅ Quest geschafft! +' + rew + ' 🪙 · Nächste: ' + questKm().toFixed(2).replace('.', ',') + ' km'); Audio.chime(); persist();
  }
  pl.crank += (input.pedal ? Math.max(pl.v, 1.5) : 0) * dt * 2.2;
  pl.wheel += (pl.v / 0.35) * dt;
  pl.lean = lerp(pl.lean, -pl.steerV * Math.min(pl.v / 6, 1) * 0.32, 1 - Math.exp(-dt * 5));
  pl.pitch = lerp(pl.pitch, -Math.atan(slope), 1 - Math.exp(-dt * 8));
  const h = heightAt(pl.x, pl.z);
  bike.root.position.set(pl.x, h, pl.z);
  bike.root.rotation.set(pl.pitch, pl.yaw, pl.lean, 'YXZ');
  const P = bike.parts; P.rear.rotation.x = pl.wheel; P.fw.rotation.x = pl.wheel; P.front.rotation.y = -pl.steerV * 0.35;
  poseRider(pl.crank);
  Audio.setSpeed(pl.v);
  return h;
}

// ---------------------------------------------------------------- Chunk-Verwaltung
let buildQueue = [];
function updateChunks(budgetMs) {
  const pcx = Math.floor(pl.x / CH), pcz = Math.floor(pl.z / CH);
  buildQueue = [];
  for (let i = -RAD; i <= RAD; i++) for (let j = -RAD; j <= RAD; j++) {
    const key = (pcx + i) + ',' + (pcz + j);
    if (!chunks.has(key)) buildQueue.push([pcx + i, pcz + j, i * i + j * j]);
  }
  buildQueue.sort((a, b) => a[2] - b[2]);
  for (const ch of [...chunks.values()]) if (Math.abs(ch.cx - pcx) > RAD + 1 || Math.abs(ch.cz - pcz) > RAD + 1) disposeChunk(ch);
  const t0 = performance.now();
  while (buildQueue.length && performance.now() - t0 < budgetMs) { const [cx, cz] = buildQueue.shift(); buildChunk(cx, cz); }
}

// ---------------------------------------------------------------- Kamera & Loop
const camPos = new T.Vector3(), camLook = new T.Vector3();
function updateCamera(dt, h, snap) {
  const fx = Math.sin(pl.yaw), fz = Math.cos(pl.yaw), dist = 5.0 + pl.v * 0.08;
  const tx = pl.x - fx * dist, tz = pl.z - fz * dist;
  let ty = h + 2.0 + pl.v * 0.03;
  ty = Math.max(ty, heightAt(tx, tz) + 1.0);
  const k = snap ? 1 : 1 - Math.exp(-dt * 3.2);
  camPos.lerp(_a.set(tx, ty, tz), k);
  camLook.lerp(_b.set(pl.x + fx * 2.5, h + 1.1, pl.z + fz * 2.5), snap ? 1 : 1 - Math.exp(-dt * 6));
  camera.position.copy(camPos); camera.lookAt(camLook);
  sky.position.copy(camera.position);
  sun.position.set(pl.x + SUN_DIR.x * 150, h + SUN_DIR.y * 150, pl.z + SUN_DIR.z * 150);
  sun.target.position.set(pl.x, h, pl.z);
  water.position.set(pl.x, WATER, pl.z);
}
function checkDiscovery() {
  const v = nearestVillage(pl.x, pl.z);
  if (v && VD < 42 && !save.disc.includes(v.key)) {
    save.disc.push(v.key); if (save.disc.length > 400) save.disc.shift();
    save.coins += 30; toast('🏡 Willkommen in ' + v.name + '! +30 🪙'); persist();
  }
}

buildBike(curBike());
$('bikeName').textContent = '🚲 ' + curBike().name;
updateChunks(1e9);
{ const h = heightAt(pl.x, pl.z); bike.root.position.set(pl.x, h, pl.z); updateCamera(0, h, true); }
$('loading').textContent = 'Bereit! 🌿';
$('go').onclick = () => {
  $('start').style.display = 'none'; started = true; Audio.start();
  toast('Quest ' + (save.questLvl + 1) + ': Fahre ' + questKm().toFixed(2).replace('.', ',') + ' km – viel Spaß!');
};

let last = performance.now(), frames = 0, ftime = 0, time = 0;
function loop(now) {
  requestAnimationFrame(loop);
  const dt = Math.min(0.05, (now - last) / 1000); last = now; time += dt;
  windTime.value = time;
  readInput();
  let h;
  if (started && $('shop').style.display !== 'flex') h = updatePlayer(dt);
  else { h = heightAt(pl.x, pl.z); poseRider(pl.crank); }
  updateChunks(started ? 7 : 12);
  for (const n of npcs) updateNpc(n, dt, pl.x, pl.z, pl.v);
  updateCamera(dt, h, false);
  if (started) {
    updateHud(dt, pl.v);
    if ((discCheck -= dt) <= 0) { discCheck = 0.5; checkDiscovery(); }
    if (time - lastSave > 5) { lastSave = time; persist(); }
  }
  // adaptive Auflösung für flüssiges Fahren
  frames++; ftime += dt;
  if (frames >= 90) { if (ftime / frames > 1 / 38 && pixelRatio > 0.9) { pixelRatio -= 0.2; renderer.setPixelRatio(pixelRatio); } frames = 0; ftime = 0; }
  renderer.render(scene, camera);
}
requestAnimationFrame(loop);
addEventListener('resize', () => { camera.aspect = innerWidth / innerHeight; camera.updateProjectionMatrix(); renderer.setSize(innerWidth, innerHeight); });
window.__game = { pl, input, save, npcs, chunks };
