#[compute]
#version 450
// Kugeln schieben sich auseinander, reiben aneinander und liegen auf dem Boden.
// i0.x = 0: PA -> PB, 1: PB -> PA
layout(local_size_x = 64) in;
#include "common.glslinc"
// Zellplatz wie in predict
#define PRED(i) (POS[i].xyz + VEL[i].xyz * DT)
vec4 rd(uint i) { return i0.x == 0 ? PA[i] : PB[i]; }
void main() {
	uint i = gl_GlobalInvocationID.x;
	if (i >= uint(MAXP)) return;
	vec4 p4 = POS[i];
	if (p4.w < 0.0) return;
	vec3 p = rd(i).xyz, old = p4.xyz;
	ivec3 g = ivec3(floor(PRED(i) / (D * REACH)));
	vec3 sum = vec3(0); float cnt = 0.0;
	for (int y = -1; y <= 1; y++) for (int z = -1; z <= 1; z++) for (int x = -1; x <= 1; x++) {
		uint k = hkey(g + ivec3(x, y, z));
		uint n = min(GCOUNT[k], BUCKET);
		for (uint s = 0u; s < n; s++) {
			uint j = GITEM[k * BUCKET + s];
			if (j == i) continue;
			vec3 q = rd(j).xyz;
			vec3 d = p - q;
			float l2 = dot(d, d);
			if (l2 >= D * D * REACH * REACH) continue;
			float l = sqrt(l2);
			vec3 nn = l > 1e-5 ? d / l : normalize(vec3(rnd(hash1(i)) - 0.5, 0.5, rnd(hash1(j)) - 0.5));
			float pen = D - l;
			vec3 rel = (p - old) - (q - POS[j].xyz);
			vec3 c;
			if (pen > 0.0) {            // zu nah: wegschieben und reiben
				c = nn * pen * 0.5;
				vec3 tg = rel - nn * dot(rel, nn);
				float tl = length(tg);
				if (tl > 1e-6) c -= tg * 0.5 * min(1.0, MU_GRAIN * pen / tl);
			} else {                    // fast beruehrt: kleben
				c = nn * pen * 0.5 * COHESION;
			}
			c -= rel * 0.5 * VISCO;
			sum += c; cnt += 1.0;
		}
	}
	if (cnt > 0.0) p += sum / cnt * min(1.0 + 0.12 * cnt, 1.6);
	if (over_ground(p.xz)) {
		vec3 gr = ground(p.xz);
		vec3 n = normalize(vec3(-gr.y, 1.0, -gr.z));
		float pen = (gr.x + 0.75 * R - p.y) * n.y;
		if (pen > 0.0) {
			pen = min(pen, 0.6 * D);
			p += n * pen;
			vec3 rel = p - old;
			vec3 tg = rel - n * dot(rel, n);
			float tl = length(tg);
			if (tl > 1e-6) p -= tg * min(1.0, MU_GROUND * pen / tl);
		}
	}
	vec4 o = vec4(p, p4.w);
	if (i0.x == 0) PB[i] = o; else PA[i] = o;
}
