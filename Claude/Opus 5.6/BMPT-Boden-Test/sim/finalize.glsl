#[compute]
#version 450
// Neues Tempo, und wer liegen bleibt, wird wieder ruhiger Boden. i0.x = Quelle, i0.y = Ablegen erlaubt
layout(local_size_x = 64) in;
#include "common.glslinc"
void main() {
	uint i = gl_GlobalInvocationID.x;
	if (i >= uint(MAXP)) return;
	ivec2 tc = ivec2(int(i) & 1023, int(i) >> 10);
	vec4 p4 = POS[i];
	if (p4.w < 0.0) return;
	vec3 p = (i0.x == 0 ? PA[i] : PB[i]).xyz;
	vec3 v0 = VEL[i].xyz;
	vec3 v = (p - p4.xyz) / DT;
	float cap = length(v0) + 1.2, sp = length(v);
	if (sp > cap) { v *= cap / sp; sp = cap; }
	bool dead = p.y < -40.0 || any(isnan(p));
	float rest = VEL[i].w;
	if (over_ground(p.xz)) {
		float gh = ground(p.xz).x;
		if (p.y < gh - 6.0 * D) p.y = gh + R;
		if (p.y < gh + 1.6 * R) {
			v *= 0.94;   // klebt am Boden
			rest = sp < 0.35 ? rest + 1.0 : max(0.0, rest - 1.0);
			uint hr = hash3(i, uint(FRAME), 9u);
			if (i0.y == 1 && rest > 6.0 + float(hr & 7u)) {
				// liegen bleiben, nur in tiefe Loecher rutscht sie noch
				ivec2 c = clamp(cell_of(p.xz), ivec2(0), ivec2(N - 1)), best = c;
				int bh = H[cidx(c)] - 2 * LFIX;   // Klumpen duerfen Klumpen bleiben
				for (int z = -1; z <= 1; z++) for (int x = -1; x <= 1; x++) {
					ivec2 q = c + ivec2(x, z);
					if (!inside(q)) continue;
					int hq = H[cidx(q)];
					if (hq < bh) { bh = hq; best = q; }
				}
				int ci = cidx(best);
				atomicAdd(H[ci], LFIX);
				atomicAdd(LOOSE[ci], LFIX);
				uint w = uint(p4.w);
				vec2 off = clamp((p.xz - cell_center(best)) / D + 0.5, 0.12, 0.88) * 255.0;
				MAT[ci] = pack_mat(w & 7u, uint(off.x), uint(off.y), w >> 3);
				dead = true;
			}
		} else rest = max(0.0, rest - 1.0);
	}
	if (dead) {
		POS[i] = vec4(0, -999, 0, -1); VEL[i] = vec4(0);
		int t = atomicAdd(free_top, 1);
		free_idx[t] = i;
		imageStore(T_P, tc, vec4(0, -999, 0, -1));
		return;
	}
	POS[i] = vec4(p, p4.w);
	VEL[i] = vec4(v, rest);
	imageStore(T_P, tc, vec4(p, p4.w));
}
