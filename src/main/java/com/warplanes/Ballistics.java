package com.warplanes;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Bullets are simulated as data rather than entities, which keeps frame rates up on modest hardware. */
public final class Ballistics {
	private static final class Bullet {
		Vec3 pos, velocity; float damage; boolean cannon; PlaneEntity owner; Entity shooter; int age;
	}

	private static final Map<ServerLevel, List<Bullet>> BULLETS = new WeakHashMap<>();

	public static void fire(ServerLevel level, Vec3 pos, Vec3 velocity, float damage, boolean cannon, PlaneEntity owner, Entity shooter) {
		Bullet b = new Bullet();
		b.pos = pos; b.velocity = velocity; b.damage = damage; b.cannon = cannon; b.owner = owner; b.shooter = shooter;
		List<Bullet> list = BULLETS.computeIfAbsent(level, l -> new ArrayList<>());
		if (list.size() < 1500) list.add(b);
	}

	public static void tick(ServerLevel level) {
		List<Bullet> list = BULLETS.get(level);
		if (list == null) return;
		Iterator<Bullet> it = list.iterator();
		while (it.hasNext()) {
			Bullet b = it.next();
			Vec3 next = b.pos.add(b.velocity);
			if (++b.age > 25 || !level.isLoaded(net.minecraft.core.BlockPos.containing(next))) { it.remove(); continue; }
			HitResult block = level.clip(new ClipContext(b.pos, next, ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, b.owner));
			Vec3 end = block.getType() == HitResult.Type.MISS ? next : block.getLocation();
			Entity hit = null;
			Vec3 point = null;
			for (Entity e : level.getEntities(b.owner, new AABB(b.pos, end).inflate(12),
					e -> e.isAlive() && e.isPickable() && !(e.getVehicle() instanceof PlaneEntity))) {
				Vec3 p = e instanceof PlaneEntity plane ? plane.hitTest(b.pos, end).orElse(null)
						: e.getBoundingBox().inflate(0.2).clip(b.pos, end).orElse(null);
				if (p != null && (point == null || p.distanceToSqr(b.pos) < point.distanceToSqr(b.pos))) { hit = e; point = p; }
			}
			if (hit != null) {
				DamageSource source = b.shooter instanceof Player player ? level.damageSources().playerAttack(player) : level.damageSources().generic();
				if (hit instanceof PlaneEntity plane) plane.damage(level, b.damage, b.shooter);
				else if (hit instanceof LivingEntity) hit.hurtServer(level, source, b.damage);
				end = point;
			}
			if (hit != null || block.getType() != HitResult.Type.MISS) {
				level.sendParticles(b.cannon ? ParticleTypes.EXPLOSION : ParticleTypes.CRIT, end.x, end.y, end.z, b.cannon ? 1 : 4, 0.1, 0.1, 0.1, 0.05);
				it.remove();
				continue;
			}
			if (b.age > 1) level.sendParticles(ParticleTypes.FLAME, next.x, next.y, next.z, 1, 0, 0, 0, 0);
			b.pos = next;
			b.velocity = b.velocity.add(0, -0.015, 0);
		}
	}
}
