#[compute]
#version 450
// Lockerer Boden zerfliesst langsam wie kinetischer Sand, bis er flach genug liegt.
layout(local_size_x = 8, local_size_y = 8) in;
#include "common.glslinc"
const ivec2 DIRS[8] = ivec2[](ivec2(1,0), ivec2(-1,0), ivec2(0,1), ivec2(0,-1), ivec2(1,1), ivec2(-1,1), ivec2(1,-1), ivec2(-1,-1));
void main() {
	int ph = (FRAME * 2 + i0.x * 4 + i0.x) % 9;
	ivec2 c = ivec2(gl_GlobalInvocationID.xy) * 3 + ivec2(ph % 3, ph / 3);
	if (!inside(c)) return;
	int i = cidx(c);
	int avail = LOOSE[i];
	if (avail <= 0) return;
	int hi = H[i];
	uint hs = hash3(uint(c.x), uint(c.y), uint(FRAME) + 77u);
	float bestv = 0.0, bestw = 0.0; ivec2 bd = ivec2(0);
	for (int k = 0; k < 8; k++) {
		ivec2 q = c + DIRS[k];
		if (!inside(q)) continue;
		float ex = float(hi - H[cidx(q)]) / FIX - SLOPE_REST * length(vec2(DIRS[k])) * D;
		float w = ex * (0.35 + rnd(hash1(hs + uint(k))));   // zufaellige Richtung, sonst entstehen Rillen
		if (ex > 0.0 && w > bestw) { bestw = w; bestv = ex; bd = DIRS[k]; }
	}
	if (bestv < 0.02 * D) return;
	int m = min(min(int(bestv * CREEP * FIX), LFIX / 2), avail);
	if (m <= 0) return;
	int j = cidx(c + bd);
	atomicAdd(H[i], -m); atomicAdd(H[j], m);
	atomicAdd(LOOSE[i], -m); atomicAdd(LOOSE[j], m);
	// Farbe wandert mit
	uint h = hash3(uint(c.x), uint(c.y), uint(FRAME) + 131u);
	if (rnd(h) < float(m) / float(LFIX)) MAT[j] = pack_rest(MAT[i] & 255u, c + bd, hash1(h));
}
