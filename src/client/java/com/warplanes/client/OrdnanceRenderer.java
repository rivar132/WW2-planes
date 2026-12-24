package com.warplanes.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.warplanes.OrdnanceEntity;
import com.warplanes.WarPlanes;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;

public class OrdnanceRenderer extends EntityRenderer<OrdnanceEntity, OrdnanceRenderState> {
	public OrdnanceRenderer(EntityRendererProvider.Context context) { super(context); }

	@Override
	public OrdnanceRenderState createRenderState() { return new OrdnanceRenderState(); }

	@Override
	public void extractRenderState(OrdnanceEntity e, OrdnanceRenderState s, float t) {
		super.extractRenderState(e, s, t);
		s.yaw = e.getYRot(t);
		s.pitch = e.getXRot(t);
		s.bomb = e.kind() == OrdnanceEntity.BOMB;
	}

	@Override
	public void submit(OrdnanceRenderState s, PoseStack pose, SubmitNodeCollector nodes, CameraRenderState camera) {
		pose.pushPose();
		pose.mulPose(Axis.YP.rotationDegrees(-s.yaw));
		pose.mulPose(Axis.XP.rotationDegrees(s.pitch));
		int light = s.lightCoords;
		nodes.submitCustomGeometry(pose, RenderTypes.entityCutout(WarPlanes.id("textures/entity/p51d.png")), (at, buffer) -> {
			Mesh m = new Mesh(buffer, at, light);
			double r = s.bomb ? 0.26 : 0.09, len = s.bomb ? 0.6 : 0.8;
			m.tube(0, 0.2, len, 0.02, 0.2, len * 0.55, r, Mesh.DARK, Mesh.DARK);
			m.tube(0, 0.2, len * 0.55, r, 0.2, -len * 0.6, r, s.bomb ? Mesh.TOP : Mesh.METAL, s.bomb ? Mesh.TOP : Mesh.METAL);
			m.box(0, 0.2, -len * 0.8, r * 3.4, 0.02, len * 0.4, Mesh.METAL);
			m.box(0, 0.2, -len * 0.8, 0.02, r * 3.4, len * 0.4, Mesh.METAL);
		});
		pose.popPose();
		super.submit(s, pose, nodes, camera);
	}
}
