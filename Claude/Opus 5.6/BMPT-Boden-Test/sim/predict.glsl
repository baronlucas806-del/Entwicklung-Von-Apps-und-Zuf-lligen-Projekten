#[compute]
#version 450
layout(local_size_x = 64) in;
#include "common.glslinc"
void main() {
	uint i = gl_GlobalInvocationID.x;
	if (i >= uint(MAXP)) return;
	vec4 p = POS[i];
	if (p.w < 0.0) { PA[i].w = -1.0; PB[i].w = -1.0; return; }
	vec3 v = VEL[i].xyz;
	v.y -= GRAV * DT;
	v *= 0.998;
	VEL[i].xyz = v;
	vec3 q = p.xyz + v * DT;
	PA[i] = vec4(q, p.w);
	PB[i] = PA[i];
	uint k = hkey(ivec3(floor(q / (D * REACH))));
	uint s = atomicAdd(GCOUNT[k], 1u);
	if (s < BUCKET) GITEM[k * BUCKET + s] = i;
}
