package net.benhocker.tallman.client;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.rendertype.RenderTypes;

/**
 * A thin gentleman: long legs, long arms, frock coat and a tall top hat.
 * 58 pixels tall before scaling; the renderer scales him up to about 5.8 blocks.
 * UV layout matches tools/make_texture.py (the image is 4x the UV size for a detailed face).
 */
public class TallmanModel extends HumanoidModel<TallmanRenderState> {
	public TallmanModel(ModelPart root) {
		super(root, RenderTypes::entityTranslucent);
	}

	public static LayerDefinition createBodyLayer() {
		MeshDefinition mesh = new MeshDefinition();
		PartDefinition root = mesh.getRoot();

		PartDefinition head = root.addOrReplaceChild(
			"head", CubeListBuilder.create().texOffs(0, 0).addBox(-4.0F, -8.0F, -4.0F, 8.0F, 8.0F, 8.0F), PartPose.offset(0.0F, -16.0F, 0.0F)
		);
		head.addOrReplaceChild(
			"hat",
			CubeListBuilder.create()
				.texOffs(0, 32).addBox(-6.0F, -9.0F, -6.0F, 12.0F, 1.0F, 12.0F)
				.texOffs(48, 32).addBox(-3.5F, -18.0F, -3.5F, 7.0F, 9.0F, 7.0F)
				.texOffs(80, 32).addBox(-3.5F, -11.0F, -3.5F, 7.0F, 2.0F, 7.0F, new CubeDeformation(0.15F)),
			PartPose.ZERO
		);
		// The dropped jaw: hangs open below his chin, lower teeth pointing up.
		head.addOrReplaceChild(
			"jaw", CubeListBuilder.create().texOffs(0, 48).addBox(-3.5F, -0.5F, -4.3F, 7.0F, 5.0F, 1.0F), PartPose.ZERO
		);
		root.addOrReplaceChild(
			"body", CubeListBuilder.create().texOffs(32, 0).addBox(-4.0F, 0.0F, -2.0F, 8.0F, 16.0F, 4.0F), PartPose.offset(0.0F, -16.0F, 0.0F)
		);
		root.addOrReplaceChild(
			"right_arm", CubeListBuilder.create().texOffs(56, 0).addBox(-1.5F, -1.0F, -1.5F, 3.0F, 22.0F, 3.0F), PartPose.offset(-5.5F, -15.0F, 0.0F)
		);
		root.addOrReplaceChild(
			"left_arm", CubeListBuilder.create().texOffs(56, 0).mirror().addBox(-1.5F, -1.0F, -1.5F, 3.0F, 22.0F, 3.0F), PartPose.offset(5.5F, -15.0F, 0.0F)
		);
		root.addOrReplaceChild(
			"right_leg", CubeListBuilder.create().texOffs(68, 0).addBox(-1.5F, 0.0F, -1.5F, 3.0F, 24.0F, 3.0F), PartPose.offset(-2.0F, 0.0F, 0.0F)
		);
		root.addOrReplaceChild(
			"left_leg", CubeListBuilder.create().texOffs(68, 0).mirror().addBox(-1.5F, 0.0F, -1.5F, 3.0F, 24.0F, 3.0F), PartPose.offset(2.0F, 0.0F, 0.0F)
		);
		return LayerDefinition.create(mesh, 128, 64);
	}

	@Override
	public void setupAnim(TallmanRenderState state) {
		super.setupAnim(state);
		this.hat.visible = true;
		// Slow, stiff stride; arms hang still at his sides.
		this.rightLeg.xRot *= 0.45F;
		this.leftLeg.xRot *= 0.45F;
		this.rightArm.xRot *= 0.2F;
		this.leftArm.xRot *= 0.2F;
		this.rightArm.zRot = 0.03F;
		this.leftArm.zRot = -0.03F;
		// A slight forward lean of the head, as if he's peering at you.
		this.head.xRot += 0.15F;
	}
}
