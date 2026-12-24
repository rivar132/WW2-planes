package com.warplanes;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record ControlPayload(float aimYaw, float aimPitch, int flags) implements CustomPacketPayload {
	public static final int THROTTLE_UP = 1, THROTTLE_DOWN = 2, BRAKE = 4, FIRE = 8, ROCKET = 16, BOMB = 32, GEAR = 64, FLAPS = 128,
			RUDDER_LEFT = 256, RUDDER_RIGHT = 512;
	public static final CustomPacketPayload.Type<ControlPayload> TYPE = new CustomPacketPayload.Type<>(WarPlanes.id("control"));
	public static final StreamCodec<RegistryFriendlyByteBuf, ControlPayload> CODEC = StreamCodec.composite(
			ByteBufCodecs.FLOAT, ControlPayload::aimYaw, ByteBufCodecs.FLOAT, ControlPayload::aimPitch,
			ByteBufCodecs.VAR_INT, ControlPayload::flags, ControlPayload::new);

	@Override
	public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
