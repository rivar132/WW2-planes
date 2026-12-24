package com.warplanes.client;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

import com.mojang.blaze3d.platform.InputConstants;
import com.warplanes.ControlPayload;
import com.warplanes.OrdnanceEntity;
import com.warplanes.PlaneEntity;
import com.warplanes.PlaneSpec;
import com.warplanes.WarPlanes;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.core.registries.BuiltInClientRegistries;
import net.minecraft.client.core.registries.ClientRegistries;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;

public class WarPlanesClient implements ClientModInitializer {
	private static final Map<PlaneEntity, PlaneSound[]> SOUNDS = new HashMap<>();
	private static KeyMapping gear, flaps, fire, rocket, bomb, freeLook;
	private static float aimYaw, aimPitch;
	private static boolean wasRiding;

	@Override
	public void onInitializeClient() {
		for (EntityType<PlaneEntity> type : WarPlanes.PLANES.values()) {
			// The lambda uses "type" so that each plane gets its own provider object; the registry rejects duplicates.
			renderer(type, context -> {
				Objects.requireNonNull(type);
				return new PlaneRenderer(context);
			});
		}
		EntityRendererProvider<OrdnanceEntity> ordnance = OrdnanceRenderer::new;
		renderer(WarPlanes.ORDNANCE, ordnance);

		KeyMapping.Category category = KeyMapping.Category.register(WarPlanes.id("flight"));
		gear = key("gear", InputConstants.KEY_G, category);
		flaps = key("flaps", InputConstants.KEY_V, category);
		fire = key("fire", InputConstants.KEY_R, category);
		rocket = key("rocket", InputConstants.KEY_Z, category);
		bomb = key("bomb", InputConstants.KEY_B, category);
		freeLook = key("free_look", InputConstants.KEY_C, category);

		ClientTickEvents.END_CLIENT_TICK.register(WarPlanesClient::tick);
		HudElementRegistry.addLast(WarPlanes.id("flight_hud"), WarPlanesClient::hud);
	}

	private static <T extends Entity> void renderer(EntityType<T> type, EntityRendererProvider<T> provider) {
		ResourceKey<EntityRendererProvider<?>> key = ResourceKey.create(ClientRegistries.ENTITY_RENDERER, BuiltInRegistries.ENTITY_TYPE.getKey(type));
		Registry.register(BuiltInClientRegistries.ENTITY_RENDERER, key, provider);
	}

	private static KeyMapping key(String name, int code, KeyMapping.Category category) {
		return KeyMappingHelper.registerKeyMapping(new KeyMapping("key.warplanes." + name, code, category));
	}

	private static void tick(Minecraft client) {
		if (client.level == null || client.player == null) {
			SOUNDS.clear();
			wasRiding = false;
			return;
		}
		SOUNDS.keySet().removeIf(Entity::isRemoved);
		for (Entity e : client.level.entitiesForRendering()) {
			if (e instanceof PlaneEntity plane && !SOUNDS.containsKey(plane) && plane.distanceToSqr(client.player) < 128 * 128) {
				PlaneSound[] pair = {new PlaneSound(plane, true), new PlaneSound(plane, false)};
				SOUNDS.put(plane, pair);
				for (PlaneSound sound : pair) client.getSoundManager().play(sound);
			}
		}

		if (!(client.player.getVehicle() instanceof PlaneEntity plane)) {
			wasRiding = false;
			return;
		}
		if (!wasRiding) {
			// Face the way the aircraft faces when you climb in.
			client.player.setYRot(plane.getYRot());
			client.player.setXRot(0);
			aimYaw = plane.getYRot();
			aimPitch = 0;
			wasRiding = true;
		}
		if (!freeLook.isDown()) {
			aimYaw = client.player.getYRot();
			aimPitch = client.player.getXRot();
		}
		int flags = 0;
		if (client.options.keyUp.isDown()) flags |= ControlPayload.THROTTLE_UP;
		if (client.options.keyDown.isDown()) flags |= ControlPayload.THROTTLE_DOWN;
		if (client.options.keyLeft.isDown()) flags |= ControlPayload.RUDDER_LEFT;
		if (client.options.keyRight.isDown()) flags |= ControlPayload.RUDDER_RIGHT;
		if (client.options.keyJump.isDown()) flags |= ControlPayload.BRAKE;
		if (fire.isDown() || client.options.keyAttack.isDown()) flags |= ControlPayload.FIRE;
		if (rocket.isDown()) flags |= ControlPayload.ROCKET;
		if (bomb.isDown()) flags |= ControlPayload.BOMB;
		while (gear.consumeClick()) flags |= ControlPayload.GEAR;
		while (flaps.consumeClick()) flags |= ControlPayload.FLAPS;
		ClientPlayNetworking.send(new ControlPayload(aimYaw, aimPitch, flags));
	}

	private static void hud(GuiGraphicsExtractor g) {
		Minecraft client = Minecraft.getInstance();
		if (client.player == null || !(client.player.getVehicle() instanceof PlaneEntity p)) return;
		PlaneSpec s = p.spec;
		boolean pilot = p.getFirstPassenger() == client.player;
		int x = 6, y = 6;
		g.fill(x - 3, y - 3, x + 150, y + 78, 0x90000000);
		g.text(client.font, s.title + (pilot ? "" : "  (gunner)"), x, y, 0xFFFFE08A);
		g.fill(x, y + 12, x + 140, y + 17, 0xFF402020);
		g.fill(x, y + 12, x + (int) (140 * Math.max(0, p.health()) / s.health), y + 17, 0xFF50D050);
		g.text(client.font, "Armor " + p.armor() + "/3   Fuel " + Math.round(p.fuel() / PlaneEntity.MAX_FUEL * 100) + "%", x, y + 21, 0xFFFFFFFF);
		g.text(client.font, "Throttle " + Math.round(p.throttle() * 100) + "%   " + Math.round(p.speed() / PlaneSpec.SPEED_SCALE) + " km/h", x, y + 32, 0xFFFFFFFF);
		g.text(client.font, "Gear " + (p.gearDown() ? "DOWN" : "UP") + "   Flaps " + (p.flapsDown() ? "DOWN" : "UP"), x, y + 43, 0xFFFFFFFF);
		g.text(client.font, "Ammo " + p.ammo() + "   Bombs " + p.bombs(), x, y + 54, 0xFFFFFFFF);
		if (!s.bomber()) g.text(client.font, s.rocket.title + " x" + p.rockets(), x, y + 65, 0xFFFFFFFF);
		else g.text(client.font, "Crew " + p.getPassengers().size() + "/" + (1 + s.turrets().size()), x, y + 65, 0xFFFFFFFF);
	}
}
