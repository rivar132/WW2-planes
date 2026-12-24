package com.warplanes;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** A rocket or bomb in flight. */
public class OrdnanceEntity extends Entity {
	public static final int ROCKET = 0, BOMB = 1;
	private static final EntityDataAccessor<Integer> KIND = SynchedEntityData.defineId(OrdnanceEntity.class, EntityDataSerializers.INT);
	private PlaneEntity owner;
	private boolean airBurst;
	private Vec3 velocity = Vec3.ZERO;
	private int age;

	public OrdnanceEntity(EntityType<? extends OrdnanceEntity> type, Level level) { super(type, level); }

	public static void spawn(ServerLevel level, Vec3 pos, Vec3 velocity, int kind, PlaneEntity owner, Entity shooter) {
		OrdnanceEntity o = new OrdnanceEntity(WarPlanes.ORDNANCE, level);
		o.entityData.set(KIND, kind);
		o.owner = owner;
		o.airBurst = kind == ROCKET && owner.spec.rocket.airBurst;
		o.velocity = velocity;
		o.snapTo(pos.x, pos.y, pos.z, owner.getYRot(), owner.getXRot());
		level.addFreshEntity(o);
	}

	public int kind() { return entityData.get(KIND); }

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) { builder.define(KIND, ROCKET); }

	@Override
	public void tick() {
		super.tick();
		if (level().isClientSide()) return;
		ServerLevel level = (ServerLevel) level();
		if (owner == null || ++age > 200) { discard(); return; }
		if (kind() == BOMB) {
			velocity = velocity.scale(0.99).add(0, -0.05, 0);
		} else {
			if (age < 30) velocity = velocity.add(velocity.normalize().scale(0.08));
			velocity = velocity.add(0, -0.008, 0);
			level.sendParticles(ParticleTypes.LARGE_SMOKE, getX(), getY(), getZ(), 1, 0, 0, 0, 0);
		}
		Vec3 from = position(), to = from.add(velocity);
		HitResult block = level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, this));
		Vec3 end = block.getType() == HitResult.Type.MISS ? to : block.getLocation();
		PlaneEntity struck = null;
		boolean fuzed = false;
		if (age > 4) {
			for (Entity e : level.getEntities(this, getBoundingBox().expandTowards(velocity).inflate(12), e -> e instanceof PlaneEntity && e != owner)) {
				PlaneEntity plane = (PlaneEntity) e;
				if (plane.hitTest(from, end).isPresent()) struck = plane;
				else if (airBurst && plane.position().add(0, plane.spec.axisHeight(), 0).distanceTo(end) < 5) fuzed = true;
			}
		}
		double horizontal = velocity.horizontalDistance();
		setRot((float) Math.toDegrees(Mth.atan2(-velocity.x, velocity.z)), (float) Math.toDegrees(Mth.atan2(-velocity.y, horizontal)));
		setPos(end.x, end.y, end.z);
		boolean timeFuze = airBurst && age > 40;
		if (struck != null || fuzed || timeFuze || block.getType() != HitResult.Type.MISS) {
			if (struck != null) struck.damage(level, kind() == BOMB ? 90 : 45, owner);
			boolean inAir = block.getType() == HitResult.Type.MISS;
			float power = kind() == BOMB ? 5 : airBurst ? 3 : 3.5f;
			discard();
			level.explode(this, end.x, end.y, end.z, power, inAir ? Level.ExplosionInteraction.NONE : Level.ExplosionInteraction.TNT);
		}
	}

	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float amount) { return false; }

	@Override
	protected void addAdditionalSaveData(ValueOutput out) { }

	@Override
	protected void readAdditionalSaveData(ValueInput in) { }
}
