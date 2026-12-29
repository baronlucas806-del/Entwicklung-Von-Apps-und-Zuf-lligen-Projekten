#[compute]
#version 450
layout(local_size_x = 8, local_size_y = 8) in;
#include "common.glslinc"
float vn(vec2 p, uint s) {
	ivec2 i = ivec2(floor(p)); vec2 f = fract(p); f = f * f * (3.0 - 2.0 * f);
	float a = rnd(hash3(uint(i.x), uint(i.y), s)), b = rnd(hash3(uint(i.x + 1), uint(i.y), s));
	float c = rnd(hash3(uint(i.x), uint(i.y + 1), s)), d = rnd(hash3(uint(i.x + 1), uint(i.y + 1), s));
	return mix(mix(a, b, f.x), mix(c, d, f.x), f.y) * 2.0 - 1.0;
}
float fbm(vec2 p, uint s) { float v = 0.0, a = 0.5; for (int i = 0; i < 5; i++) { v += a * vn(p, s + uint(i)); p = p * 2.03 + 17.1; a *= 0.5; } return v; }
void main() {
	ivec2 c = ivec2(gl_GlobalInvocationID.xy);
	if (!inside(c)) return;
	vec2 w = cell_center(c);
	float S = worldsize();
	float h = BASE + 1.6 * fbm(w / 26.0, 11u) + 0.35 * fbm(w / 6.0, 31u);
	// Huegel hinten, vorne steil wie im Video, oben flach
	vec2 q = (w - vec2(0.02 * S, -0.27 * S)) / vec2(0.33 * S, 0.22 * S);
	q += 0.16 * vec2(fbm(w / 14.0, 51u), fbm(w / 14.0, 61u));
	float e = length(q);
	float k = 1.0 - smoothstep(0.42, 1.08, e);
	h += HILL * k * (1.0 + 0.12 * fbm(w / 10.0, 71u)) ;
	// kleiner spitzer Huegel links vorne
	float e2 = length(w - vec2(-0.3 * S, 0.16 * S)) / (0.10 * S);
	h += 0.36 * HILL * pow(max(0.0, 1.0 - e2), 1.2);
	h += (rnd(hash3(uint(c.x), uint(c.y), 91u)) - 0.5) * 0.35 * LAYER;
	int i = cidx(c);
	H[i] = int(h * FIX); H0[i] = H[i]; LOOSE[i] = 0;
	float g = fbm(w / 11.0, 101u) + 0.35 * fbm(w / 1.7, 111u);
	uint hs = hash3(uint(c.x), uint(c.y), 3u);
	uint m = g > 0.04 ? 0u : 1u;
	if (k > 0.02 && k < 0.97 && g < 0.35) m = 1u;       // Hang ohne Gras
	if (rnd(hs) < 0.012) m = 2u; else if (m == 1u && rnd(hs) < 0.05) m = 4u;
	MAT[i] = pack_rest(m, c, hash1(hs));
}
