class_name GroundSim
extends RefCounted
## Boden-Simulation. Laeuft komplett auf der Grafikkarte.

const SHADERS := ["init", "initp", "blast", "blastp", "spawn", "predict", "solve", "finalize", "relax", "creep", "publish", "pick"]

var d := 0.125            # Kugelgroesse in m
var n := 1024             # Zellen pro Seite
var maxp := 1 << 20       # Platz fuer bewegte Kugeln
var gxz := 256
var gy := 64
var iterations := 3
var hill := 0.0            # 0 = passend zur Kartengroesse
var base := 7.0
var layer := 0.0
# Verhalten wie kinetischer Sand
var mu_ground := 0.9
var mu_grain := 0.6
var slope_loose := 1.25   # steiler als das bricht lockerer Boden sofort ab
var slope_firm := 2.4     # das Gleiche fuer festen Boden
var slope_rest := 0.40    # so flach zerfliesst er am Ende
var creep := 0.25         # Tempo beim Zerfliessen
var cohesion := 0.35
var visco := 0.12

var tex_h := Texture2DRD.new()
var tex_m := Texture2DRD.new()
var tex_p := Texture2DRD.new()

var pick := Vector4.ZERO          # Zielpunkt unter der Maus
var cam_ground := -1000.0
var moving := 0                   # bewegte Kugeln gerade

var _rd: RenderingDevice
var _sh := {}
var _pipe := {}
var _set := {}
var _buf := {}
var _tex := {}
var _frame := 0
var _reading := false

func setup() -> void:
	layer = d * 0.867
	if hill <= 0.0: hill = 0.115 * n * d
	RenderingServer.call_on_render_thread(_setup_rt)

func _setup_rt() -> void:
	_rd = RenderingServer.get_rendering_device()
	var cells := n * n
	var g := gxz * gxz * gy
	var sizes := {0: cells * 4, 1: cells * 4, 2: cells * 4, 3: cells * 4, 4: cells * 4, 5: maxp * 16, 6: maxp * 16, 7: maxp * 16, 8: maxp * 16, 9: 16 + maxp * 4, 10: g * 4, 11: g * 24, 12: 32}
	for k in sizes:
		_buf[k] = _rd.storage_buffer_create(sizes[k])
	var pf := PackedFloat32Array([d, layer, d * 0.5, 1.0 / 60.0]).to_byte_array()
	pf.append_array(PackedInt32Array([n, maxp, gxz, gy]).to_byte_array())
	pf.append_array(PackedFloat32Array([9.81, mu_ground, mu_grain, slope_loose, slope_firm, hill, base, cohesion, slope_rest, creep, visco, 0.0]).to_byte_array())
	_buf[13] = _rd.uniform_buffer_create(pf.size(), pf)
	_tex[14] = _make_tex(RenderingDevice.DATA_FORMAT_R32_SFLOAT, n, n)
	_tex[15] = _make_tex(RenderingDevice.DATA_FORMAT_R8G8B8A8_UNORM, n, n)
	_tex[16] = _make_tex(RenderingDevice.DATA_FORMAT_R32G32B32A32_SFLOAT, 1024, maxi(1, maxp >> 10))
	tex_h.texture_rd_rid = _tex[14]
	tex_m.texture_rd_rid = _tex[15]
	tex_p.texture_rd_rid = _tex[16]
	for s in SHADERS:
		var f: RDShaderFile = load("res://sim/%s.glsl" % s)
		var spirv := f.get_spirv()
		if spirv.compile_error_compute != "":
			push_error(s + ": " + spirv.compile_error_compute)
		_sh[s] = _rd.shader_create_from_spirv(spirv, s)
		_pipe[s] = _rd.compute_pipeline_create(_sh[s])
		_set[s] = _rd.uniform_set_create(_uniforms(), _sh[s], 0)
	_reset_rt()


func _uniforms() -> Array[RDUniform]:
	var out: Array[RDUniform] = []
	for b in 17:
		var u := RDUniform.new()
		u.binding = b
		if b == 13: u.uniform_type = RenderingDevice.UNIFORM_TYPE_UNIFORM_BUFFER
		elif b >= 14: u.uniform_type = RenderingDevice.UNIFORM_TYPE_IMAGE
		else: u.uniform_type = RenderingDevice.UNIFORM_TYPE_STORAGE_BUFFER
		u.add_id(_tex[b] if b >= 14 else _buf[b])
		out.append(u)
	return out

func _make_tex(fmt: int, w: int, h: int) -> RID:
	var tf := RDTextureFormat.new()
	tf.format = fmt
	tf.width = w
	tf.height = h
	tf.usage_bits = RenderingDevice.TEXTURE_USAGE_SAMPLING_BIT | RenderingDevice.TEXTURE_USAGE_STORAGE_BIT | RenderingDevice.TEXTURE_USAGE_CAN_COPY_FROM_BIT
	return _rd.texture_create(tf, RDTextureView.new())

func _run(cl: int, s: String, gx: int, gy_: int, p0: Vector4, p1: Vector4, i: Vector3i) -> void:
	var pc := PackedFloat32Array([p0.x, p0.y, p0.z, p0.w, p1.x, p1.y, p1.z, p1.w]).to_byte_array()
	pc.append_array(PackedInt32Array([i.x, i.y, i.z, _frame]).to_byte_array())
	_rd.compute_list_bind_compute_pipeline(cl, _pipe[s])
	_rd.compute_list_bind_uniform_set(cl, _set[s], 0)
	_rd.compute_list_set_push_constant(cl, pc, pc.size())
	_rd.compute_list_dispatch(cl, gx, gy_, 1)
	_rd.compute_list_add_barrier(cl)

func reset() -> void:
	RenderingServer.call_on_render_thread(_reset_rt)

func _reset_rt() -> void:
	var c := ceili(n / 8.0)
	var pg := ceili(maxp / 64.0)
	var cl := _rd.compute_list_begin()
	_run(cl, "init", c, c, Vector4.ZERO, Vector4.ZERO, Vector3i.ZERO)
	_run(cl, "initp", pg, 1, Vector4.ZERO, Vector4.ZERO, Vector3i.ZERO)
	_run(cl, "publish", c, c, Vector4.ZERO, Vector4.ZERO, Vector3i.ZERO)
	_rd.compute_list_end()

## blasts: Array von [Vector3 Mitte, Radius, Tempo]; spawns: Array von [Vector3 Ecke, Anzahl, Breite]
func step(steps: int, blasts: Array, spawns: Array, cam: Vector3, ray: Vector3, absorb: bool) -> void:
	RenderingServer.call_on_render_thread(_step_rt.bind(steps, blasts, spawns, cam, ray, absorb))

func _step_rt(steps: int, blasts: Array, spawns: Array, cam: Vector3, ray: Vector3, absorb: bool) -> void:
	var c := ceili(n / 8.0)
	var pg := ceili(maxp / 64.0)
	var rg := ceili((n / 3.0 + 1.0) / 8.0)
	if not blasts.is_empty() or not spawns.is_empty():
		var cb := _rd.compute_list_begin()
		for b in blasts:
			var o: Vector3 = b[0]
			var r: float = b[1]
			_frame += 1
			var lo := Vector2i(floori((o.x - 1.4 * r) / d + n * 0.5), floori((o.z - 1.4 * r) / d + n * 0.5))
			var cnt := ceili(2.8 * r / d / 8.0) + 1
			_run(cb, "blastp", pg, 1, Vector4(o.x, o.y, o.z, r), Vector4(b[2], 0, 0, 0), Vector3i.ZERO)
			_run(cb, "blast", cnt, cnt, Vector4(o.x, o.y, o.z, r), Vector4(b[2], 0, 0, 0), Vector3i(lo.x, lo.y, 0))
		for s in spawns:
			var o: Vector3 = s[0]
			_frame += 1
			_run(cb, "spawn", ceili(s[1] / 64.0), 1, Vector4(o.x, o.y, o.z, 0), Vector4.ZERO, Vector3i(s[1], s[2], 0))
		_run(cb, "publish", c, c, Vector4.ZERO, Vector4.ZERO, Vector3i(1, 0, 0))
		_rd.compute_list_end()
	for k in steps:
		_frame += 1
		_rd.buffer_clear(_buf[10], 0, gxz * gxz * gy * 4)
		var cl := _rd.compute_list_begin()
		_run(cl, "predict", pg, 1, Vector4.ZERO, Vector4.ZERO, Vector3i.ZERO)
		for it in iterations:
			_run(cl, "solve", pg, 1, Vector4.ZERO, Vector4.ZERO, Vector3i(it & 1, 0, 0))
		_run(cl, "finalize", pg, 1, Vector4.ZERO, Vector4.ZERO, Vector3i(iterations & 1, 1 if absorb else 0, 0).clamp(Vector3i.ZERO, Vector3i.ONE))
		_run(cl, "relax", rg, rg, Vector4.ZERO, Vector4.ZERO, Vector3i.ZERO)
		_run(cl, "creep", rg, rg, Vector4.ZERO, Vector4.ZERO, Vector3i(0, 0, 0))
		_run(cl, "creep", rg, rg, Vector4.ZERO, Vector4.ZERO, Vector3i(1, 0, 0))
		_run(cl, "publish", c, c, Vector4.ZERO, Vector4.ZERO, Vector3i(0 if k == steps - 1 else 1, 0, 0))
		_rd.compute_list_end()
	var cp := _rd.compute_list_begin()
	_run(cp, "pick", 1, 1, Vector4(cam.x, cam.y, cam.z, 0), Vector4(ray.x, ray.y, ray.z, 0), Vector3i.ZERO)
	_rd.compute_list_end()
	if not _reading:
		_reading = true
		_rd.buffer_get_data_async(_buf[12], _on_stats, 0, 32)

func _on_stats(data: PackedByteArray) -> void:
	_reading = false
	var f := data.to_float32_array()
	if f.size() < 8: return
	pick = Vector4(f[0], f[1], f[2], f[3])
	cam_ground = f[4]
	moving = int(f[5])

## Nur zum Pruefen: Gesamtmasse in Kugelschichten (Boden + bewegte Kugeln). Langsam.
func debug_mass() -> Dictionary:
	var h := _rd.buffer_get_data(_buf[0]).to_int32_array()
	var sum := 0
	var lo := 1 << 30
	for v in h:
		sum += v
		lo = mini(lo, v)
	var free := _rd.buffer_get_data(_buf[9], 0, 4).to_int32_array()[0]
	var lf := roundi(layer * 1024.0)
	var pos := _rd.buffer_get_data(_buf[5]).to_float32_array()
	var alive := 0
	var nan := 0
	for i in range(3, pos.size(), 4):
		if pos[i] >= 0.0:
			alive += 1
			if is_nan(pos[i - 1]) or is_nan(pos[i - 2]): nan += 1
	return {"boden": sum / float(lf), "bewegt": alive, "frei": free, "nan": nan, "min_h": lo / 1024.0, "summe": sum / float(lf) + alive}
