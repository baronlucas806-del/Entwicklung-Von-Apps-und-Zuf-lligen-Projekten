#[compute]
#version 450
// Explosion stoesst schon fliegende/rollende Kugeln weg
layout(local_size_x = 64) in;
#include "common.glslinc"
void main() {
	uint i = gl_GlobalInvocationID.x;
	if (i >= uint(MAXP) || POS[i].w < 0.0) return;
	vec3 d = POS[i].xyz - vec3(p0.x, p0.y - 0.5 * p0.w, p0.z);
	float l = length(d), r = p0.w * 1.9;
	if (l > r || l < 0.001) return;
	float f = 1.0 - l / r;
	VEL[i].xyz += (d / l + vec3(0, 0.35, 0)) * p1.x * f * 0.7;
	VEL[i].w = 0.0;
}
