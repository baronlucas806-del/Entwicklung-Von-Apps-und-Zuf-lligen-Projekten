uint h1(uint x) { x ^= x >> 16u; x *= 0x7feb352du; x ^= x >> 15u; x *= 0x846ca68bu; x ^= x >> 16u; return x; }
float r01(uint h) { return float(h & 0xffffffu) / 16777216.0; }
vec3 lin(vec3 c) { return pow(c, vec3(2.2)); }
// Grossflaechiger Farbverlauf, damit der Boden nicht gleichmaessig aussieht
float tint(vec2 w) {
	float a = sin(w.x * 0.42 + 1.7 * sin(w.y * 0.31)) + sin(w.y * 0.53 + 1.3 * sin(w.x * 0.27 + 2.0));
	float b = sin(w.x * 1.7 + w.y * 1.1) * sin(w.y * 1.9 - w.x * 0.7);
	return clamp(0.5 + 0.22 * a + 0.12 * b, 0.0, 1.0);
}
// Farben aus dem Referenzvideo: 0 Gras 1 Erde 2 Sand 3 Stein 4 dunkle Erde
// t = Verlauf, a und b = Zufall pro Kugel
vec3 grain_color(int m, float t, float a, float b) {
	vec3 c;
	if (m == 0) c = mix(vec3(0.455, 0.545, 0.325), vec3(0.565, 0.60, 0.295), smoothstep(0.35, 0.95, t));
	else if (m == 1) c = mix(vec3(0.645, 0.505, 0.365), vec3(0.725, 0.585, 0.43), t);
	else if (m == 2) c = mix(vec3(1.0, 0.92, 0.77), vec3(0.98, 0.87, 0.71), t);
	else if (m == 3) c = vec3(0.71, 0.65, 0.57);
	else c = vec3(0.53, 0.415, 0.30);
	// die meisten fast gleich hell, wenige deutlich dunkler
	float dark = smoothstep(0.86, 1.0, a) * 0.16;
	return lin(c * (0.955 + 0.07 * b - dark));
}
