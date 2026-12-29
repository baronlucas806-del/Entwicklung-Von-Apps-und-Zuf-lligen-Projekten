extends Node
## Automatischer Test (nur mit --test). Schreibt Bilder und Massenwerte.
func run(m: Node3D) -> void:
	var out: String = m.args.get("out", "/tmp")
	var mode: String = m.args.test
	await _frames(4)
	if mode == "look":
		m.cam.position = Vector3(0, 16, 0.42 * m.q.n * m.q.d); m.pitch = -0.2
		await _frames(3); await _shot(out + "/look_weit.png")
		m.cam.position = Vector3(3.0, 9.6, 0.36 * m.q.n * m.q.d); m.pitch = -0.62
		await _frames(3); await _shot(out + "/look_gras.png")
		m.cam.position = Vector3(3, 9.6, 0.25 * m.q.n * m.q.d); m.pitch = -0.6
		m.fire(Vector3(3.6, 7.2, 0.25 * m.q.n * m.q.d - 4.2), 1)
		get_viewport().disable_3d = true
		await _frames(int(m.args.get("wait", "200")))
		get_viewport().disable_3d = false
		await _frames(3); await _shot(out + "/look_nah.png")
	elif mode == "boom":
		var w := int(m.args.get("w", "1"))
		var s: float = m.q.n * m.q.d
		m.cam.position = Vector3(0, m.sim.base + 1.5 + 2.6 * m.WEAPONS[w][1], 0.13 * s + 5.0 * m.WEAPONS[w][1]); m.pitch = -0.42
		if m.args.has("hang"): m.cam.position = Vector3(6, m.sim.base + 9, 0.17 * s); m.pitch = -0.1; m.yaw = 0.12
		await _frames(4)
		var p: Vector4 = m.sim.pick
		print("pick ", p, " cam_ground ", m.sim.cam_ground)
		var a: Dictionary = m.sim.debug_mass()
		print("vorher  ", a)
		var t0 := Time.get_ticks_msec()
		m.fire(Vector3(p.x, p.y, p.z), w)
		var marks: Array = Array(str(m.args.get("marks", "3,12,30,60,120,240")).split(",")).map(func(x): return int(x))
		var f := 0
		for k in marks:
			get_viewport().disable_3d = true; await _frames(k - f - 1); get_viewport().disable_3d = false; await _frames(1); f = k
			var d: Dictionary = m.sim.debug_mass()
			print("Bild %d  " % k, d, "  Abweichung %.3f" % (d.summe - a.summe))
			await _shot(out + "/boom%d_%03d.png" % [w, k])
		print("ms pro Bild ", (Time.get_ticks_msec() - t0) / float(f))
	elif mode == "stress":
		var s: float = m.q.n * m.q.d
		var a: Dictionary = m.sim.debug_mass()
		m.cam.position = Vector3(0, m.sim.base + 7, 0.24 * s); m.pitch = -0.4
		get_viewport().disable_3d = true
		for i in 240:
			await _frames(1)
			var at := Vector3(sin(i * 0.9) * 4.0, m.sim.base - 0.3 * float(i / 60), 0.1 * s + cos(i * 1.3) * 3.0)
			if i % 6 == 0: m.fire(at, 0)
			if i % 40 == 0: m.fire(at, 1)
		for k in 3:
			var d: Dictionary = m.sim.debug_mass()
			print("Dauerfeuer +%d  " % (k * 150), d, "  Abweichung %.3f" % (d.summe - a.summe))
			get_viewport().disable_3d = false; await _frames(2); await _shot(out + "/stress%d.png" % k); get_viewport().disable_3d = true
			await _frames(150)
	elif mode == "touch":
		m.get_window().content_scale_factor = 2.0
		m.args.erase("test")
		await _frames(20)
		var vs := Vector2(DisplayServer.window_get_size())
		print("Fenster ", vs, " Sicht ", get_viewport().get_visible_rect(), " Knopf ", m.fire_btn.get_global_rect(), " hit ", m.sim.pick)
		for druck in [true, false]:
			var e := InputEventScreenTouch.new()
			e.index = 0; e.pressed = druck; e.position = vs - Vector2(250, 250)
			Input.parse_input_event(e)
			await _frames(1 if druck else 12)
			print("druck ", druck, " fire_id ", m.fire_id, " tap ", m.fire_tap, " bewegt ", m.sim.moving, " cooldown ", m.cooldown)
		await _shot(out + "/touch.png")
	elif mode == "bench":
		m.bench_step = int(m.args.get("step", "5000"))
		m._toggle_bench()
		while m.bench: await _frames(1)
		print(m.ui_msg.text, " ", m.bench_log)
	m.get_tree().quit()

func _frames(k: int) -> void:
	for i in k: await get_tree().process_frame

func _shot(path: String) -> void:
	await RenderingServer.frame_post_draw
	get_viewport().get_texture().get_image().save_png(path)
	print("Bild ", path)
