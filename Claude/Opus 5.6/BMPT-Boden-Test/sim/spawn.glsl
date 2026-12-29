#[compute]
#version 450
// Messung: laesst einen Kugelwuerfel fallen. p0 = Ecke, i0.x = Anzahl, i0.y = Breite in Kugeln
layout(local_size_x = 64) in;
#include "common.glslinc"
void main() {
	int i = int(gl_GlobalInvocationID.x);
	if (i >= i0.x) return;
	int b = i0.y;
	vec3 g = vec3(float(i % b), float(i / (b * b)), float((i / b) % b));
	uint h = hash3(uint(i), uint(FRAME), 21u);
	vec3 p = p0.xyz + g * D * 1.04 + (vec3(rnd(h), rnd(h >> 4), rnd(h >> 8)) - 0.5) * 0.03 * D;
	float r = rnd(h >> 6);
	emit_grain(p, vec3(0, -1, 0), r < 0.08 ? 3u : (r < 0.16 ? 4u : 2u), h >> 13);
}
