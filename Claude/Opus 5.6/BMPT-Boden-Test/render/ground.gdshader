shader_type spatial;
render_mode skip_vertex_transform, specular_schlick_ggx;
#include "grain.gdshaderinc"
// Flaeche unter den Kugeln: fuellt Luecken, wirft Schatten und ersetzt weit weg die Kugeln
uniform sampler2D tex_h : filter_nearest, repeat_disable, hint_default_black;
uniform sampler2D tex_m : filter_nearest, repeat_disable, hint_default_black;
uniform float D = 0.125;
uniform int N = 1024;
uniform float sphere_dist = 90.0;
varying vec3 wpos;
varying vec3 wn;
float hh(ivec2 c) { return texelFetch(tex_h, clamp(c, ivec2(0), ivec2(N - 1)), 0).r; }
vec3 mc(ivec2 c, float tt) { return grain_color(int(texelFetch(tex_m, clamp(c, ivec2(0), ivec2(N - 1)), 0).r * 255.0 + 0.5), tt, 0.5, 0.5); }
void vertex() {
	vec3 w = (MODEL_MATRIX * vec4(VERTEX, 1.0)).xyz;
	ivec2 c = ivec2(round(w.xz / D + 0.5 * float(N)));
	float a = hh(c), b = hh(c - ivec2(1, 0)), d = hh(c - ivec2(0, 1)), e = hh(c - ivec2(1, 1));
	w.y = min(min(a, b), min(d, e)) * 0.5 + 0.125 * (a + b + d + e) - 0.30 * D;
	wn = normalize(vec3(hh(c - ivec2(2, 0)) - hh(c + ivec2(1, 0)), 3.0 * D, hh(c - ivec2(0, 2)) - hh(c + ivec2(0, 1))));
	wpos = w;
	VERTEX = (VIEW_MATRIX * vec4(w, 1.0)).xyz;
	NORMAL = (VIEW_MATRIX * vec4(wn, 0.0)).xyz;
}
void fragment() {
	vec3 n = normalize(wn);
	float dist = length(VERTEX);
	ivec2 c = ivec2(floor(wpos.xz / D + 0.5 * float(N)));
	vec4 m = texelFetch(tex_m, clamp(c, ivec2(0), ivec2(N - 1)), 0);
	// Kugelmuster, an steilen Waenden von der Seite
	vec2 pc = wpos.xz;
	if (n.y < 0.6) pc = abs(n.x) > abs(n.z) ? wpos.zy : wpos.xy;
	vec2 g = pc / D; g.x += 0.5 * mod(floor(g.y), 2.0);
	ivec2 gi = ivec2(floor(g)) + 4096;
	uint s = h1(uint(gi.x) ^ h1(uint(gi.y)));
	float tt = tint(wpos.xz);
	vec3 col = grain_color(int(m.r * 255.0 + 0.5), tt, r01(s), r01(s >> 7u));
	float near = 1.0 - smoothstep(sphere_dist * 0.85, sphere_dist, dist);
	// Zwischen den Kugeln: gleiche Farbe, weich verlaufend
	vec2 fc = wpos.xz / D + 0.5 * float(N) - 0.5;
	ivec2 b0 = ivec2(floor(fc)); vec2 ff = fract(fc);
	vec3 sm = mix(mix(mc(b0, tt), mc(b0 + ivec2(1, 0), tt), ff.x), mix(mc(b0 + ivec2(0, 1), tt), mc(b0 + ivec2(1, 1), tt), ff.x), ff.y);
	vec2 f = (fract(g) - 0.5) * 2.0;
	float fine = 1.0 - smoothstep(0.4, 1.4, fwidth(g.x) + fwidth(g.y));
	float shade = mix(0.90, mix(0.62, 1.04, smoothstep(1.2, 0.25, length(f))), fine);
	ALBEDO = mix(col * shade, sm * 0.90, near) * mix(0.42, 1.0, m.a);
	NORMAL = normalize((VIEW_MATRIX * vec4(n, 0.0)).xyz);
	ROUGHNESS = 0.85;
	SPECULAR = 0.2;
}

// Weiches Licht wie bei Knete: auch die abgewandte Seite bleibt hell
void light() {
	float nl = dot(NORMAL, LIGHT);
	float w = clamp(nl * 0.62 + 0.38, 0.0, 1.0);
	DIFFUSE_LIGHT += w * w * mix(0.12, 1.0, ATTENUATION) * LIGHT_COLOR / PI * 1.12;
	vec3 hv = normalize(LIGHT + VIEW);
	SPECULAR_LIGHT += pow(max(dot(NORMAL, hv), 0.0), 14.0) * 0.045 * ATTENUATION * LIGHT_COLOR;
}
