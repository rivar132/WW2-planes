package com.warplanes.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.phys.Vec3;

/** Small geometry helper. The texture is a 4x4 atlas of tiles. */
final class Mesh {
	static final int TOP = 0, BELLY = 1, DARK = 2, METAL = 3, GLASS = 4, INSIGNIA = 5, TIP = 6, INTERIOR = 7, SKIN = 8;
	private final VertexConsumer out;
	private final PoseStack.Pose pose;
	private final int light;

	Mesh(VertexConsumer out, PoseStack.Pose pose, int light) { this.out = out; this.pose = pose; this.light = light; }

	static Vec3 v(double x, double y, double z) { return new Vec3(x, y, z); }

	private void vertex(Vec3 p, float u, float v, Vec3 n) {
		out.addVertex(pose, (float) p.x, (float) p.y, (float) p.z).setColor(0xFFFFFFFF).setUv(u, v)
				.setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, (float) n.x, (float) n.y, (float) n.z);
	}

	/** Corners in order: top-left, top-right, bottom-right, bottom-left of the texture region. */
	void quadUv(Vec3 a, Vec3 b, Vec3 c, Vec3 d, float u0, float v0, float u1, float v1, Vec3 inside) {
		Vec3 n = c.subtract(a).cross(d.subtract(b)).normalize();
		if (inside != null && n.dot(a.add(c).scale(0.5).subtract(inside)) < 0) n = n.scale(-1);
		vertex(a, u0, v0, n); vertex(b, u1, v0, n); vertex(c, u1, v1, n); vertex(d, u0, v1, n);
	}

	void quad(Vec3 a, Vec3 b, Vec3 c, Vec3 d, int tile, Vec3 inside) {
		float u = (tile % 4) * 0.25f, v = (tile / 4) * 0.25f;
		quadUv(a, b, c, d, u + 0.004f, v + 0.004f, u + 0.246f, v + 0.246f, inside);
	}

	/** A six-sided solid: four top corners and four bottom corners in matching order. */
	void hexa(Vec3[] t, Vec3[] b, int top, int bottom) {
		Vec3 mid = Vec3.ZERO;
		for (int i = 0; i < 4; i++) mid = mid.add(t[i]).add(b[i]);
		mid = mid.scale(0.125);
		quad(t[0], t[1], t[2], t[3], top, mid);
		quad(b[0], b[1], b[2], b[3], bottom, mid);
		for (int i = 0; i < 4; i++) quad(t[i], t[(i + 1) % 4], b[(i + 1) % 4], b[i], top, mid);
	}

	void box(double x, double y, double z, double sx, double sy, double sz, int tile) {
		double a = sx / 2, b = sy / 2, c = sz / 2;
		hexa(new Vec3[] {v(x - a, y + b, z - c), v(x + a, y + b, z - c), v(x + a, y + b, z + c), v(x - a, y + b, z + c)},
				new Vec3[] {v(x - a, y - b, z - c), v(x + a, y - b, z - c), v(x + a, y - b, z + c), v(x - a, y - b, z + c)}, tile, tile);
	}

	/** Joins two twelve-sided rings; used for fuselages, engines and wheels. */
	void tube(double x, double y0, double z0, double r0, double y1, double z1, double r1, int top, int bottom) {
		for (int i = 0; i < 12; i++) {
			double a = Math.PI * 2 * i / 12, b = Math.PI * 2 * (i + 1) / 12;
			int tile = Math.sin((a + b) / 2) > -0.3 ? top : bottom;
			quad(v(x + Math.cos(a) * r0, y0 + Math.sin(a) * r0, z0), v(x + Math.cos(b) * r0, y0 + Math.sin(b) * r0, z0),
					v(x + Math.cos(b) * r1, y1 + Math.sin(b) * r1, z1), v(x + Math.cos(a) * r1, y1 + Math.sin(a) * r1, z1),
					tile, v(x, (y0 + y1) / 2, (z0 + z1) / 2));
		}
	}
}
