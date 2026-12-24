package com.warplanes;

import java.util.List;
import net.minecraft.world.phys.Vec3;

/** Historical data for each aircraft. Distances are blocks (bombers are drawn at 0.7 scale), speeds are km/h. */
public enum PlaneSpec {
	P51D("p51d", "P-51D Mustang", Nation.USA, 703, 120, 2.6f, 11.3f, 9.8f, Engine.MERLIN, 1, 6, 2, Gun.MG, 6, Rocket.HVAR),
	SPITFIRE("spitfire", "Spitfire Mk IX", Nation.BRITAIN, 657, 110, 3.2f, 11.2f, 9.5f, Engine.MERLIN, 1, 2, 2, Gun.MIXED, 6, Rocket.RP3),
	BF109("bf109", "Bf 109 G-6", Nation.GERMANY, 640, 105, 2.8f, 9.9f, 9.0f, Engine.DB605, 1, 2, 1, Gun.CANNON, 3, Rocket.WGR21),
	ZERO("zero", "A6M5 Zero", Nation.JAPAN, 565, 80, 3.8f, 12.0f, 9.1f, Engine.SAKAE, 1, 4, 2, Gun.MIXED, 4, Rocket.NO6),
	B17("b17", "B-17G Flying Fortress", Nation.USA, 462, 360, 1.3f, 22.0f, 16.0f, Engine.CYCLONE, 4, 0, 12, Gun.MG, 0, Rocket.HVAR),
	LANCASTER("lancaster", "Avro Lancaster", Nation.BRITAIN, 454, 320, 1.3f, 21.8f, 14.8f, Engine.MERLIN, 4, 0, 20, Gun.MG, 0, Rocket.RP3),
	HE111("he111", "He 111 H-6", Nation.GERMANY, 440, 250, 1.4f, 15.8f, 11.5f, Engine.JUMO, 2, 0, 8, Gun.MG, 0, Rocket.WGR21),
	G4M("g4m", "G4M2 Betty", Nation.JAPAN, 437, 190, 1.7f, 17.5f, 14.0f, Engine.KASEI, 2, 0, 4, Gun.MG, 0, Rocket.NO6);

	public enum Nation { USA, BRITAIN, GERMANY, JAPAN; public boolean axis() { return this == GERMANY || this == JAPAN; } }
	public enum Engine { MERLIN, DB605, SAKAE, CYCLONE, JUMO, KASEI; public String id() { return name().toLowerCase(java.util.Locale.ROOT); } }
	public enum Gun { MG, CANNON, MIXED }
	/** All rockets here were unguided, as in the war. airBurst ones use a fuze that bursts near enemy aircraft. */
	public enum Rocket {
		HVAR("HVAR", false), RP3("RP-3", false), WGR21("Werfer-Granate 21", true), NO6("No.6 Type 3 rocket bomb", true);
		public final String title; public final boolean airBurst;
		Rocket(String title, boolean airBurst) { this.title = title; this.airBurst = airBurst; }
	}
	public enum TurretKind { NOSE, TOP, BALL, TAIL, LEFT, RIGHT, VENTRAL }
	/** pos is where the gunner's eye sits, in plane space: +x left, +y up, +z forward. */
	public record Turret(TurretKind kind, Vec3 pos) {
		public boolean canAim(Vec3 d) {
			return switch (kind) {
				case NOSE -> d.z > 0.5; case TOP -> d.y > -0.1; case BALL -> d.y < 0.15; case TAIL -> d.z < -0.5;
				case LEFT -> d.x > 0.5; case RIGHT -> d.x < -0.5; case VENTRAL -> d.y < 0.15 && d.z < 0.3;
			};
		}
	}

	public static final double SPEED_SCALE = 2.0 / 703.0;
	public final String id, title; public final Nation nation; public final int kmh, health;
	public final float turnRate, span, length; public final Engine engine; public final int engines, rockets, bombs, forwardGuns;
	public final Gun gun; public final Rocket rocket;

	PlaneSpec(String id, String title, Nation nation, int kmh, int health, float turnRate, float span, float length, Engine engine, int engines,
			int rockets, int bombs, Gun gun, int forwardGuns, Rocket rocket) {
		this.id = id; this.title = title; this.nation = nation; this.kmh = kmh; this.health = health; this.turnRate = turnRate;
		this.span = span; this.length = length; this.engine = engine; this.engines = engines;
		this.rockets = rockets; this.bombs = bombs; this.gun = gun; this.forwardGuns = forwardGuns; this.rocket = rocket;
	}

	public boolean bomber() { return engines > 1; }
	public double maxSpeed() { return kmh * SPEED_SCALE; }
	public float radius() { return bomber() ? 1.15f : 0.62f; }
	public float axisHeight() { return bomber() ? 2.2f : 1.5f; }
	public int ammo() { return bomber() ? 4000 : 1600; }
	public Vec3 pilotEye() {
		return bomber() ? new Vec3(this == HE111 || this == G4M ? 0.35 : 0, axisHeight() + 1.35, length * 0.22) : new Vec3(0, axisHeight() + 0.85, -0.4);
	}

	public List<Turret> turrets() {
		double h = axisHeight(), l = length;
		return switch (this) {
			case B17 -> List.of(turret(TurretKind.BALL, 0, h - 1.45, -l * 0.08), turret(TurretKind.TOP, 0, h + 1.5, l * 0.12),
					turret(TurretKind.TAIL, 0, h + 0.3, -l * 0.66), turret(TurretKind.NOSE, 0, h - 0.5, l * 0.38),
					turret(TurretKind.LEFT, 1.0, h + 0.2, -l * 0.25), turret(TurretKind.RIGHT, -1.0, h + 0.2, -l * 0.25));
			case LANCASTER -> List.of(turret(TurretKind.NOSE, 0, h + 0.2, l * 0.37), turret(TurretKind.TOP, 0, h + 1.5, -l * 0.18),
					turret(TurretKind.TAIL, 0, h + 0.3, -l * 0.66));
			case HE111 -> List.of(turret(TurretKind.NOSE, 0, h + 0.1, l * 0.37), turret(TurretKind.TOP, 0, h + 1.3, -l * 0.15),
					turret(TurretKind.VENTRAL, 0, h - 1.3, -l * 0.12));
			case G4M -> List.of(turret(TurretKind.NOSE, 0, h + 0.1, l * 0.37), turret(TurretKind.TOP, 0, h + 1.45, -l * 0.15),
					turret(TurretKind.TAIL, 0, h + 0.2, -l * 0.66));
			default -> List.of();
		};
	}

	private static Turret turret(TurretKind k, double x, double y, double z) { return new Turret(k, new Vec3(x, y, z)); }
}
