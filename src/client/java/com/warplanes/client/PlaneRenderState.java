package com.warplanes.client;

import com.warplanes.PlaneSpec;
import net.minecraft.client.renderer.entity.state.EntityRenderState;

public class PlaneRenderState extends EntityRenderState {
	PlaneSpec spec;
	float yaw, pitch, roll, gear, flaps, prop, throttle, speed, altitude, climb, fuel, turretYaw, turretPitch;
	boolean inside, pilot;
}
