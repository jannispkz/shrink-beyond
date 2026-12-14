package shrinkbeyond.client;

import net.minecraft.client.model.HierarchicalModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import shrinkbeyond.ShrinkBeyond;
import shrinkbeyond.car.ToyCar;
import shrinkbeyond.car.ToyCars;

public class ToyCarRenderer extends MobRenderer<ToyCar, ToyCarRenderer.Model> {
	private static final ModelLayerLocation LAYER = new ModelLayerLocation(ShrinkBeyond.id("toy_car"), "main");
	private static final ResourceLocation TEXTURE = ShrinkBeyond.id("textures/entity/toy_car.png");
	private static final float[][] WHEELS = {{-9.5F, -16.0F}, {9.5F, -16.0F}, {-9.5F, 15.0F}, {9.5F, 15.0F}};

	private ToyCarRenderer(EntityRendererProvider.Context context) {
		super(context, new Model(context.bakeLayer(LAYER)), 0.75F);
	}

	public static void register(IEventBus modBus) {
		modBus.addListener((EntityRenderersEvent.RegisterLayerDefinitions event) -> event.registerLayerDefinition(LAYER, ToyCarRenderer::shape));
		modBus.addListener((EntityRenderersEvent.RegisterRenderers event) -> event.registerEntityRenderer(ToyCars.TYPE.get(), ToyCarRenderer::new));
	}

	@Override
	public ResourceLocation getTextureLocation(ToyCar car) {
		return TEXTURE;
	}

	/** Open at the top, so you can see who drives. The ground is at 24 and the car looks towards negative z. */
	private static LayerDefinition shape() {
		MeshDefinition mesh = new MeshDefinition();
		PartDefinition root = mesh.getRoot();
		root.addOrReplaceChild("body", CubeListBuilder.create()
			.texOffs(0, 0).addBox(-9.0F, 15.0F, -24.0F, 18.0F, 5.0F, 48.0F)
			.texOffs(134, 0).addBox(-9.0F, 9.0F, -24.0F, 18.0F, 6.0F, 14.0F)
			.texOffs(134, 22).addBox(-9.0F, 8.0F, -9.0F, 2.0F, 7.0F, 28.0F)
			.texOffs(134, 22).addBox(7.0F, 8.0F, -9.0F, 2.0F, 7.0F, 28.0F)
			.texOffs(200, 0).addBox(-9.0F, 8.0F, 19.0F, 18.0F, 7.0F, 5.0F), PartPose.ZERO);
		root.addOrReplaceChild("window", CubeListBuilder.create()
			.texOffs(0, 56).addBox(-9.0F, 1.0F, -11.0F, 18.0F, 1.0F, 1.0F)
			.texOffs(0, 60).addBox(-9.0F, 2.0F, -11.0F, 1.0F, 7.0F, 1.0F)
			.texOffs(0, 60).addBox(8.0F, 2.0F, -11.0F, 1.0F, 7.0F, 1.0F)
			.texOffs(0, 60).addBox(-8.0F, 0.0F, 17.5F, 1.0F, 8.0F, 1.0F)
			.texOffs(0, 60).addBox(7.0F, 0.0F, 17.5F, 1.0F, 8.0F, 1.0F)
			.texOffs(0, 56).addBox(-8.0F, -1.0F, 17.5F, 16.0F, 1.0F, 1.0F), PartPose.ZERO);
		root.addOrReplaceChild("details", CubeListBuilder.create()
			.texOffs(10, 60).addBox(-8.0F, 10.0F, -24.5F, 4.0F, 4.0F, 1.0F)
			.texOffs(10, 60).addBox(4.0F, 10.0F, -24.5F, 4.0F, 4.0F, 1.0F)
			.texOffs(24, 60).addBox(-3.0F, 10.0F, -24.4F, 6.0F, 4.0F, 1.0F)
			.texOffs(42, 60).addBox(-9.5F, 16.0F, -25.5F, 19.0F, 2.0F, 2.0F)
			.texOffs(0, 72).addBox(-6.0F, 13.0F, -4.0F, 12.0F, 2.0F, 7.0F)
			.texOffs(0, 72).addBox(-6.0F, 6.0F, 3.0F, 12.0F, 9.0F, 2.0F)
			.texOffs(0, 72).addBox(-6.0F, 13.0F, 9.0F, 12.0F, 2.0F, 7.0F)
			.texOffs(0, 72).addBox(-6.0F, 6.0F, 16.0F, 12.0F, 9.0F, 2.0F)
			.texOffs(0, 88).addBox(-3.0F, 7.0F, 24.0F, 6.0F, 6.0F, 2.0F), PartPose.ZERO);
		for (int i = 0; i < WHEELS.length; i++) {
			root.addOrReplaceChild("wheel" + i, CubeListBuilder.create()
				.texOffs(0, 88).addBox(-1.5F, -4.0F, -3.0F, 3.0F, 8.0F, 6.0F)
				.texOffs(0, 88).addBox(-1.5F, -3.0F, -4.0F, 3.0F, 6.0F, 8.0F)
				.texOffs(30, 88).addBox(-1.8F, -1.5F, -1.5F, 3.6F, 3.0F, 3.0F), PartPose.offset(WHEELS[i][0], 20.0F, WHEELS[i][1]));
		}
		return LayerDefinition.create(mesh, 256, 128);
	}

	static class Model extends HierarchicalModel<ToyCar> {
		private final ModelPart root;

		private Model(ModelPart root) {
			this.root = root;
		}

		@Override
		public ModelPart root() {
			return this.root;
		}

		@Override
		public void setupAnim(ToyCar car, float driven, float speed, float age, float headYaw, float headPitch) {
			for (int i = 0; i < WHEELS.length; i++) {
				this.root.getChild("wheel" + i).xRot = driven * 2.0F;
			}
		}
	}
}
