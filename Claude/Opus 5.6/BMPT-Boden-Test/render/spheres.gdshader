shader_type spatial;
render_mode skip_vertex_transform, cull_disabled, specular_schlick_ggx;
#include "grain.gdshaderinc"
// Oberste Kugelschicht des ruhigen Bodens
uniform sampler2D tex_h : filter_nearest, repeat_disable, hint_default_black;
uniform sampler2D tex_m : filter_nearest, repeat_disable, hint_default_black;
const int PATCH_CELLS = 4096;
uniform float D = 0.125;
uniform int N = 1024;
uniform float sphere_dist = 90.0;
varying flat vec3 col;
varying flat vec3 sn;
varying flat float rr;
varying flat float ao;
varying vec2 q;
float hh(ivec2 c) { return texelFetch(tex_h, clamp(c, ivec2(0), ivec2(N - 1)), 0).r; }
void vertex() {
	vec3 wp = (MODEL_MATRIX * vec4(0.0, 0.0, 0.0, 1.0)).xyz;
	ivec2 c = ivec2(floor(wp.xz / D + 0.5 * float(N)));
	float h = hh(c);
	// An steilen Stellen liegen weitere Kugeln unter der obersten, sonst saehe man Stufen
	int level = INSTANCE_ID / PATCH_CELLS;
	bool skip = false;
	if (level > 0) {
		float lo = min(min(hh(c + ivec2(1, 0)), hh(c - ivec2(1, 0))), min(hh(c + ivec2(0, 1)), hh(c - ivec2(0, 1))));
		h -= float(level) * D * 0.88;
		skip = h < lo + 0.15 * D;
	}
	vec4 m = texelFetch(tex_m, clamp(c, ivec2(0), ivec2(N - 1)), 0);
	uint s = h1(uint(c.x) ^ h1(uint(c.y) ^ h1(uint(m.g * 255.0 + 256.0 * m.b * 255.0) + uint(level) * 65536u)));
	int mat = int(m.r * 255.0 + 0.5);
	col = grain_color(mat, tint(wp.xz), r01(s), r01(s >> 7u));
	ao = m.a;
	sn = normalize(vec3(hh(c - ivec2(2, 0)) - hh(c + ivec2(2, 0)), 4.0 * D, hh(c - ivec2(0, 2)) - hh(c + ivec2(0, 2))));
	rr = D * (0.54 + 0.17 * r01(s >> 3u));
	vec3 ctr = vec3(wp.x + (m.g - 0.5) * D, h - rr * 0.92, wp.z + (m.b - 0.5) * D);
	ctr -= sn * D * 0.42 * r01(s >> 11u);   // manche stecken tiefer als andere
	if (level > 0) ctr.xz += (vec2(r01(s >> 5u), r01(s >> 9u)) - 0.5) * 0.4 * D;
	vec3 v = (VIEW_MATRIX * vec4(ctr, 1.0)).xyz;
	float fade = 1.0 - smoothstep(sphere_dist * 0.85, sphere_dist, distance(ctr, CAMERA_POSITION_WORLD));
	rr *= skip ? 0.0 : fade;
	q = VERTEX.xy;
	VERTEX = v + vec3(q * rr, 0.0);
	NORMAL = vec3(0.0, 0.0, 1.0);
}
void fragment() {
	float d2 = dot(q, q);
	if (d2 > 1.0) discard;
	vec3 n = vec3(q, sqrt(1.0 - d2));
	vec4 cp = PROJECTION_MATRIX * vec4(VERTEX + vec3(0.0, 0.0, n.z * rr), 1.0);
	DEPTH = cp.z / cp.w;
	NORMAL = normalize(mix((VIEW_MATRIX * vec4(sn, 0.0)).xyz, n, 0.72));
	vec3 nw = (INV_VIEW_MATRIX * vec4(n, 0.0)).xyz;
	float crease = smoothstep(-0.25, 0.7, dot(nw, sn));
	ALBEDO = col * mix(0.66, 1.0, crease) * mix(0.42, 1.0, ao);
	ROUGHNESS = 0.75;
	SPECULAR = 0.25;
}

// Weiches Licht wie bei Knete: auch die abgewandte Seite bleibt hell
void light() {
	float nl = dot(NORMAL, LIGHT);
	float w = clamp(nl * 0.62 + 0.38, 0.0, 1.0);
	DIFFUSE_LIGHT += w * w * mix(0.12, 1.0, ATTENUATION) * LIGHT_COLOR / PI * 1.12;
	vec3 hv = normalize(LIGHT + VIEW);
	SPECULAR_LIGHT += pow(max(dot(NORMAL, hv), 0.0), 14.0) * 0.045 * ATTENUATION * LIGHT_COLOR;
}
