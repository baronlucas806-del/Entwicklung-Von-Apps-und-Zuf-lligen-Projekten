#[compute]
#version 450
// Wohin zeigt die Maus? p0 = Kamera, p1 = Richtung
layout(local_size_x = 1) in;
#include "common.glslinc"
void main() {
	vec3 o = p0.xyz, d = normalize(p1.xyz);
	float t = 0.2, last = 0.0; bool hit = false;
	for (int k = 0; k < 2500 && t < 400.0; k++) {
		vec3 p = o + d * t;
		float step = 0.5;
		if (over_ground(p.xz)) {
			float dh = p.y - ground(p.xz).x;
			if (dh < 0.0 && p.y > -1.0) { hit = true; break; }
			step = clamp(dh * 0.35, 0.03, 1.5);
		}
		last = t; t += step;
	}
	if (hit) for (int k = 0; k < 8; k++) { float m = 0.5 * (last + t); vec3 p = o + d * m; if (p.y < ground(p.xz).x) t = m; else last = m; }
	pick = vec4(o + d * t, hit ? 1.0 : 0.0);
	camground = vec4(over_ground(o.xz) ? ground(o.xz).x : -1000.0, float(MAXP - max(free_top, 0)), 0, 0);
}
