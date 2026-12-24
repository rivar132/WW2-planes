package com.warplanes;

import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Function;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.creativetab.v1.FabricCreativeModeTab;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;

public class WarPlanes implements ModInitializer {
	public static final String MOD_ID = "warplanes";
	public static final Map<PlaneSpec, EntityType<PlaneEntity>> PLANES = new EnumMap<>(PlaneSpec.class);
	public static final Map<String, SoundEvent> SOUNDS = new LinkedHashMap<>();
	private static final Map<PlaneSpec, Item> PLANE_ITEMS = new EnumMap<>(PlaneSpec.class);
	public static EntityType<OrdnanceEntity> ORDNANCE;
	public static Item ARMOR_PLATE;

	public static Identifier id(String path) { return Identifier.fromNamespaceAndPath(MOD_ID, path); }
	public static SoundEvent sound(String name) { return SOUNDS.get(name); }

	@Override
	public void onInitialize() {
		for (String s : new String[] {"merlin", "db605", "sakae", "cyclone", "jumo", "kasei", "airframe", "mg", "cannon", "rocket",
				"bomb", "flaps", "gear", "hit"}) {
			SOUNDS.put(s, Registry.register(BuiltInRegistries.SOUND_EVENT, id(s), SoundEvent.createVariableRangeEvent(id(s))));
		}

		for (PlaneSpec spec : PlaneSpec.values()) {
			ResourceKey<EntityType<?>> key = ResourceKey.create(Registries.ENTITY_TYPE, id(spec.id));
			EntityType<PlaneEntity> type = EntityType.Builder.<PlaneEntity>of((t, level) -> new PlaneEntity(t, level, spec), MobCategory.MISC)
					.sized(spec.bomber() ? 5.0f : 2.8f, spec.bomber() ? 3.4f : 2.3f).clientTrackingRange(12).updateInterval(1).build(key);
			PLANES.put(spec, Registry.register(BuiltInRegistries.ENTITY_TYPE, key, type));
			PLANE_ITEMS.put(spec, item(spec.id, p -> new PlaneItem(spec, p.stacksTo(1))));
		}

		ResourceKey<EntityType<?>> ordnanceKey = ResourceKey.create(Registries.ENTITY_TYPE, id("ordnance"));
		ORDNANCE = Registry.register(BuiltInRegistries.ENTITY_TYPE, ordnanceKey,
				EntityType.Builder.<OrdnanceEntity>of(OrdnanceEntity::new, MobCategory.MISC).sized(0.4f, 0.4f)
						.clientTrackingRange(10).updateInterval(1).build(ordnanceKey));
		ARMOR_PLATE = item("armor_plate", p -> new Item(p.stacksTo(16)));

		ResourceKey<CreativeModeTab> tab = ResourceKey.create(Registries.CREATIVE_MODE_TAB, id("planes"));
		Registry.register(BuiltInRegistries.CREATIVE_MODE_TAB, tab, FabricCreativeModeTab.builder()
				.title(Component.translatable("itemGroup.warplanes"))
				.icon(() -> new ItemStack(PLANE_ITEMS.get(PlaneSpec.SPITFIRE)))
				.displayItems((context, output) -> {
					PLANE_ITEMS.values().forEach(output::accept);
					output.accept(ARMOR_PLATE);
				}).build());

		PayloadTypeRegistry.serverboundPlay().register(ControlPayload.TYPE, ControlPayload.CODEC);
		ServerPlayNetworking.registerGlobalReceiver(ControlPayload.TYPE, (payload, context) -> {
			if (context.player().getVehicle() instanceof PlaneEntity plane) plane.handleInput(context.player(), payload);
		});
		ServerTickEvents.END_LEVEL_TICK.register(Ballistics::tick);
	}

	private static Item item(String name, Function<Item.Properties, Item> factory) {
		ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, id(name));
		return Registry.register(BuiltInRegistries.ITEM, key, factory.apply(new Item.Properties().setId(key)));
	}
}
