package com.warplanes.client;

import com.warplanes.Angles;
import com.warplanes.PlaneEntity;
import com.warplanes.WarPlanes;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;

/** Looping engine or airframe sound that follows one aircraft. */
public class PlaneSound extends AbstractTickableSoundInstance {
	private final PlaneEntity plane;
	private final boolean engine;
	private float lastYaw, lastPitch, strain;
	private double lastDistance = -1;

	PlaneSound(PlaneEntity plane, boolean engine) {
		super(WarPlanes.sound(engine ? plane.spec.engine.id() : "airframe"), SoundSource.NEUTRAL, SoundInstance.createUnseededRandom());
		this.plane = plane;
		this.engine = engine;
		this.looping = true;
		this.delay = 0;
		this.volume = 0.01f;
		this.lastYaw = plane.getYRot();
		this.lastPitch = plane.getXRot();
		follow();
	}

	public boolean canStartSilent() { return true; }

	private void follow() { x = plane.getX(); y = plane.getY(); z = plane.getZ(); }

	@Override
	public void tick() {
		if (plane.isRemoved()) { stop(); return; }
		follow();
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null) return;
		if (engine) {
			float t = plane.throttle();
			boolean running = plane.fuel() > 0 && (plane.getFirstPassenger() != null || plane.speed() > 0.2f);
			volume = Mth.lerp(0.15f, volume, running ? 0.6f + t * 2.4f : 0.001f);
			float p = 0.65f + t * 0.55f + plane.speed() * 0.06f;
			// Doppler: aircraft coming toward you sound higher, going away lower.
			double distance = mc.player.position().distanceTo(plane.position());
			if (lastDistance >= 0 && mc.player.getVehicle() != plane) p *= (float) Math.clamp(1 - (distance - lastDistance) / 17, 0.8, 1.25);
			lastDistance = distance;
			pitch = Math.clamp(Mth.lerp(0.2f, pitch, p), 0.5f, 2);
		} else {
			// Wind roar rises with speed, and with how hard the aircraft is turning.
			float turning = Math.abs(Angles.wrap(plane.getYRot() - lastYaw)) + Math.abs(plane.getXRot() - lastPitch);
			lastYaw = plane.getYRot();
			lastPitch = plane.getXRot();
			strain = Mth.lerp(0.15f, strain, Math.min(1, turning / 3));
			float speed = plane.onGround() ? 0 : plane.speed();
			volume = Math.clamp(speed * 0.25f + strain * speed * 1.2f, 0.001f, 2);
			pitch = Math.clamp(0.8f + speed * 0.15f + strain * 0.6f, 0.5f, 2);
		}
	}
}
