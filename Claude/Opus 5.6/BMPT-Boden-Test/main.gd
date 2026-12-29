extends Node3D
## BMPT-Spiel, Schritt 1: Boden-Test

const PC := {"d": 0.125, "n": 1024, "maxp": 1 << 20, "gxz": 256, "gy": 64, "iterations": 3, "levels": 3, "sphere_dist": 95.0, "shadow": 4096}
const HANDY := {"d": 0.25, "n": 512, "maxp": 1 << 17, "gxz": 128, "gy": 32, "iterations": 2, "levels": 2, "sphere_dist": 85.0, "shadow": 2048}
const PATCH := 64

# Name, Radius in m, Auswurf-Tempo in m/s
const WEAPONS_KURZ := ["30 mm", "Rakete", "Bombe"]
const WEAPONS := [["30-mm-Kanone", 0.42, 6.5], ["Rakete", 2.4, 12.5], ["Riesenbombe", 6.0, 17.0]]

var q := {}
var sim: GroundSim
var cam: Camera3D
var sun: DirectionalLight3D
var mats: Array[ShaderMaterial] = []
var grains_mm: MultiMesh
var marker: MeshInstance3D
var yaw := 0.0
var pitch := -0.28
var speed := 14.0
var weapon := 1
var cooldown := 0.0
var acc := 0.0
var blasts: Array = []
var spawns: Array = []
var looking := false

var touch := false
var move_id := -1
var look_id := -1
var fire_id := -1
var fire_tap := false      # auch ganz kurzes Tippen zaehlt
var move_from := Vector2.ZERO
var move_vec := Vector2.ZERO
var stick: Control
var fire_btn: Control

var ui_info: Label
var ui_help: Label
var ui_msg: Label
var ui_buttons: Array[Button] = []
var fps_avg := 0.0
var fps_time := 0.0
var fps_n := 0
var last_log := 0

# Messung
var bench := false
var bench_t := 0
var bench_time := 0.0
var bench_frames := 0
var bench_count := 0
var bench_best := 0
var bench_step := 50000
var bench_log: Array = []

var args := {}

func _ready() -> void:
	for a in OS.get_cmdline_user_args():
		var kv := a.trim_prefix("--").split("=")
		args[kv[0]] = kv[1] if kv.size() > 1 else "1"
	q = (HANDY if args.has("handy") or OS.has_feature("mobile") else PC).duplicate()
	touch = OS.has_feature("mobile") or args.has("handy")
	if touch:
		bench_step = 10000
		get_viewport().scaling_3d_scale = 0.75
		if OS.has_feature("mobile"):
			get_window().content_scale_factor = clampf(DisplayServer.screen_get_dpi() / 210.0, 1.0, 3.0)
	for k in ["n", "maxp", "iterations"]:
		if args.has(k): q[k] = int(args[k])
	if RenderingServer.get_rendering_device() == null:
		_build_ui()
		ui_msg.text = "Deine Grafikkarte oder der Treiber unterstützt Vulkan nicht.\nBitte den Grafiktreiber aktualisieren."
		set_process(false)
		return
	sim = GroundSim.new()
	sim.d = q.d; sim.n = q.n; sim.maxp = q.maxp; sim.gxz = q.gxz; sim.gy = q.gy; sim.iterations = q.iterations
	sim.setup()
	_build_world()
	_build_ground()
	_build_ui()
	if args.has("test"):
		DisplayServer.window_set_mode(DisplayServer.WINDOW_MODE_WINDOWED)
		var wh: PackedStringArray = str(args.get("res", "960x540")).split("x")
		DisplayServer.window_set_size(Vector2i(int(wh[0]), int(wh[1])))
		var t: Node = load("res://test/autotest.gd").new()
		add_child(t)
		t.run(self)

func _build_world() -> void:
	RenderingServer.directional_shadow_atlas_set_size(q.shadow, true)
	var env := Environment.new()
	var sky := Sky.new()
	var sm := ProceduralSkyMaterial.new()
	sm.sky_top_color = Color8(38, 104, 210)
	sm.sky_horizon_color = Color8(196, 226, 252)
	sm.sky_curve = 0.18
	sm.ground_horizon_color = Color8(196, 226, 252)
	sm.ground_bottom_color = Color8(70, 130, 225)
	sm.ground_curve = 0.25
	sm.sun_angle_max = 4.0
	sky.sky_material = sm
	env.background_mode = Environment.BG_SKY
	env.sky = sky
	env.ambient_light_source = Environment.AMBIENT_SOURCE_COLOR
	env.ambient_light_color = Color8(186, 208, 240)
	env.ambient_light_energy = 0.42
	env.tonemap_mode = Environment.TONE_MAPPER_LINEAR
	env.glow_enabled = not touch
	env.glow_hdr_threshold = 1.3
	env.glow_intensity = 0.5
	var we := WorldEnvironment.new()
	we.environment = env
	add_child(we)
	sun = DirectionalLight3D.new()
	sun.rotation_degrees = Vector3(-46, 38, 0)
	sun.light_color = Color8(255, 244, 224)
	sun.light_energy = 1.05
	sun.shadow_enabled = true
	sun.directional_shadow_mode = DirectionalLight3D.SHADOW_PARALLEL_2_SPLITS
	sun.directional_shadow_max_distance = 130.0
	sun.directional_shadow_split_1 = 0.22
	sun.shadow_bias = 0.12
	sun.shadow_normal_bias = 3.0
	sun.shadow_blur = 0.6
	add_child(sun)
	cam = Camera3D.new()
	cam.fov = 65.0
	cam.near = 0.1
	cam.far = 600.0
	var s: float = q.n * q.d
	cam.position = Vector3(0.0, 15.0, 0.33 * s)
	add_child(cam)
	cam.make_current()
	marker = MeshInstance3D.new()
	var tm := TorusMesh.new()
	tm.inner_radius = 0.96
	tm.outer_radius = 1.0
	tm.rings = 48
	marker.mesh = tm
	var mm := StandardMaterial3D.new()
	mm.shading_mode = BaseMaterial3D.SHADING_MODE_UNSHADED
	mm.albedo_color = Color(1, 0.35, 0.1, 0.9)
	mm.transparency = BaseMaterial3D.TRANSPARENCY_ALPHA
	mm.no_depth_test = true
	marker.material_override = mm
	marker.cast_shadow = GeometryInstance3D.SHADOW_CASTING_SETTING_OFF
	add_child(marker)

func _mat(path: String) -> ShaderMaterial:
	var m := ShaderMaterial.new()
	m.shader = load(path)
	m.set_shader_parameter("D", q.d)
	m.set_shader_parameter("N", q.n)
	m.set_shader_parameter("sphere_dist", q.sphere_dist)
	m.set_shader_parameter("tex_h", sim.tex_h)
	m.set_shader_parameter("tex_m", sim.tex_m)
	m.set_shader_parameter("tex_p", sim.tex_p)
	mats.append(m)
	return m

func _quad() -> ArrayMesh:
	var a := []
	a.resize(Mesh.ARRAY_MAX)
	a[Mesh.ARRAY_VERTEX] = PackedVector3Array([Vector3(-1, -1, 0), Vector3(1, -1, 0), Vector3(1, 1, 0), Vector3(-1, 1, 0)])
	a[Mesh.ARRAY_NORMAL] = PackedVector3Array([Vector3.BACK, Vector3.BACK, Vector3.BACK, Vector3.BACK])
	a[Mesh.ARRAY_INDEX] = PackedInt32Array([0, 2, 1, 0, 3, 2])
	var m := ArrayMesh.new()
	m.add_surface_from_arrays(Mesh.PRIMITIVE_TRIANGLES, a)
	return m

func _build_ground() -> void:
	var d: float = q.d
	var n: int = q.n
	var ps := PATCH * d
	var quad := _quad()
	# Eine Kachel = 64x64 Kugeln, alle Kacheln teilen sich dieselben Daten
	var mm := MultiMesh.new()
	mm.transform_format = MultiMesh.TRANSFORM_3D
	mm.mesh = quad
	var levels: int = q.levels
	mm.instance_count = PATCH * PATCH * levels
	var buf := PackedFloat32Array()
	buf.resize(PATCH * PATCH * levels * 12)
	for i in PATCH * PATCH * levels:
			var x := i % PATCH
			var z := (i / PATCH) % PATCH
			var o := i * 12
			buf[o] = 1.0; buf[o + 5] = 1.0; buf[o + 10] = 1.0
			buf[o + 3] = (x + 0.5) * d
			buf[o + 11] = (z + 0.5) * d
	mm.buffer = buf
	var sm := _mat("res://render/spheres.gdshader")
	var gm := _mat("res://render/ground.gdshader")
	var plane := PlaneMesh.new()
	plane.size = Vector2(ps, ps)
	plane.subdivide_width = PATCH - 1
	plane.subdivide_depth = PATCH - 1
	plane.center_offset = Vector3(ps * 0.5, 0, ps * 0.5)
	var box := AABB(Vector3(-1, -2, -1), Vector3(ps + 2, 60, ps + 2))
	var pn := n / PATCH
	for z in pn:
		for x in pn:
			var pos := Vector3(x * ps - n * d * 0.5, 0, z * ps - n * d * 0.5)
			var a := MultiMeshInstance3D.new()
			a.multimesh = mm
			a.material_override = sm
			a.custom_aabb = box
			a.cast_shadow = GeometryInstance3D.SHADOW_CASTING_SETTING_OFF
			a.position = pos
			add_child(a)
			var b := MeshInstance3D.new()
			b.mesh = plane
			b.material_override = gm
			b.custom_aabb = box
			b.position = pos
			add_child(b)
	# Seitenwaende
	var st := SurfaceTool.new()
	st.begin(Mesh.PRIMITIVE_TRIANGLES)
	var hs := n * d * 0.5
	var seg := n / 2
	for side in 4:
		var nrm: Vector3 = [Vector3.BACK, Vector3.FORWARD, Vector3.RIGHT, Vector3.LEFT][side]
		for i in seg:
			var t0 := -hs + 2.0 * hs * i / seg
			var t1 := -hs + 2.0 * hs * (i + 1) / seg
			var p0: Vector3 = [Vector3(t0, 0, hs), Vector3(t0, 0, -hs), Vector3(hs, 0, t0), Vector3(-hs, 0, t0)][side]
			var p1: Vector3 = [Vector3(t1, 0, hs), Vector3(t1, 0, -hs), Vector3(hs, 0, t1), Vector3(-hs, 0, t1)][side]
			for v in [[p0, 0.0], [p1, 0.0], [p1, 1.0], [p0, 0.0], [p1, 1.0], [p0, 1.0]]:
				st.set_normal(nrm)
				st.set_uv(Vector2(0, v[1]))
				st.add_vertex(v[0])
	var sk := MeshInstance3D.new()
	sk.mesh = st.commit()
	sk.material_override = _mat("res://render/skirt.gdshader")
	sk.custom_aabb = AABB(Vector3(-hs, -2, -hs), Vector3(2 * hs, 60, 2 * hs))
	add_child(sk)
	# Bewegte Kugeln
	grains_mm = MultiMesh.new()
	grains_mm.transform_format = MultiMesh.TRANSFORM_3D
	grains_mm.mesh = quad
	grains_mm.instance_count = q.maxp
	var gi := MultiMeshInstance3D.new()
	gi.multimesh = grains_mm
	gi.material_override = _mat("res://render/grains.gdshader")
	gi.custom_aabb = AABB(Vector3(-hs - 60, -45, -hs - 60), Vector3(2 * hs + 120, 160, 2 * hs + 120))
	add_child(gi)

# ---------------------------------------------------------------- Oberflaeche

func _build_ui() -> void:
	var cl := CanvasLayer.new()
	add_child(cl)
	var root := Control.new()
	root.set_anchors_preset(Control.PRESET_FULL_RECT)
	root.mouse_filter = Control.MOUSE_FILTER_IGNORE
	cl.add_child(root)
	ui_info = _label(root, 22)
	ui_info.position = Vector2(20, 14)
	ui_help = _label(root, 17)
	ui_help.set_anchors_and_offsets_preset(Control.PRESET_BOTTOM_LEFT)
	ui_help.grow_vertical = Control.GROW_DIRECTION_BEGIN
	ui_help.offset_left = 20
	ui_help.offset_bottom = -16
	ui_help.visible = not touch
	ui_help.text = "Linke Maustaste: Explosion (halten = Dauerfeuer)\nRechte Maustaste halten: umsehen\nW A S D: fliegen, Q / E: runter / hoch, Umschalt: schneller\n1 / 2 / 3: Waffe, M: Messung, R: zurücksetzen, F11: Vollbild, Esc: beenden"
	ui_msg = _label(root, 30)
	ui_msg.set_anchors_and_offsets_preset(Control.PRESET_CENTER_TOP)
	ui_msg.grow_horizontal = Control.GROW_DIRECTION_BOTH
	ui_msg.horizontal_alignment = HORIZONTAL_ALIGNMENT_CENTER
	ui_msg.offset_top = 70
	var box := HBoxContainer.new()
	box.set_anchors_and_offsets_preset(Control.PRESET_TOP_RIGHT)
	box.grow_horizontal = Control.GROW_DIRECTION_BEGIN
	box.offset_right = -40 if touch else -20
	box.offset_top = 16
	box.add_theme_constant_override("separation", 8)
	root.add_child(box)
	for i in WEAPONS.size():
		var b := _button(box, WEAPONS_KURZ[i] if touch else "%d  %s" % [i + 1, WEAPONS[i][0]])
		b.toggle_mode = true
		b.pressed.connect(_set_weapon.bind(i))
		ui_buttons.append(b)
	_button(box, "Messung" if touch else "M  Messung").pressed.connect(_toggle_bench)
	_button(box, "Neu" if touch else "R  Zurücksetzen").pressed.connect(_reset)
	if touch: _build_touch(root)
	_set_weapon(1)

func _build_touch(root: Control) -> void:
	ui_info.position = Vector2(44, 14)
	stick = _circle(root, 150, Color(1, 1, 1, 0.22), "")
	stick.set_anchors_and_offsets_preset(Control.PRESET_BOTTOM_LEFT)
	stick.position += Vector2(60, -45)
	fire_btn = _circle(root, 130, Color(0.9, 0.35, 0.1, 0.75), "FEUER")
	fire_btn.set_anchors_and_offsets_preset(Control.PRESET_BOTTOM_RIGHT)
	fire_btn.position += Vector2(-60, -50)
	var dot := _circle(root, 10, Color(1, 1, 1, 0.9), "")
	dot.set_anchors_and_offsets_preset(Control.PRESET_CENTER)

func _circle(root: Control, size: float, col: Color, text: String) -> Control:
	var p := Panel.new()
	p.custom_minimum_size = Vector2(size, size)
	p.size = Vector2(size, size)
	p.mouse_filter = Control.MOUSE_FILTER_IGNORE
	var sb := StyleBoxFlat.new()
	sb.bg_color = col
	sb.set_corner_radius_all(int(size * 0.5))
	sb.corner_detail = 24
	p.add_theme_stylebox_override("panel", sb)
	if text != "":
		var l := _label(p, 22)
		l.text = text
		l.set_anchors_and_offsets_preset(Control.PRESET_FULL_RECT)
		l.horizontal_alignment = HORIZONTAL_ALIGNMENT_CENTER
		l.vertical_alignment = VERTICAL_ALIGNMENT_CENTER
	root.add_child(p)
	return p

func _label(parent: Control, size: int) -> Label:
	var l := Label.new()
	l.add_theme_font_size_override("font_size", size)
	l.add_theme_color_override("font_color", Color.WHITE)
	l.add_theme_color_override("font_outline_color", Color(0.05, 0.1, 0.2, 0.85))
	l.add_theme_constant_override("outline_size", 7)
	l.mouse_filter = Control.MOUSE_FILTER_IGNORE
	parent.add_child(l)
	return l

func _button(parent: Control, text: String) -> Button:
	var b := Button.new()
	b.text = text
	b.focus_mode = Control.FOCUS_NONE
	b.add_theme_font_size_override("font_size", 18)
	for st in ["normal", "hover", "pressed", "hover_pressed"]:
		var sb := StyleBoxFlat.new()
		sb.bg_color = {"normal": Color(0.07, 0.12, 0.2, 0.72), "hover": Color(0.12, 0.2, 0.32, 0.85), "pressed": Color(0.86, 0.36, 0.1, 0.95), "hover_pressed": Color(0.92, 0.43, 0.16, 0.95)}[st]
		sb.set_corner_radius_all(6)
		sb.content_margin_left = 14; sb.content_margin_right = 14
		sb.content_margin_top = 8; sb.content_margin_bottom = 8
		b.add_theme_stylebox_override(st, sb)
	for c in ["font_color", "font_hover_color", "font_pressed_color", "font_hover_pressed_color"]:
		b.add_theme_color_override(c, Color.WHITE)
	parent.add_child(b)
	return b

func _set_weapon(i: int) -> void:
	weapon = i
	for k in ui_buttons.size():
		ui_buttons[k].set_pressed_no_signal(k == i)

func _reset() -> void:
	if bench: _stop_bench(false)
	ui_msg.text = ""
	sim.reset()

# ---------------------------------------------------------------- Eingabe

## Handy: links ziehen = fliegen, rechts ziehen = umsehen, roter Knopf = Feuer
func _input(e: InputEvent) -> void:
	if not touch: return
	if e is InputEventScreenTouch:
		if OS.is_debug_build(): print("TOUCH ", e.index, " ", e.pressed, " ", e.position, " Knopf ", fire_btn.get_global_rect(), " Ziel ", sim.pick)
		if e.pressed:
			if fire_btn.get_global_rect().grow(15).has_point(e.position):
				fire_id = e.index
				fire_tap = true
			elif e.position.y < 70: pass
			elif e.position.x < get_viewport().get_visible_rect().size.x * 0.42:
				move_id = e.index
				move_from = e.position
				move_vec = Vector2.ZERO
			else: look_id = e.index
		else:
			if e.index == fire_id: fire_id = -1
			if e.index == look_id: look_id = -1
			if e.index == move_id:
				move_id = -1
				move_vec = Vector2.ZERO
	elif e is InputEventScreenDrag:
		if e.index == move_id: move_vec = ((e.position - move_from) / 70.0).limit_length(1.0)
		elif e.index == look_id or e.index == fire_id:
			yaw -= e.relative.x * 0.0045
			pitch = clampf(pitch - e.relative.y * 0.0045, -1.5, 1.5)

func _unhandled_input(e: InputEvent) -> void:
	if touch and e is InputEventMouse: return
	if e is InputEventMouseButton:
		if e.button_index == MOUSE_BUTTON_RIGHT:
			looking = e.pressed
			Input.mouse_mode = Input.MOUSE_MODE_CAPTURED if looking else Input.MOUSE_MODE_VISIBLE
	elif e is InputEventMouseMotion and looking:
		yaw -= e.relative.x * 0.0026
		pitch = clampf(pitch - e.relative.y * 0.0026, -1.5, 1.5)
	elif e is InputEventKey and e.pressed and not e.echo:
		match e.keycode:
			KEY_1, KEY_KP_1: _set_weapon(0)
			KEY_2, KEY_KP_2: _set_weapon(1)
			KEY_3, KEY_KP_3: _set_weapon(2)
			KEY_R: _reset()
			KEY_M: _toggle_bench()
			KEY_F11:
				var full := DisplayServer.window_get_mode() == DisplayServer.WINDOW_MODE_FULLSCREEN
				DisplayServer.window_set_mode(DisplayServer.WINDOW_MODE_MAXIMIZED if full else DisplayServer.WINDOW_MODE_FULLSCREEN)
			KEY_ESCAPE: get_tree().quit()

func _move_camera(dt: float) -> void:
	cam.rotation = Vector3(pitch, yaw, 0)
	var m := Vector3.ZERO
	if Input.is_physical_key_pressed(KEY_W): m.z -= 1
	if Input.is_physical_key_pressed(KEY_S): m.z += 1
	if Input.is_physical_key_pressed(KEY_A): m.x -= 1
	if Input.is_physical_key_pressed(KEY_D): m.x += 1
	if Input.is_physical_key_pressed(KEY_E): m.y += 1
	if Input.is_physical_key_pressed(KEY_Q): m.y -= 1
	if move_vec != Vector2.ZERO: m += Vector3(move_vec.x, 0, move_vec.y)
	if m != Vector3.ZERO:
		var v := speed * (3.0 if Input.is_physical_key_pressed(KEY_SHIFT) else 1.0)
		cam.position += (cam.basis * Vector3(m.x, 0, m.z) + Vector3(0, m.y, 0)).limit_length(1.0) * v * dt
	if cam.position.y < sim.cam_ground + 0.7: cam.position.y = sim.cam_ground + 0.7

func fire(at: Vector3, w: int) -> void:
	if OS.is_debug_build(): print("SCHUSS ", at, " ", WEAPONS[w][0], " bewegt ", sim.moving)
	blasts.append([at, WEAPONS[w][1], WEAPONS[w][2]])
	_boom(at, WEAPONS[w][1])

func _process(dt: float) -> void:
	_move_camera(minf(dt, 0.1))
	fps_time += dt
	fps_n += 1
	if fps_time >= 0.5:
		fps_avg = fps_n / fps_time
		fps_time = 0.0
		fps_n = 0
		if OS.is_debug_build() and Time.get_ticks_msec() - last_log > 4000:
			last_log = Time.get_ticks_msec()
			print("FPS ", snappedf(fps_avg, 0.1), " bewegt ", sim.moving, " Bild ", Engine.get_frames_drawn())
	cooldown -= dt
	var hit := sim.pick.w > 0.5
	var at := Vector3(sim.pick.x, sim.pick.y, sim.pick.z)
	marker.visible = hit and not looking and not bench and not args.has("test")
	marker.position = at + Vector3(0, 0.1, 0)
	marker.scale = Vector3.ONE * WEAPONS[weapon][1]
	var pressed := (fire_id >= 0 or fire_tap) if touch else Input.is_mouse_button_pressed(MOUSE_BUTTON_LEFT) and get_viewport().gui_get_hovered_control() == null
	if pressed and hit and cooldown <= 0.0 and not bench and not args.has("test"):
		fire(at, weapon)
		cooldown = [0.1, 0.45, 1.2][weapon]
		fire_tap = false
	if bench or not hit: fire_tap = false
	var steps := 1
	if bench:
		_bench_tick(dt)
	else:
		acc = minf(acc + dt, 2.0 / 60.0)
		steps = int(acc * 60.0 + 0.001)
		acc -= steps / 60.0
	if args.has("test"): steps = 1
	var mp := get_viewport().get_mouse_position()
	var ray := -cam.global_basis.z if touch or args.has("test") else cam.project_ray_normal(mp)
	sim.step(steps, blasts, spawns, cam.position, ray, not bench)
	blasts = []
	spawns = []
	ui_info.text = "%d FPS\n%s Kugeln in Bewegung" % [roundi(fps_avg), _num(sim.moving)]

func _num(v: int) -> String:
	var s := str(v)
	var o := ""
	while s.length() > 3:
		o = "." + s.right(3) + o
		s = s.left(-3)
	return s + o

# ---------------------------------------------------------------- Messung

func _toggle_bench() -> void:
	if bench:
		_stop_bench(true)
		return
	bench = true
	bench_t = 0; bench_time = 0.0; bench_frames = 0; bench_count = 0; bench_best = 0
	bench_log = []
	DisplayServer.window_set_vsync_mode(DisplayServer.VSYNC_DISABLED)
	cam.position = Vector3(0, sim.base + 13.0, q.n * q.d * 0.36)
	yaw = 0.0
	pitch = -0.38
	sim.reset()

func _bench_tick(dt: float) -> void:
	bench_t += 1
	if bench_t == 1:
		var s: float = q.n * q.d
		var b := 48
		var k := bench_count / bench_step
		var ox := (float(k % 5) - 2.0) * b * float(q.d) * 1.12
		var oz := (float((k / 5) % 3) - 1.0) * b * float(q.d) * 1.12
		var left := bench_step
		while left > 0:     # hoechstens 65535*64 pro Aufruf
			var c := mini(left, 1 << 20)
			spawns.append([Vector3(ox - b * q.d * 0.5, sim.base + 5.0, 0.08 * s + oz - b * q.d * 0.5), c, b])
			left -= c
		bench_count += bench_step
	if bench_t > 45:
		bench_time += dt
		bench_frames += 1
	ui_msg.text = "Messung läuft: %s Kugeln gleichzeitig" % _num(bench_count)
	if bench_frames >= 60 or bench_time > 4.0:
		var ms := bench_time / bench_frames * 1000.0
		bench_log.append([bench_count, ms])
		if ms <= 16.7: bench_best = bench_count
		if ms > 16.7 or bench_count + bench_step > q.maxp:
			_stop_bench(true)
			return
		bench_t = 0; bench_time = 0.0; bench_frames = 0

func _stop_bench(show: bool) -> void:
	bench = false
	DisplayServer.window_set_vsync_mode(DisplayServer.VSYNC_ENABLED)
	if show:
		var t := ""
		if bench_best > 0:
			var voll: bool = bench_best + bench_step > q.maxp
			t = "Ergebnis: %s%s Kugeln gleichzeitig bei 60 FPS" % ["mindestens " if voll else "etwa ", _num(bench_best)]
		elif not bench_log.is_empty():
			t = "Ergebnis: schon %s Kugeln sind zu viel für 60 FPS" % _num(bench_step)
		else:
			t = "Messung abgebrochen"
		var lines := PackedStringArray([t, RenderingServer.get_video_adapter_name(), "Auflösung %s" % str(get_viewport().get_visible_rect().size)])
		for l in bench_log: lines.append("%s Kugeln: %.1f ms = %d FPS" % [_num(l[0]), l[1], roundi(1000.0 / l[1])])
		DisplayServer.clipboard_set("\n".join(lines))
		ui_msg.text = t + ("\n(Werte sind in der Zwischenablage, einfach im Chat einfügen)" if not bench_log.is_empty() else "")
	sim.reset()

# ---------------------------------------------------------------- Explosions-Effekt

func _blob(at: Vector3, r: float, col: Color, glow: float) -> MeshInstance3D:
	var m := MeshInstance3D.new()
	var s := SphereMesh.new()
	s.radius = 1.0; s.height = 2.0; s.radial_segments = 20; s.rings = 10
	m.mesh = s
	var sm := StandardMaterial3D.new()
	sm.albedo_color = col
	if glow > 0.0:
		sm.shading_mode = BaseMaterial3D.SHADING_MODE_UNSHADED
		sm.albedo_color = Color(col.r * glow, col.g * glow, col.b * glow)
	else:
		sm.roughness = 1.0
		sm.diffuse_mode = BaseMaterial3D.DIFFUSE_TOON
		sm.specular_mode = BaseMaterial3D.SPECULAR_DISABLED
	m.material_override = sm
	m.position = at
	m.scale = Vector3.ONE * r
	add_child(m)
	return m

func _boom(at: Vector3, r: float) -> void:
	var small := r < 1.0
	var life := 0.10 if small else 0.22
	for i in (1 if small else 4):
		var off := Vector3(randf_range(-1, 1), randf_range(0, 1), randf_range(-1, 1)) * r * 0.35
		var f := _blob(at + off + Vector3(0, r * 0.2, 0), r * 0.2, [Color(1, 0.93, 0.6), Color(1, 0.6, 0.15), Color(1, 0.4, 0.08), Color(1, 0.8, 0.4)][i], 2.2)
		f.cast_shadow = GeometryInstance3D.SHADOW_CASTING_SETTING_OFF
		var t := create_tween()
		t.tween_property(f, "scale", Vector3.ONE * r * randf_range(0.45, 0.7), life * 0.45).set_ease(Tween.EASE_OUT)
		t.tween_property(f, "scale", Vector3.ONE * 0.01, life * 0.55)
		t.tween_callback(f.queue_free)
	for i in (2 if small else 7):
		var off := Vector3(randf_range(-1, 1), randf_range(0.0, 0.9), randf_range(-1, 1)) * r * 0.5
		var g := randf_range(0.62, 0.74)
		var s := _blob(at + off, r * 0.05, Color(g, g * 0.96, g * 0.9), 0.0)
		var big := r * randf_range(0.35, 0.6)
		var tl := randf_range(0.5, 0.8) if small else randf_range(1.6, 2.6)
		var up := Vector3(randf_range(-0.3, 0.3), randf_range(0.9, 1.6), randf_range(-0.3, 0.3)) * r * (1.2 if small else 1.0)
		var t := create_tween()
		t.tween_interval(life * 0.4)
		t.tween_property(s, "scale", Vector3.ONE * big, tl * 0.25).set_ease(Tween.EASE_OUT).set_trans(Tween.TRANS_CUBIC)
		t.parallel().tween_property(s, "position", at + off + up * 0.45, tl * 0.25).set_ease(Tween.EASE_OUT).set_trans(Tween.TRANS_CUBIC)
		t.tween_property(s, "scale", Vector3.ONE * 0.01, tl * 0.75).set_ease(Tween.EASE_IN)
		t.parallel().tween_property(s, "position", at + off + up, tl * 0.75)
		t.tween_callback(s.queue_free)
	if not small:
		var l := OmniLight3D.new()
		l.position = at + Vector3(0, r, 0)
		l.light_color = Color(1, 0.7, 0.35)
		l.light_energy = 6.0
		l.omni_range = r * 6.0
		add_child(l)
		var tw := create_tween()
		tw.tween_property(l, "light_energy", 0.0, 0.35)
		tw.tween_callback(l.queue_free)
