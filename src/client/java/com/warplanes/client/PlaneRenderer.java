package com.warplanes.client;

import static com.warplanes.client.Mesh.v;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.warplanes.PlaneEntity;
import com.warplanes.PlaneSpec;
import com.warplanes.WarPlanes;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Uses only vanilla entity render types, so shader packs treat the planes like any other entity. */
public class PlaneRenderer extends EntityRenderer<PlaneEntity, PlaneRenderState> {
	public PlaneRenderer(EntityRendererProvider.Context context) { super(context); }

	@Override
	public PlaneRenderState createRenderState() { return new PlaneRenderState(); }

	public AABB getBoundingBoxForCulling(PlaneEntity plane, float partialTicks) {
		return plane.getBoundingBox().inflate(plane.spec.span / 2);
	}

	@Override
	public void extractRenderState(PlaneEntity p, PlaneRenderState s, float t) {
		super.extractRenderState(p, s, t);
		s.spec = p.spec;
		s.yaw = p.getYRot(t);
		s.pitch = p.getXRot(t);
		s.roll = Mth.lerp(t, p.rollOld, p.roll());
		s.gear = Mth.lerp(t, p.gearAnimOld, p.gearAnim);
		s.flaps = Mth.lerp(t, p.flapAnimOld, p.flapAnim);
		s.prop = Mth.lerp(t, p.propOld, p.prop);
		s.throttle = p.throttle();
		s.speed = p.speed();
		s.altitude = (float) (p.getY() - 63);
		s.climb = (float) (p.getY() - p.yo) * 20;
		s.fuel = p.fuel() / PlaneEntity.MAX_FUEL;
		Minecraft mc = Minecraft.getInstance();
		s.inside = mc.player != null && mc.player.getVehicle() == p && mc.options.getCameraType().isFirstPerson();
		s.pilot = s.inside && p.getFirstPassenger() == mc.player;
		// The ball turret follows whoever is manning it (seat 1 on the B-17).
		s.turretYaw = 0;
		s.turretPitch = 30;
		if (p.spec == PlaneSpec.B17 && p.getPassengers().size() > 1) {
			Entity gunner = p.getPassengers().get(1);
			s.turretYaw = gunner.getYRot(t) - s.yaw;
			s.turretPitch = gunner.getXRot(t);
		}
	}

	@Override
	public void submit(PlaneRenderState s, PoseStack pose, SubmitNodeCollector nodes, CameraRenderState camera) {
		Identifier skin = WarPlanes.id("textures/entity/" + s.spec.id + ".png");
		pose.pushPose();
		pose.mulPose(Axis.YP.rotationDegrees(-s.yaw));
		pose.mulPose(Axis.XP.rotationDegrees(s.pitch));
		// In first person the horizon does not roll, so the airframe around the pilot stays level too.
		if (!s.inside) pose.mulPose(Axis.ZP.rotationDegrees(s.roll));
		int light = s.lightCoords;
		nodes.submitCustomGeometry(pose, RenderTypes.entityCutout(skin), (at, buffer) -> airframe(new Mesh(buffer, at, light), s));
		if (s.pilot) Cockpit.submit(s, pose, nodes);
		pose.popPose();
		super.submit(s, pose, nodes, camera);
	}

	private static void airframe(Mesh m, PlaneRenderState s) {
		PlaneSpec spec = s.spec;
		double r = spec.radius(), h = spec.axisHeight(), l = spec.length, half = spec.span / 2;
		boolean big = spec.bomber();
		if (!s.inside) fuselage(m, spec);
		else if (!big) m.tube(0, h - 0.1, 0.6, r, h - 0.05, l * 0.36, r * 0.75, Mesh.TOP, Mesh.BELLY);
		else if (s.pilot) m.tube(0, h - 0.1, l * 0.28, r, h - 0.05, l * 0.42, r * 0.4, Mesh.TOP, Mesh.BELLY);

		double root = big ? l * 0.2 : l * 0.25, wingY = spec == PlaneSpec.LANCASTER ? h : h - r * 0.6;
		for (int side = -1; side <= 1; side += 2) {
			wing(m, spec, side, wingY, root, s.flaps, s.roll);
			// Tailplane and elevator.
			double tz = -l * 0.54, ts = half * 0.36, tc = l * 0.11;
			flat(m, v(side * r * 0.3, h + 0.15, tz), v(side * ts, h + 0.2, tz - tc * 0.3),
					v(side * ts, h + 0.2, tz - tc * 0.8), v(side * r * 0.3, h + 0.15, tz - tc), 0.08);
			// Undercarriage: folds up into the wing.
			if (s.gear > 0.02) {
				double gx = side * (big ? half * 0.28 : half * 0.3), gz = root * 0.45, wheel = big ? 0.55 : 0.34;
				double wy = wingY - (wingY - wheel) * s.gear;
				m.box(gx, (wingY + wy) / 2, gz, 0.12, wingY - wy, 0.14, Mesh.METAL);
				m.box(gx, wy, gz, wheel * 0.55, wheel * 1.6, wheel * 1.6, Mesh.DARK);
			}
		}
		// Tail wheel.
		m.box(0, 0.55 * h, -l * 0.55, 0.06, h * 0.5, 0.08, Mesh.METAL);
		m.box(0, 0.3 * h, -l * 0.55, 0.14, 0.34, 0.34, Mesh.DARK);

		if (spec == PlaneSpec.LANCASTER) {
			for (int side = -1; side <= 1; side += 2) fin(m, side * half * 0.36, h - 0.7, -l * 0.52, 2.3, l * 0.13);
		} else {
			fin(m, 0, h + r * 0.5, -l * 0.5, big ? (spec == PlaneSpec.B17 ? 3.4 : 2.4) : 1.45, l * (big ? 0.18 : 0.15));
		}

		if (big) {
			for (int i = 0; i < spec.engines; i++) {
				int side = i % 2 == 0 ? 1 : -1;
				double x = side * half * (spec.engines == 2 ? 0.28 : (i < 2 ? 0.25 : 0.5));
				engine(m, spec, x, wingY + 0.05, root + 0.3, s.prop + i * 17);
			}
		} else {
			prop(m, 0, h, l * 0.45 + 0.12, 1.55, spec == PlaneSpec.P51D ? 4 : spec == PlaneSpec.SPITFIRE ? 4 : 3, s.prop);
		}
		if (spec == PlaneSpec.B17) ballTurret(m, spec.turrets().get(0).pos(), s);
		gunBarrels(m, spec);
	}

	private static void fuselage(Mesh m, PlaneSpec spec) {
		double r = spec.radius(), h = spec.axisHeight(), l = spec.length;
		boolean radial = spec == PlaneSpec.ZERO;
		boolean glassNose = spec == PlaneSpec.HE111 || spec == PlaneSpec.G4M;
		if (spec.bomber()) {
			m.tube(0, h, l * 0.42, r * 0.3, h, l * 0.34, r * 0.9, glassNose ? Mesh.GLASS : Mesh.TOP, glassNose ? Mesh.GLASS : Mesh.BELLY);
			m.tube(0, h, l * 0.34, r * 0.9, h, l * 0.24, r, glassNose ? Mesh.GLASS : Mesh.TOP, glassNose ? Mesh.GLASS : Mesh.BELLY);
			m.tube(0, h, l * 0.24, r, h, -l * 0.15, r, Mesh.TOP, Mesh.BELLY);
		} else {
			m.tube(0, h, l * 0.45, radial ? r : r * 0.45, h, l * 0.3, r * (radial ? 1.05 : 0.8), radial ? Mesh.DARK : Mesh.TOP, radial ? Mesh.DARK : Mesh.BELLY);
			m.tube(0, h, l * 0.3, r * (radial ? 1.05 : 0.8), h, -l * 0.1, r, Mesh.TOP, Mesh.BELLY);
		}
		m.tube(0, h, -l * 0.15, r, h + 0.2, -l * 0.65, r * 0.18, Mesh.TOP, Mesh.BELLY);
		// Canopy or flight deck glazing; the glass tile is mostly see-through framing.
		Vec3 eye = spec.pilotEye();
		double w = r * 0.62, base = h + r * 0.75, top = eye.y + 0.28;
		m.hexa(new Vec3[] {v(eye.x - w * 0.6, top, eye.z - 0.5), v(eye.x + w * 0.6, top, eye.z - 0.5), v(eye.x + w * 0.6, top, eye.z + 0.35), v(eye.x - w * 0.6, top, eye.z + 0.35)},
				new Vec3[] {v(eye.x - w, base, eye.z - 1.0), v(eye.x + w, base, eye.z - 1.0), v(eye.x + w, base, eye.z + 0.95), v(eye.x - w, base, eye.z + 0.95)},
				Mesh.GLASS, Mesh.INTERIOR);
		// Seated pilot's head, visible from outside.
		m.box(eye.x, eye.y - 0.05, eye.z - 0.1, 0.3, 0.3, 0.3, Mesh.SKIN);
		// National markings on both sides of the rear fuselage.
		for (int side = -1; side <= 1; side += 2) {
			double x = side * (r * 0.93 + 0.04), a = r * 0.55, z = -l * 0.24;
			m.quad(v(x, h + a, z + side * a), v(x, h + a, z - side * a), v(x, h - a, z - side * a), v(x, h - a, z + side * a), Mesh.INSIGNIA, v(0, h, z));
		}
	}

	private static void wing(Mesh m, PlaneSpec spec, int side, double y, double root, float flaps, float roll) {
		double half = spec.span / 2, r = spec.radius();
		double chord = spec.length * (spec.bomber() ? 0.25 : 0.24);
		int n = 8;
		for (int i = 0; i < n; i++) {
			double a = (double) i / n, b = (double) (i + 1) / n;
			double[] p = station(spec, a, y, root, chord), q = station(spec, b, y, root, chord);
			double x0 = side * (r * 0.5 + a * (half - r * 0.5)), x1 = side * (r * 0.5 + b * (half - r * 0.5));
			double hinge0 = p[1] - p[2] * 0.72, hinge1 = q[1] - q[2] * 0.72;
			flat(m, v(x0, p[0], p[1]), v(x1, q[0], q[1]), v(x1, q[0], hinge1), v(x0, p[0], hinge0), 0.16 * (1 - a * 0.7) * (spec.bomber() ? 2 : 1));
			// Trailing edge: flaps inboard, ailerons outboard.
			double angle = i < 4 ? Math.toRadians(40 * flaps) : Math.toRadians(side * roll * 0.35);
			double len0 = p[2] * 0.28, len1 = q[2] * 0.28;
			flat(m, v(x0, p[0], hinge0), v(x1, q[0], hinge1),
					v(x1, q[0] - Math.sin(angle) * len1, hinge1 - Math.cos(angle) * len1),
					v(x0, p[0] - Math.sin(angle) * len0, hinge0 - Math.cos(angle) * len0), 0.05);
		}
		// Markings above and below the outer wing.
		double[] mid = station(spec, 0.68, y, root, chord);
		double cx = side * (r * 0.5 + 0.68 * (half - r * 0.5)), cz = mid[1] - mid[2] * 0.4, a = mid[2] * 0.28;
		for (double dy : new double[] {0.14, -0.14}) {
			double my = mid[0] + dy * (spec.bomber() ? 1.4 : 1);
			m.quad(v(cx + a, my, cz + a), v(cx - a, my, cz + a), v(cx - a, my, cz - a), v(cx + a, my, cz - a), Mesh.INSIGNIA, v(cx, mid[0], cz));
		}
	}

	/** Returns {height, leading edge z, chord} at a fraction t of the span, giving each type its planform. */
	private static double[] station(PlaneSpec spec, double t, double y, double root, double chord) {
		double c = switch (spec) {
			case SPITFIRE -> chord * Math.sqrt(Math.max(0.05, 1 - t * t * 0.94));
			case HE111 -> chord * (1 - 0.3 * t) * Math.sqrt(Math.max(0.15, 1 - Math.pow(t, 4)));
			case ZERO, G4M -> chord * (1 - 0.45 * t) * Math.sqrt(Math.max(0.15, 1 - Math.pow(t, 8)));
			default -> chord * (1 - 0.55 * t);
		};
		double lead = spec == PlaneSpec.SPITFIRE || spec == PlaneSpec.HE111 ? root - (chord - c) * 0.4 : root - t * chord * 0.25;
		double dihedral = spec.bomber() ? 0.07 : 0.1;
		return new double[] {y + t * spec.span / 2 * dihedral, lead, c};
	}

	private static void flat(Mesh m, Vec3 a, Vec3 b, Vec3 c, Vec3 d, double thickness) {
		Vec3 up = v(0, thickness / 2, 0);
		m.hexa(new Vec3[] {a.add(up), b.add(up), c.add(up), d.add(up)},
				new Vec3[] {a.subtract(up), b.subtract(up), c.subtract(up), d.subtract(up)}, Mesh.TOP, Mesh.BELLY);
	}

	private static void fin(Mesh m, double x, double y, double z, double height, double chord) {
		double t = 0.05;
		m.hexa(new Vec3[] {v(x + t, y + height, z - chord * 0.55), v(x - t, y + height, z - chord * 0.55), v(x - t, y + height, z - chord), v(x + t, y + height, z - chord)},
				new Vec3[] {v(x + t, y, z + chord * 0.2), v(x - t, y, z + chord * 0.2), v(x - t, y, z - chord), v(x + t, y, z - chord)}, Mesh.TOP, Mesh.TOP);
	}

	private static void engine(Mesh m, PlaneSpec spec, double x, double y, double z, float spin) {
		boolean radial = spec == PlaneSpec.B17 || spec == PlaneSpec.G4M;
		double r = radial ? 0.62 : 0.45;
		m.tube(x, y, z + 1.4, radial ? r : r * 0.6, y, z + 0.3, r, radial ? Mesh.DARK : Mesh.TOP, radial ? Mesh.DARK : Mesh.BELLY);
		m.tube(x, y, z + 0.3, r, y, z - 2.2, r * 0.4, Mesh.TOP, Mesh.BELLY);
		prop(m, x, y, z + 1.52, 1.35, 3, spin);
	}

	private static void prop(Mesh m, double x, double y, double z, double radius, int blades, float spin) {
		m.tube(x, y, z + 0.3, 0.03, y, z - 0.1, 0.2, Mesh.METAL, Mesh.METAL);
		for (int i = 0; i < blades; i++) {
			double a = Math.toRadians(spin) + Math.PI * 2 * i / blades;
			double cx = Math.cos(a), cy = Math.sin(a);
			Vec3 w = v(-cy * 0.09, cx * 0.09, 0), c = v(x, y, z);
			Vec3 mid = c.add(cx * radius * 0.87, cy * radius * 0.87, 0), end = c.add(cx * radius, cy * radius, 0);
			m.quad(c.add(w), mid.add(w), mid.subtract(w), c.subtract(w), Mesh.DARK, null);
			m.quad(mid.add(w), end.add(w), end.subtract(w), mid.subtract(w), Mesh.TIP, null);
		}
	}

	/** The B-17's Sperry ball turret, with its two .50 calibre guns and curled-up gunner. */
	private static void ballTurret(Mesh m, Vec3 c, PlaneRenderState s) {
		double r = 0.6;
		boolean occupiedByViewer = s.inside && !s.pilot;
		if (!occupiedByViewer) {
			double[] rings = {-1, -0.7, 0, 0.7, 1};
			for (int i = 0; i < 4; i++) {
				double a = rings[i], b = rings[i + 1];
				m.tube(c.x, c.y, c.z + a * r, Math.sqrt(1 - a * a) * r + 0.02, c.y, c.z + b * r, Math.sqrt(1 - b * b) * r + 0.02,
						i == 2 ? Mesh.GLASS : Mesh.METAL, i == 2 ? Mesh.GLASS : Mesh.METAL);
			}
			m.box(c.x, c.y, c.z, 0.32, 0.32, 0.32, Mesh.SKIN);
			m.box(c.x, c.y - 0.25, c.z - 0.1, 0.45, 0.25, 0.4, Mesh.INTERIOR);
		}
		m.box(c.x, c.y + r + 0.15, c.z, 0.2, 0.4, 0.2, Mesh.METAL);
		double yaw = Math.toRadians(s.turretYaw), pitch = Math.toRadians(Math.clamp(s.turretPitch, 0, 90));
		Vec3 dir = v(-Math.sin(yaw) * Math.cos(pitch), -Math.sin(pitch), Math.cos(yaw) * Math.cos(pitch));
		Vec3 right = v(Math.cos(yaw), 0, Math.sin(yaw)).scale(0.38);
		for (int side = -1; side <= 1; side += 2) barrel(m, c.add(right.scale(side)).add(0, -0.15, 0), dir, 1.25);
	}

	private static void barrel(Mesh m, Vec3 from, Vec3 dir, double length) {
		Vec3 to = from.add(dir.scale(length));
		Vec3 a = dir.cross(Math.abs(dir.y) > 0.9 ? v(1, 0, 0) : v(0, 1, 0)).normalize().scale(0.045), b = dir.cross(a).normalize().scale(0.045);
		m.quad(from.add(a), to.add(a), to.subtract(a), from.subtract(a), Mesh.DARK, null);
		m.quad(from.add(b), to.add(b), to.subtract(b), from.subtract(b), Mesh.DARK, null);
	}

	private static void gunBarrels(Mesh m, PlaneSpec spec) {
		for (PlaneSpec.Turret t : spec.turrets()) {
			if (t.kind() == PlaneSpec.TurretKind.BALL) continue;
			Vec3 dir = switch (t.kind()) {
				case NOSE -> v(0, 0, 1); case TAIL -> v(0, 0, -1); case LEFT -> v(1, 0, 0); case RIGHT -> v(-1, 0, 0);
				case TOP -> v(0, 0.3, -1).normalize(); default -> v(0, -0.3, -1).normalize();
			};
			Vec3 base = t.pos().add(dir.scale(0.45)).add(0, -0.25, 0);
			if (t.kind() == PlaneSpec.TurretKind.TOP || t.kind() == PlaneSpec.TurretKind.VENTRAL) {
				m.box(t.pos().x, t.pos().y - 0.1, t.pos().z, 0.75, 0.45, 0.85, Mesh.GLASS);
			}
			barrel(m, base, dir, 1.1);
		}
	}
}
