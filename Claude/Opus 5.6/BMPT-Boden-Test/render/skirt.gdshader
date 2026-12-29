shader_type spatial;
render_mode skip_vertex_transform, cull_disabled;
#include "grain.gdshaderinc"
// Seitenwaende der Insel. UV.y = 1 oben
uniform sampler2D tex_h : filter_nearest, repeat_disable, hint_default_black;
uniform float D = 0.125;
uniform int N = 1024;
varying vec3 wpos;
varying float top;
void vertex() {
	ivec2 c = clamp(ivec2(floor(VERTEX.xz / D + 0.5 * float(N))), ivec2(0), ivec2(N - 1));
	top = texelFetch(tex_h, c, 0).r;
	vec3 w = VERTEX;
	w.y = mix(-0.6, top - 0.3 * D, UV.y);
	wpos = w;
	VERTEX = (VIEW_MATRIX * vec4(w, 1.0)).xyz;
	NORMAL = (VIEW_MATRIX * vec4(NORMAL, 0.0)).xyz;
}
void fragment() {
	vec2 pc = vec2(wpos.x + wpos.z, wpos.y);
	vec2 g = pc / D; g.x += 0.5 * mod(floor(g.y), 2.0);
	ivec2 gi = ivec2(floor(g)) + 4096;
	uint s = h1(uint(gi.x) ^ h1(uint(gi.y)));
	float depth = top - wpos.y + 0.12 * sin(pc.x * 1.7) + 0.08 * sin(pc.x * 4.1);
	int m = depth < 0.55 ? 1 : (r01(s >> 4u) < 0.1 ? 3 : 2);
	if (wpos.y < 0.0) m = 4;
	vec2 f = (fract(g) - 0.5) * 2.0;
	float fine = 1.0 - smoothstep(0.15, 0.6, fwidth(g.x) + fwidth(g.y));
	ALBEDO = grain_color(m, 0.4, r01(s), r01(s >> 7u)) * mix(0.92, mix(0.78, 1.0, smoothstep(1.15, 0.2, length(f))), fine);
	ROUGHNESS = 0.9;
}

// Weiches Licht wie bei Knete: auch die abgewandte Seite bleibt hell
void light() {
	float nl = dot(NORMAL, LIGHT);
	float w = clamp(nl * 0.62 + 0.38, 0.0, 1.0);
	DIFFUSE_LIGHT += w * w * mix(0.12, 1.0, ATTENUATION) * LIGHT_COLOR / PI * 1.12;
	vec3 hv = normalize(LIGHT + VIEW);
	SPECULAR_LIGHT += pow(max(dot(NORMAL, hv), 0.0), 14.0) * 0.045 * ATTENUATION * LIGHT_COLOR;
}
