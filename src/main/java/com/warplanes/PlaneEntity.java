package com.warplanes;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** The server flies every plane, so all players see the same thing and clients cannot cheat positions. */
public class PlaneEntity extends Entity {
	private static final EntityDataAccessor<Float> HEALTH = SynchedEntityData.defineId(PlaneEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Float> THROTTLE = SynchedEntityData.defineId(PlaneEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Float> SPEED = SynchedEntityData.defineId(PlaneEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Float> ROLL = SynchedEntityData.defineId(PlaneEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Float> FUEL = SynchedEntityData.defineId(PlaneEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Integer> ARMOR = SynchedEntityData.defineId(PlaneEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> AMMO = SynchedEntityData.defineId(PlaneEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> ROCKETS = SynchedEntityData.defineId(PlaneEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> BOMBS = SynchedEntityData.defineId(PlaneEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Boolean> GEAR = SynchedEntityData.defineId(PlaneEntity.class, EntityDataSerializers.BOOLEAN);
	private static final EntityDataAccessor<Boolean> FLAPS = SynchedEntityData.defineId(PlaneEntity.class, EntityDataSerializers.BOOLEAN);

	public static final int MAX_ARMOR = 3;
	public static final float MAX_FUEL = 24000;
	public final PlaneSpec spec;
	/** Client-side animation values. */
	public float gearAnim = 1, gearAnimOld = 1, flapAnim, flapAnimOld, prop, propOld, rollOld;
	private int flags, inputAge = 100, gunCooldown, rocketCooldown, bombCooldown;
	private float aimYaw, aimPitch;
	private final List<LivingEntity> crew = new ArrayList<>();

	public PlaneEntity(EntityType<?> type, Level level, PlaneSpec spec) {
		super(type, level);
		this.spec = spec;
		entityData.set(HEALTH, (float) spec.health);
		entityData.set(AMMO, spec.ammo());
		entityData.set(ROCKETS, spec.bomber() ? 0 : spec.rockets);
		entityData.set(BOMBS, spec.bombs);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		builder.define(HEALTH, 1f); builder.define(THROTTLE, 0f); builder.define(SPEED, 0f); builder.define(ROLL, 0f);
		builder.define(FUEL, MAX_FUEL); builder.define(ARMOR, 0); builder.define(AMMO, 0); builder.define(ROCKETS, 0);
		builder.define(BOMBS, 0); builder.define(GEAR, true); builder.define(FLAPS, false);
	}

	public float health() { return entityData.get(HEALTH); }
	public float throttle() { return entityData.get(THROTTLE); }
	public float speed() { return entityData.get(SPEED); }
	public float roll() { return entityData.get(ROLL); }
	public float fuel() { return entityData.get(FUEL); }
	public int armor() { return entityData.get(ARMOR); }
	public int ammo() { return entityData.get(AMMO); }
	public int rockets() { return entityData.get(ROCKETS); }
	public int bombs() { return entityData.get(BOMBS); }
	public boolean gearDown() { return entityData.get(GEAR); }
	public boolean flapsDown() { return entityData.get(FLAPS); }

	/** Rotates a plane-space offset (+x left, +y up, +z nose) into world space. */
	public Vec3 toWorld(Vec3 v) { return rotateLocal(v, getYRot(), getXRot(), roll()); }

	public static Vec3 rotateLocal(Vec3 v, float yaw, float pitch, float roll) {
		double r = Math.toRadians(roll), p = Math.toRadians(pitch), y = Math.toRadians(-yaw);
		double x1 = v.x * Math.cos(r) - v.y * Math.sin(r), y1 = v.x * Math.sin(r) + v.y * Math.cos(r);
		double y2 = y1 * Math.cos(p) - v.z * Math.sin(p), z2 = y1 * Math.sin(p) + v.z * Math.cos(p);
		return new Vec3(x1 * Math.cos(y) + z2 * Math.sin(y), y2, -x1 * Math.sin(y) + z2 * Math.cos(y));
	}

	private Vec3 toLocal(Vec3 world) {
		Vec3 d = world.subtract(position());
		return new Vec3(d.dot(toWorld(new Vec3(1, 0, 0))), d.dot(toWorld(new Vec3(0, 1, 0))), d.dot(toWorld(new Vec3(0, 0, 1))));
	}

	/** Bullet test against the fuselage, wings and tail instead of one big box. Returns the world hit point. */
	public Optional<Vec3> hitTest(Vec3 from, Vec3 to) {
		Vec3 a = toLocal(from), b = toLocal(to);
		double r = spec.radius() + 0.15, h = spec.axisHeight(), l = spec.length, s = spec.span / 2;
		AABB[] parts = {
			new AABB(-r, h - r, -l * 0.65, r, h + r, l * 0.42),
			new AABB(-s, h - 0.6, -l * 0.1, s, h + 0.6, l * 0.14),
			new AABB(-s * 0.36, h - 0.3, -l * 0.65, s * 0.36, h + 2.0, -l * 0.5)};
		for (AABB part : parts) {
			Optional<Vec3> hit = part.contains(a) ? Optional.of(a) : part.clip(a, b);
			if (hit.isPresent()) return Optional.of(position().add(toWorld(hit.get())));
		}
		return Optional.empty();
	}

	/** Lets wheels roll over one-block bumps. */
	public float maxUpStep() { return 1.0f; }

	@Override
	public boolean isPickable() { return !isRemoved(); }

	@Override
	protected boolean canAddPassenger(Entity passenger) { return getPassengers().size() < 1 + spec.turrets().size(); }

	public Vec3 seatOffset(int index) {
		return index <= 0 || index > spec.turrets().size() ? spec.pilotEye() : spec.turrets().get(index - 1).pos();
	}

	@Override
	protected void positionRider(Entity passenger, Entity.MoveFunction move) {
		Vec3 eye = position().add(toWorld(seatOffset(getPassengers().indexOf(passenger))));
		move.accept(passenger, eye.x, eye.y - passenger.getEyeHeight(), eye.z);
	}

	public void handleInput(Player player, ControlPayload in) {
		if (!Float.isFinite(in.aimYaw()) || !Float.isFinite(in.aimPitch())) return;
		int seat = getPassengers().indexOf(player);
		if (seat == 0) {
			aimYaw = in.aimYaw();
			aimPitch = Mth.clamp(in.aimPitch(), -70, 70);
			flags = in.flags();
			inputAge = 0;
			if ((flags & ControlPayload.GEAR) != 0 && !(onGround() && gearDown())) {
				entityData.set(GEAR, !gearDown());
				play("gear", 1.5f);
			}
			if ((flags & ControlPayload.FLAPS) != 0) {
				entityData.set(FLAPS, !flapsDown());
				play("flaps", 1.2f);
			}
		} else if (seat > 0 && seat <= spec.turrets().size() && (in.flags() & ControlPayload.FIRE) != 0) {
			PlaneSpec.Turret turret = spec.turrets().get(seat - 1);
			Vec3 dir = player.getLookAngle();
			Vec3 local = new Vec3(dir.dot(toWorld(new Vec3(1, 0, 0))), dir.dot(toWorld(new Vec3(0, 1, 0))), dir.dot(toWorld(new Vec3(0, 0, 1))));
			if (turret.canAim(local) && tickCount % 3 == 0 && ammo() > 0) fireTurret(turret, dir, player);
		}
	}

	private void fireTurret(PlaneSpec.Turret turret, Vec3 dir, Entity shooter) {
		Vec3 muzzle = position().add(toWorld(turret.pos())).add(dir.scale(1.2));
		Ballistics.fire((ServerLevel) level(), muzzle, dir.scale(7), 6, false, this, shooter);
		entityData.set(AMMO, Math.max(0, ammo() - 2));
		play("mg", 2.5f);
	}

	public void play(String name, float volume) {
		level().playSound(null, getX(), getY() + 1.5, getZ(), WarPlanes.sound(name), SoundSource.PLAYERS, volume, 0.95f + getRandom().nextFloat() * 0.1f);
	}

	@Override
	public void tick() {
		super.tick();
		if (level().isClientSide()) {
			gearAnimOld = gearAnim; flapAnimOld = flapAnim; propOld = prop; rollOld = roll();
			gearAnim = Mth.approach(gearAnim, gearDown() ? 1 : 0, 0.025f);
			flapAnim = Mth.approach(flapAnim, flapsDown() ? 1 : 0, 0.04f);
			prop += throttle() > 0 || speed() > 0.3f ? 40 + throttle() * 35 : 0;
			return;
		}
		ServerLevel level = (ServerLevel) level();
		Entity pilot = getFirstPassenger();
		boolean piloted = pilot instanceof Player;
		if (++inputAge > 10 || !piloted) flags = 0;
		fly(level, piloted);
		if (isRemoved()) return;

		if (gunCooldown > 0) gunCooldown--;
		if (rocketCooldown > 0) rocketCooldown--;
		if (bombCooldown > 0) bombCooldown--;
		if (piloted) {
			if ((flags & ControlPayload.FIRE) != 0) fireForward(level, pilot);
			if ((flags & ControlPayload.ROCKET) != 0) launchRocket(level, pilot);
			if ((flags & ControlPayload.BOMB) != 0) dropBomb(level, pilot);
			if (spec.bomber() && tickCount % 4 == 0) autoGunners(level);
		}
		if (health() < spec.health * 0.45f && tickCount % 2 == 0) {
			level.sendParticles(health() < spec.health * 0.2f ? ParticleTypes.FLAME : ParticleTypes.LARGE_SMOKE,
					getX(), getY() + spec.axisHeight(), getZ(), 3, 0.3, 0.3, 0.3, 0.01);
		}
		trackCrew();
	}

	private void fly(ServerLevel level, boolean piloted) {
		float throttle = throttle(), fuel = fuel(), speed = speed();
		float yaw = getYRot(), pitch = getXRot(), roll = roll();
		boolean grounded = onGround();
		if (piloted) {
			if ((flags & ControlPayload.THROTTLE_UP) != 0) throttle += 0.02f;
			if ((flags & ControlPayload.THROTTLE_DOWN) != 0) throttle -= 0.02f;
		} else {
			throttle = 0;
		}
		throttle = Mth.clamp(throttle, 0, 1);
		if (fuel <= 0) throttle = 0;
		fuel = Math.max(0, fuel - throttle);

		// Armour, lowered gear and flaps all cost speed.
		double max = spec.maxSpeed() * (1 - 0.07 * armor()) * (flapsDown() ? 0.72 : 1) * (gearDown() ? 0.85 : 1);
		double stall = spec.maxSpeed() * 0.27 * (flapsDown() ? 0.75 : 1) * (1 + 0.05 * armor());
		double accel = (spec.bomber() ? 0.006 : 0.011) * (1 - 0.1 * armor());
		double target = max * throttle;
		speed += (float) Mth.clamp((target - speed) * 0.05, -accel, accel);
		if (!grounded) speed += (float) (Math.sin(Math.toRadians(pitch)) * 0.014);
		if (grounded && ((flags & ControlPayload.BRAKE) != 0 || !piloted)) speed *= 0.93f;
		speed = (float) Mth.clamp(speed, 0, spec.maxSpeed() * 1.2);

		float turn = spec.turnRate * (1 - 0.08f * armor()) * (flapsDown() ? 1.15f : 1);
		float yawStep = 0;
		if (piloted) {
			float authority = (float) Mth.clamp(speed / (stall * 1.4), 0, 1);
			float limit = turn * (grounded ? Math.min(1, speed * 4) : authority);
			yawStep = Mth.clamp(Mth.wrapDegrees(aimYaw - yaw), -limit, limit);
			if ((flags & ControlPayload.RUDDER_LEFT) != 0) yawStep -= grounded ? Math.min(2, speed * 10) : turn * 0.4f;
			if ((flags & ControlPayload.RUDDER_RIGHT) != 0) yawStep += grounded ? Math.min(2, speed * 10) : turn * 0.4f;
			yaw += yawStep;
			float wanted = grounded ? (speed > stall ? Math.min(0, aimPitch) : 0) : aimPitch;
			pitch += Mth.clamp(wanted - pitch, -turn * authority, turn * authority);
		}
		float bank = grounded ? 0 : Mth.clamp(yawStep / Math.max(0.1f, turn) * 55, -60, 60);
		roll = Mth.approach(roll, bank, 3);

		Vec3 velocity = Vec3.directionFromRotation(pitch, yaw).scale(speed);
		if (!grounded && speed < stall) {
			double deficit = 1 - speed / stall;
			// Sink builds up gradually, so a parked or slow aircraft is not slammed into the ground.
			double sink = Math.max(getDeltaMovement().y - 0.04 * deficit, -0.9 * deficit);
			velocity = new Vec3(velocity.x, Math.min(velocity.y, sink), velocity.z);
			pitch = Mth.approach(pitch, 40, (float) deficit * 2);
		}
		if (grounded && velocity.y <= 0.01) velocity = new Vec3(velocity.x, -0.08, velocity.z);

		setRot(yaw, pitch);
		double before = velocity.horizontalDistance();
		move(MoverType.SELF, velocity);
		setDeltaMovement(velocity);

		if (horizontalCollision && before > 0.35) {
			damage(level, (float) (before * 160), null);
			speed *= 0.3f;
		}
		if (!grounded && onGround()) {
			boolean rough = velocity.y < -0.3 || Math.abs(pitch) > 20 || Math.abs(roll) > 25;
			boolean belly = !gearDown() && before > 0.25;
			if (rough || belly) damage(level, (float) (Math.abs(velocity.y) * 120 + (belly ? 30 : 0) + (rough ? 15 : 0)), null);
			setRot(yaw, 0);
			roll = 0;
		}
		if (isInWater()) {
			speed *= 0.85f;
			if (tickCount % 10 == 0) damage(level, 8, null);
		}
		entityData.set(THROTTLE, throttle);
		entityData.set(FUEL, fuel);
		entityData.set(SPEED, speed);
		entityData.set(ROLL, roll);
	}

	private void fireForward(ServerLevel level, Entity pilot) {
		if (spec.forwardGuns == 0 || gunCooldown > 0 || ammo() <= 0) return;
		gunCooldown = 2;
		Vec3 dir = toWorld(new Vec3(0, 0, 1));
		int barrels = Math.min(spec.forwardGuns, ammo());
		for (int i = 0; i < barrels; i++) {
			boolean cannon = spec.gun == PlaneSpec.Gun.CANNON ? i == 0 : spec.gun == PlaneSpec.Gun.MIXED && i < 2;
			double side = spec == PlaneSpec.BF109 ? (i == 0 ? 0 : (i == 1 ? 0.25 : -0.25)) : (i % 2 == 0 ? 1 : -1) * (1.6 + 0.35 * (i / 2));
			Vec3 local = new Vec3(side, spec.axisHeight(), spec == PlaneSpec.BF109 ? spec.length * 0.45 : 1.6);
			// Wing guns converge on a point about 100 blocks ahead.
			Vec3 aim = toWorld(new Vec3(-side, spec.pilotEye().y - spec.axisHeight(), 100)).normalize();
			Ballistics.fire(level, position().add(toWorld(local)), aim.scale(8).add(dir.scale(speed())), cannon ? 11 : 4, cannon, this, pilot);
		}
		entityData.set(AMMO, ammo() - barrels);
		play(spec.gun == PlaneSpec.Gun.MG ? "mg" : "cannon", 3);
	}

	private void launchRocket(ServerLevel level, Entity pilot) {
		if (rocketCooldown > 0 || rockets() <= 0) return;
		rocketCooldown = 12;
		double side = rockets() % 2 == 0 ? 3 : -3;
		Vec3 start = position().add(toWorld(new Vec3(side, spec.axisHeight() - 0.6, 1)));
		OrdnanceEntity.spawn(level, start, toWorld(new Vec3(0, 0.02, 1)).scale(speed() + 1.0), OrdnanceEntity.ROCKET, this, pilot);
		entityData.set(ROCKETS, rockets() - 1);
		play("rocket", 4);
	}

	private void dropBomb(ServerLevel level, Entity pilot) {
		if (bombCooldown > 0 || bombs() <= 0 || onGround()) return;
		bombCooldown = 8;
		Vec3 start = position().add(toWorld(new Vec3(0, spec.axisHeight() - spec.radius() - 0.6, 0)));
		OrdnanceEntity.spawn(level, start, getDeltaMovement(), OrdnanceEntity.BOMB, this, pilot);
		entityData.set(BOMBS, bombs() - 1);
		play("bomb", 4);
	}

	/** Empty gun positions defend the bomber against monsters and crewed enemy aircraft. */
	private void autoGunners(ServerLevel level) {
		List<PlaneSpec.Turret> turrets = spec.turrets();
		if (ammo() <= 0) return;
		List<Entity> targets = level.getEntities(this, getBoundingBox().inflate(48), e -> e instanceof Enemy
				|| e instanceof PlaneEntity p && p.spec.nation.axis() != spec.nation.axis() && p.getFirstPassenger() instanceof Player);
		if (targets.isEmpty()) return;
		int shots = 0;
		for (int i = Math.max(0, getPassengers().size() - 1); i < turrets.size() && shots < 3; i++) {
			PlaneSpec.Turret turret = turrets.get(i);
			Vec3 gun = position().add(toWorld(turret.pos()));
			for (Entity target : targets) {
				Vec3 point = target instanceof PlaneEntity p ? p.position().add(0, p.spec.axisHeight(), 0) : target.getBoundingBox().getCenter();
				Vec3 dir = point.add(target.getDeltaMovement().scale(point.distanceTo(gun) / 7)).subtract(gun).normalize();
				Vec3 local = new Vec3(dir.dot(toWorld(new Vec3(1, 0, 0))), dir.dot(toWorld(new Vec3(0, 1, 0))), dir.dot(toWorld(new Vec3(0, 0, 1))));
				if (!turret.canAim(local)) continue;
				if (level.clip(new ClipContext(gun.add(dir.scale(2)), point, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this))
						.getType() != HitResult.Type.MISS) continue;
				fireTurret(turret, dir, this);
				shots++;
				break;
			}
		}
	}

	/** Anyone who leaves the aircraft in the air gets a parachute, modelled as slow falling. */
	private void trackCrew() {
		for (LivingEntity member : crew) {
			if (member.getVehicle() != this && !onGround() && member.isAlive()) {
				member.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 600));
			}
		}
		crew.clear();
		for (Entity e : getPassengers()) {
			e.resetFallDistance();
			if (e instanceof LivingEntity living) {
				crew.add(living);
				// The ball gunner is drawn as part of the turret, so hide the full-size player model.
				if (spec == PlaneSpec.B17 && getPassengers().indexOf(e) == 1) {
					living.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, 10, 0, false, false));
				}
			}
		}
	}

	public void damage(ServerLevel level, float amount, Entity attacker) {
		if (isRemoved() || amount <= 0) return;
		float health = health() - amount * (1 - 0.18f * armor());
		entityData.set(HEALTH, health);
		play("hit", 1.2f);
		if (health > 0) return;
		List<Entity> riders = new ArrayList<>(getPassengers());
		ejectPassengers();
		for (Entity e : riders) {
			if (e instanceof LivingEntity living) living.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 600));
		}
		double x = getX(), y = getY() + 1, z = getZ();
		spawnAtLocation(level, new ItemStack(Items.IRON_INGOT, spec.bomber() ? 8 : 4));
		discard();
		level.explode(this, x, y, z, spec.bomber() ? 5 : 3, Level.ExplosionInteraction.TNT);
	}

	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
		Entity attacker = source.getEntity();
		if (attacker != null && (attacker == this || attacker.getVehicle() == this)) return false;
		if (attacker instanceof Player player && player.hasInfiniteMaterials() && source.getDirectEntity() == player) {
			discard();
			return true;
		}
		damage(level, amount, attacker);
		return true;
	}

	@Override
	public InteractionResult interact(Player player, InteractionHand hand, Vec3 location) {
		if (level().isClientSide()) return InteractionResult.SUCCESS;
		ItemStack held = player.getItemInHand(hand);
		if (held.is(WarPlanes.ARMOR_PLATE)) {
			if (armor() >= MAX_ARMOR) return say(player, "Armor is already at maximum");
			held.consume(1, player);
			entityData.set(ARMOR, armor() + 1);
			return say(player, "Armor " + armor() + "/" + MAX_ARMOR + ": tougher, slower, turns wider");
		}
		if (held.is(Items.IRON_INGOT)) {
			if (health() >= spec.health) return say(player, "No repairs needed");
			held.consume(1, player);
			entityData.set(HEALTH, Math.min(spec.health, health() + spec.health * 0.15f));
			return say(player, "Repaired: " + Math.round(health()) + "/" + spec.health);
		}
		if (held.is(Items.COAL) || held.is(Items.CHARCOAL)) {
			held.consume(1, player);
			entityData.set(FUEL, Math.min(MAX_FUEL, fuel() + MAX_FUEL / 4));
			return say(player, "Fuel " + Math.round(fuel() / MAX_FUEL * 100) + "%");
		}
		if (held.is(Items.GUNPOWDER)) {
			held.consume(1, player);
			entityData.set(AMMO, spec.ammo());
			entityData.set(ROCKETS, spec.bomber() ? 0 : spec.rockets);
			entityData.set(BOMBS, spec.bombs);
			return say(player, "Rearmed");
		}
		if (player.isShiftKeyDown()) {
			if (armor() == 0) return say(player, "No armor fitted");
			entityData.set(ARMOR, armor() - 1);
			spawnAtLocation((ServerLevel) level(), new ItemStack(WarPlanes.ARMOR_PLATE));
			return say(player, "Removed one armor plate");
		}
		return player.startRiding(this) ? InteractionResult.SUCCESS : InteractionResult.PASS;
	}

	private InteractionResult say(Player player, String text) {
		player.sendOverlayMessage(Component.literal(text));
		return InteractionResult.SUCCESS;
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput out) {
		out.putFloat("Health", health()); out.putFloat("Fuel", fuel()); out.putInt("Armor", armor()); out.putInt("Ammo", ammo());
		out.putInt("Rockets", rockets()); out.putInt("Bombs", bombs()); out.putBoolean("Gear", gearDown());
	}

	@Override
	protected void readAdditionalSaveData(ValueInput in) {
		entityData.set(HEALTH, in.getFloatOr("Health", spec.health));
		entityData.set(FUEL, in.getFloatOr("Fuel", MAX_FUEL));
		entityData.set(ARMOR, in.getIntOr("Armor", 0));
		entityData.set(AMMO, in.getIntOr("Ammo", spec.ammo()));
		entityData.set(ROCKETS, in.getIntOr("Rockets", 0));
		entityData.set(BOMBS, in.getIntOr("Bombs", 0));
		entityData.set(GEAR, in.getBooleanOr("Gear", true));
	}
}
