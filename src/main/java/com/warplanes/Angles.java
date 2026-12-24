package com.warplanes;

/** Our own small math helpers, so the mod does not depend on game utilities that change between versions. */
public final class Angles {
	public static float wrap(float degrees) {
		float d = degrees % 360;
		if (d >= 180) d -= 360;
		if (d < -180) d += 360;
		return d;
	}

	public static float approach(float current, float target, float step) {
		return current < target ? Math.min(current + step, target) : Math.max(current - step, target);
	}
}
