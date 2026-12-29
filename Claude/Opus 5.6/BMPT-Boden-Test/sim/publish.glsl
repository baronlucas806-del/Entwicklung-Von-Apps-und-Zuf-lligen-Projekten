#[compute]
#version 450
// Schreibt Hoehen und Farben fuer das Zeichnen und die glatte Hoehe fuer die Physik.
layout(local_size_x = 8, local_size_y = 8) in;
#include "common.glslinc"
int hc(ivec2 c) { c = clamp(c, ivec2(0), ivec2(N - 1)); return H[c.x + c.y * N]; }
void main() {
	ivec2 c = ivec2(gl_GlobalInvocationID.xy);
	if (!inside(c)) return;
	int i = cidx(c);
	int h = H[i];
	int s = 4 * h + 2 * (hc(c + ivec2(1,0)) + hc(c - ivec2(1,0)) + hc(c + ivec2(0,1)) + hc(c - ivec2(0,1)))
		+ hc(c + ivec2(1,1)) + hc(c + ivec2(-1,1)) + hc(c + ivec2(1,-1)) + hc(c - ivec2(1,1));
	HS[i] = float(s) / (16.0 * FIX);
	if (i0.x == 1) return;
	float hf = float(h) / FIX;
	float occ = 0.0;
	const float rs[3] = float[](3.0, 8.0, 18.0);
	for (int r = 0; r < 3; r++) for (int k = 0; k < 6; k++) {
		float a = (float(k) + 0.33 * float(r)) * 1.0472;
		ivec2 q = c + ivec2(round(vec2(cos(a), sin(a)) * rs[r]));
		float dh = float(hc(q)) / FIX - hf;
		occ += clamp(dh / (rs[r] * D), 0.0, 1.6);
	}
	float ao = clamp(1.0 - occ / 18.0 * 1.15, 0.0, 1.0);
	uint m = MAT[i];
	imageStore(T_H, c, vec4(hf, 0, 0, 0));
	imageStore(T_M, c, vec4(float(m & 255u) / 255.0 , float(m >> 8 & 255u) / 255.0, float(m >> 16 & 255u) / 255.0, ao));
}
