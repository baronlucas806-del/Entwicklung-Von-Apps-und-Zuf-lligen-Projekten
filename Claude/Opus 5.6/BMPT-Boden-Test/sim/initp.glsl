#[compute]
#version 450
layout(local_size_x = 64) in;
#include "common.glslinc"
void main() {
	uint i = gl_GlobalInvocationID.x;
	if (i >= uint(MAXP)) return;
	POS[i] = vec4(0, -999, 0, -1); VEL[i] = vec4(0);
	PA[i] = POS[i]; PB[i] = POS[i];
	free_idx[i] = uint(MAXP) - 1u - i;
	if (i == 0u) free_top = MAXP;
	imageStore(T_P, ivec2(int(i) & 1023, int(i) >> 10), vec4(0, -999, 0, -1));
}
