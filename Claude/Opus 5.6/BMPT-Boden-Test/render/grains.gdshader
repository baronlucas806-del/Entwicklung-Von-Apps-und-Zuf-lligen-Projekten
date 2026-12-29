shader_type spatial;
render_mode skip_vertex_transform, cull_disabled, specular_schlick_ggx;
#include "grain.gdshaderinc"
// Bewegte Kugeln, Positionen kommen direkt von der Grafikkarte
uniform sampler2D tex_p : filter_nearest, repeat_disable, hint_default_black;
uniform float D = 0.125;
varying flat vec3 col;
varying flat float rr;
varying vec2 q;
void vertex() {
	vec4 p = texelFetch(tex_p, ivec2(INSTANCE_ID & 1023, INSTANCE_ID >> 10), 0);
	q = VERTEX.xy;
	if (p.w < 0.0) {
		VERTEX = vec3(0.0, 0.0, 1.0e6); rr = 0.0; col = vec3(0.0);
	} else {
		uint w = uint(p.w);
		uint s = h1(w ^ (uint(INSTANCE_ID) << 9u));
		col = grain_color(int(w & 7u), 0.35, r01(s), r01(s >> 7u));
		rr = D * (0.52 + 0.13 * r01(s >> 3u));
		VERTEX = (VIEW_MATRIX * vec4(p.xyz, 1.0)).xyz + vec3(q * rr, 0.0);
	}
	NORMAL = vec3(0.0, 0.0, 1.0);
}
void fragment() {
	float d2 = dot(q, q);
	if (d2 > 1.0) discard;
	vec3 n = vec3(q, sqrt(1.0 - d2));
	vec4 cp = PROJECTION_MATRIX * vec4(VERTEX + vec3(0.0, 0.0, n.z * rr), 1.0);
	DEPTH = cp.z / cp.w;
	NORMAL = n;
	float up = (INV_VIEW_MATRIX * vec4(n, 0.0)).y;
	ALBEDO = col * mix(0.72, 1.0, smoothstep(-0.6, 0.6, up));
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
