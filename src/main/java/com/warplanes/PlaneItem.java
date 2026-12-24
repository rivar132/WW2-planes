package com.warplanes;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;

public class PlaneItem extends Item {
	private final PlaneSpec spec;

	public PlaneItem(PlaneSpec spec, Properties properties) {
		super(properties);
		this.spec = spec;
	}

	@Override
	public InteractionResult useOn(UseOnContext context) {
		Level level = context.getLevel();
		if (level.isClientSide()) return InteractionResult.SUCCESS;
		BlockPos pos = context.getClickedPos().relative(context.getClickedFace());
		PlaneEntity plane = new PlaneEntity(WarPlanes.PLANES.get(spec), level, spec);
		float yaw = context.getPlayer() == null ? 0 : context.getPlayer().getYRot();
		plane.snapTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, yaw, 0);
		if (!level.noCollision(plane)) {
			if (context.getPlayer() != null) context.getPlayer().sendOverlayMessage(Component.literal("Not enough room here. Find open, flat ground."));
			return InteractionResult.FAIL;
		}
		level.addFreshEntity(plane);
		if (context.getPlayer() == null || !context.getPlayer().hasInfiniteMaterials()) context.getItemInHand().shrink(1);
		return InteractionResult.SUCCESS;
	}
}
