#[compute]
#version 450
// Explosion: Krater ausheben, jede entfernte Schicht wird zu echten Kugeln.
// p0 = Mitte + Radius, p1.x = Auswurf-Tempo, i0.xy = erste Zelle
layout(local_size_x = 8, local_size_y = 8) in;
#include "common.glslinc"
void main() {
	ivec2 c = i0.xy + ivec2(gl_GlobalInvocationID.xy);
	if (!inside(c)) return;
	vec2 w = cell_center(c);
	float rho = length(w - p0.xz), rad = p0.w;
	int i = cidx(c);
	if (rho < rad * 1.35) LOOSE[i] = max(LOOSE[i], int(0.35 * rad * FIX * (1.35 - rho / rad)));
	uint hs = hash3(uint(c.x), uint(c.y), uint(FRAME));
	float rr = rad * (0.93 + 0.14 * rnd(hs));
	if (rho >= rr) return;
	float h = float(H[i]) / FIX;
	float cy = p0.y + 0.18 * rad;
	float bottom = max(cy - sqrt(rr * rr - rho * rho) * 0.95, 0.4);
	int n = clamp(int((h - bottom) / LAYER), 0, 56);
	if (n <= 0) return;
	float h0 = float(H0[i]) / FIX;
	uint top = MAT[i] & 255u;
	float loose = float(LOOSE[i]) / FIX;
	int done = 0;
	for (int k = 0; k < n; k++) {
		float y = h - (float(k) + 0.5) * LAYER;
		uint hk = hash3(hs, uint(k), 7u);
		vec3 p = vec3(w.x + (rnd(hk) - 0.5) * 0.3 * D, y, w.y + (rnd(hash1(hk)) - 0.5) * 0.3 * D);
		vec3 dir = p - vec3(p0.x, p0.y - 0.75 * rad, p0.z);
		float dist = length(dir) / rad;
		// Klumpen aus etwa 4x4x4 Kugeln fliegen gemeinsam
		uint cl = hash3(uint(c.x + (k >> 3)) >> 2, uint(c.y) >> 2, uint(k >> 2) + uint(FRAME) * 64u);
		vec3 jit = vec3(rnd(cl >> 3) - 0.5, rnd(cl >> 5) * 0.8, rnd(cl >> 7) - 0.5) * 0.6
			+ vec3(rnd(hk >> 3) - 0.5, rnd(hk >> 5) - 0.5, rnd(hk >> 7) - 0.5) * 0.10;
		dir = normalize(dir + jit * rad);
		float shallow = 1.0 - clamp(float(k) * LAYER / (rad * 0.9), 0.0, 1.0);
		float sp = p1.x * (0.22 + 0.78 * shallow) * (0.30 + 0.95 * rnd(cl >> 2) + 0.06 * rnd(hk >> 2)) * clamp(1.5 - 0.6 * dist, 0.4, 1.2);
		uint m = k == 0 ? top : mat_at(c, max(h0 - y, LAYER), top);
		if (!emit_grain(p, dir * sp, m, hk >> 11)) break;
		done++;
	}
	if (done == 0) return;
	atomicAdd(H[i], -done * LFIX);
	float nh = h - float(done) * LAYER;
	uint hn = hash3(hs, uint(done), 13u);
	MAT[i] = pack_rest(mat_at(c, max(h0 - nh, LAYER), top), c, hn);
}
