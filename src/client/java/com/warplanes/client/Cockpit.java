package com.warplanes.client;

import static com.warplanes.client.Mesh.v;

import com.mojang.blaze3d.vertex.PoseStack;
import com.warplanes.PlaneSpec;
import com.warplanes.WarPlanes;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** The 3D cockpit: instrument panel, live needles, control stick, throttle and gunsight. */
final class Cockpit {
	static void submit(PlaneRenderState s, PoseStack pose, SubmitNodeCollector nodes) {
		// American and British dials read mph and feet; German and Japanese read km/h and metres.
		boolean metric = s.spec.nation.axis();
		Identifier dials = WarPlanes.id("textures/gui/" + (metric ? "gauges_metric" : "gauges_imperial") + ".png");
		Identifier skin = WarPlanes.id("textures/entity/" + s.spec.id + ".png");
		// Instruments are lit so they stay readable at night.
		int light = (s.lightCoords & 0xFFFF00) | Math.max(s.lightCoords & 0xFF, 0xA0);
		Vec3 eye = s.spec.pilotEye();
		double py = eye.y - 0.32, pz = eye.z + 0.68;

		nodes.submitCustomGeometry(pose, RenderTypes.entityCutout(skin), (at, buffer) -> {
			Mesh m = new Mesh(buffer, at, s.lightCoords);
			m.box(eye.x, py - 0.02, pz + 0.04, 0.9, 0.36, 0.04, Mesh.INTERIOR);       // panel
			m.box(eye.x, py + 0.175, pz, 0.94, 0.03, 0.12, Mesh.DARK);                // glare shield
			m.box(eye.x - 0.52, eye.y - 0.5, eye.z + 0.15, 0.06, 0.3, 1.2, Mesh.INTERIOR);
			m.box(eye.x + 0.52, eye.y - 0.5, eye.z + 0.15, 0.06, 0.3, 1.2, Mesh.INTERIOR);
			m.box(eye.x, eye.y - 1.15, eye.z + 0.15, 1.1, 0.06, 1.3, Mesh.INTERIOR);  // floor
			m.box(eye.x, eye.y - 0.85, eye.z + 0.4, 0.04, 0.5, 0.04, Mesh.METAL);     // stick or yoke
			m.box(eye.x, eye.y - 0.6, eye.z + 0.4, s.spec.bomber() ? 0.3 : 0.07, 0.07, 0.07, Mesh.DARK);
			double lever = eye.z + 0.15 + s.throttle * 0.3;
			m.box(eye.x + 0.44, eye.y - 0.48, lever, 0.03, 0.14, 0.03, Mesh.METAL);   // throttle, on the left
			m.box(eye.x + 0.44, eye.y - 0.4, lever, 0.07, 0.05, 0.05, Mesh.DARK);
			// Canopy frames.
			for (int side = -1; side <= 1; side += 2) {
				m.box(eye.x + side * 0.5, eye.y - 0.05, eye.z + 0.7, 0.035, 0.62, 0.035, Mesh.DARK);
				m.box(eye.x + side * 0.5, eye.y - 0.33, eye.z + 0.2, 0.05, 0.05, 1.1, Mesh.DARK);
			}
			m.box(eye.x, eye.y + 0.27, eye.z + 0.7, 1.04, 0.035, 0.035, Mesh.DARK);
			// Reflector sight: a ring on the gun line.
			for (int i = 0; i < 16; i++) {
				double a = Math.PI * i / 8;
				m.box(eye.x + Math.cos(a) * 0.045, eye.y + Math.sin(a) * 0.045, eye.z + 0.75, 0.007, 0.007, 0.004, Mesh.TIP);
			}
			m.box(eye.x, eye.y, eye.z + 0.75, 0.008, 0.008, 0.004, Mesh.TIP);
		});

		nodes.submitCustomGeometry(pose, RenderTypes.entityCutout(dials), (at, buffer) -> {
			Mesh m = new Mesh(buffer, at, light);
			for (int i = 0; i < 7; i++) {
				Vec3 c = centre(eye, i);
				double r = 0.072;
				float u = (i % 4) * 0.25f, v0 = (i / 4) * 0.5f;
				// The pilot's right is -x.
				m.quadUv(v(c.x + r, c.y + r, c.z), v(c.x - r, c.y + r, c.z), v(c.x - r, c.y - r, c.z), v(c.x + r, c.y - r, c.z),
						u, v0, u + 0.25f, v0 + 0.5f, v(c.x, c.y, c.z + 1));
			}
		});

		nodes.submitCustomGeometry(pose, RenderTypes.entityCutout(skin), (at, buffer) -> {
			Mesh m = new Mesh(buffer, at, light);
			double kmh = s.speed / PlaneSpec.SPEED_SCALE;
			double shownSpeed = metric ? kmh : kmh * 0.6214, fullSpeed = metric ? 800 : 500;
			double alt = Math.max(0, metric ? s.altitude : s.altitude * 3.281);
			needle(m, centre(eye, 0), shownSpeed / fullSpeed * 300, 0.06);
			needle(m, centre(eye, 1), (alt % 1000) / 1000 * 360, 0.06);
			needle(m, centre(eye, 1), (alt % 10000) / 10000 * 360, 0.035);
			// Attitude indicator: the horizon tilts with bank and moves with pitch.
			Vec3 h = centre(eye, 2).add(0, Mth.clamp(s.pitch, -30, 30) / 30 * 0.045, -0.003);
			double roll = Math.toRadians(s.roll);
			Vec3 along = v(Math.cos(roll) * 0.055, Math.sin(roll) * 0.055, 0), thick = v(-Math.sin(roll) * 0.004, Math.cos(roll) * 0.004, 0);
			m.quad(h.add(along).add(thick), h.subtract(along).add(thick), h.subtract(along).subtract(thick), h.add(along).subtract(thick), Mesh.TIP, null);
			needle(m, centre(eye, 3), Mth.positiveModulo(s.yaw + 180, 360), 0.055);
			needle(m, centre(eye, 4), Mth.clamp(s.climb / 20, -1, 1) * 150 - 90, 0.055);
			needle(m, centre(eye, 5), (s.throttle > 0 ? 0.25 + s.throttle * 0.75 : 0) * 300, 0.055);
			needle(m, centre(eye, 6), s.fuel * 240 - 120, 0.055);
		});
	}

	private static Vec3 centre(Vec3 eye, int i) {
		double x = eye.x + (i < 4 ? 0.255 - i * 0.17 : 0.17 - (i - 4) * 0.17);
		return v(x, eye.y - (i < 4 ? 0.25 : 0.40), eye.z + 0.65);
	}

	/** Degrees are measured clockwise from twelve o'clock, as the pilot sees them. */
	private static void needle(Mesh m, Vec3 c, double degrees, double length) {
		double a = Math.toRadians(degrees);
		Vec3 base = c.add(0, 0, -0.005), tip = base.add(-Math.sin(a) * length, Math.cos(a) * length, 0);
		Vec3 w = v(Math.cos(a) * 0.004, Math.sin(a) * 0.004, 0);
		m.quad(base.add(w), tip.add(w), tip.subtract(w), base.subtract(w), Mesh.TIP, null);
	}
}
