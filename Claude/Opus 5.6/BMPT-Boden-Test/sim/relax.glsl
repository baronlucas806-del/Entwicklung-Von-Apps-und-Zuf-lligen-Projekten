#[compute]
#version 450
// Zu steile Stellen rutschen: oberste Schicht loest sich und rollt als Kugel los.
layout(local_size_x = 8, local_size_y = 8) in;
#include "common.glslinc"
const ivec2 DIRS[12] = ivec2[](ivec2(1,0), ivec2(-1,0), ivec2(0,1), ivec2(0,-1), ivec2(1,1), ivec2(-1,1), ivec2(1,-1), ivec2(-1,-1), ivec2(3,0), ivec2(-3,0), ivec2(0,3), ivec2(0,-3));
void main() {
	int ph = FRAME % 9;
	ivec2 c = ivec2(gl_GlobalInvocationID.xy) * 3 + ivec2(ph % 3, ph / 3);
	if (!inside(c)) return;
	int i = cidx(c);
	int hi = H[i];
	float h = float(hi) / FIX;
	bool loose = LOOSE[i] > LFIX / 2;
	float slope = loose ? SLOPE_LOOSE : SLOPE_FIRM;
	uint hs = hash3(uint(c.x), uint(c.y), uint(FRAME));
	float bestv = 0.0; ivec2 bd = ivec2(0);
	for (int k = 0; k < 12; k++) {
		ivec2 q = c + DIRS[k];
		float hn = inside(q) ? float(H[cidx(q)]) / FIX : (loose ? h - 1.0 : h);
		float dist = length(vec2(DIRS[k])) * D;
		float ex = (h - hn) - slope * dist - 0.5 * LAYER;
		ex += 0.02 * D * rnd(hash1(hs + uint(k)));
		if (h - hn > slope * dist + 0.5 * LAYER && ex > bestv) { bestv = ex; bd = DIRS[k]; }
	}
	if (bestv <= 0.0 || h < 0.3) return;
	int n = clamp(int(bestv / (2.0 * LAYER)), 1, loose ? 4 : 3);
	vec2 w = cell_center(c);
	vec2 dir = normalize(vec2(bd));
	uint top = MAT[i] & 255u;
	float h0 = float(H0[i]) / FIX;
	int done = 0;
	for (int k = 0; k < n; k++) {
		uint hk = hash3(hs, uint(k), 17u);
		float y = h - float(k) * LAYER + 0.3 * R;
		vec2 j = (vec2(rnd(hk), rnd(hk >> 5)) - 0.5) * 0.3 * D;
		uint m = k == 0 ? top : (loose ? top : mat_at(c, max(h0 - y, LAYER), top));
		vec2 out2 = w + j + dir * D * 0.35;
		if (!emit_grain(vec3(out2.x, y, out2.y), vec3(dir.x, 0.0, dir.y) * (0.5 + 0.6 * rnd(hk >> 3)), m, hk >> 11)) break;
		done++;
	}
	if (done == 0) {   // keine freie Kugel: Masse direkt weitergeben
		ivec2 q = c + ivec2(sign(vec2(bd)));
		if (inside(q)) { atomicAdd(H[cidx(q)], LFIX); atomicAdd(LOOSE[cidx(q)], LFIX); MAT[cidx(q)] = MAT[i]; done = 1; }
		else return;
	}
	atomicAdd(H[i], -done * LFIX);
	LOOSE[i] = max(0, LOOSE[i] - done * LFIX);
	float nh = h - float(done) * LAYER;
	uint hn = hash3(hs, uint(done), 13u);
	uint nm = loose && LOOSE[i] > 0 ? top : mat_at(c, max(h0 - nh, LAYER), top);
	MAT[i] = pack_rest(nm, c, hn);
}
