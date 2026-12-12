package shrinkbeyond.client;

import java.util.function.Function;
import java.util.function.Supplier;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.RegistryObject;
import shrinkbeyond.ShrinkBeyond;
import shrinkbeyond.client.MicrobeRenderer.Animation;
import shrinkbeyond.microbe.Microbe;
import shrinkbeyond.microbe.Microbes;

/** What the microbes look like. All of them are built around the middle of their body and look towards negative z. */
public final class MicrobeModels {
	private static final int SHEET = 128;
	private static final int TAILS = 3;
	private static final int TAIL_LENGTH = 5;
	private static final int SPIRAL_LENGTH = 11;
	private static final float[][] BALLS = {{0, 0, 0}, {-8, 2, 2}, {7, 4, -3}, {2, -7, 3}, {-3, -5, -7}, {1, 6, 7}};
	private static final int LEGS = 6;
	/** Boxes whose sides would lie in one spot are made this much bigger than each other, or those sides flicker. */
	private static final float APART = 0.01F;
	private static final CubeDeformation REACHING_IN = new CubeDeformation(APART);

	private MicrobeModels() {
	}

	public static void register(IEventBus modBus) {
		add(modBus, Microbes.ROD, MicrobeModels::rod, RenderType::entityTranslucent, (root, age, movement) -> {
			for (int tail = 0; tail < TAILS; tail++) {
				var part = root.getChild("tail" + tail);
				for (int i = 0; i < TAIL_LENGTH; i++) {
					float wave = age * 0.35F - i * 1.1F + tail * 2.1F;
					part.xRot = Mth.sin(wave) * 0.35F;
					part.yRot = Mth.cos(wave) * 0.35F;
					part = i + 1 < TAIL_LENGTH ? part.getChild("next") : part;
				}
			}
			root.zRot = Mth.sin(age * 0.07F) * 0.15F;
		});
		add(modBus, Microbes.BALLS, MicrobeModels::balls, RenderType::entityCutoutNoCull, (root, age, movement) -> {
			for (int i = 0; i < BALLS.length; i++) {
				var ball = root.getChild("ball" + i);
				ball.xScale = ball.yScale = ball.zScale = 1.0F + Mth.sin(age * 0.11F + i * 1.7F) * 0.07F;
			}
			root.zRot = age * 0.012F;
		});
		add(modBus, Microbes.SPIRAL, MicrobeModels::spiral, RenderType::entityCutoutNoCull, (root, age, movement) -> root.zRot = age * -0.45F);
		add(modBus, Microbes.PHAGE, MicrobeModels::phage, RenderType::entityCutoutNoCull, (root, age, movement) -> {
			for (int i = 0; i < LEGS; i++) {
				root.getChild("leg" + i).xRot = Mth.sin(age * 0.15F + i * 2.0F) * 0.12F;
			}
		});
	}

	private static <T extends Microbe> void add(
		IEventBus modBus, RegistryObject<EntityType<T>> type, Supplier<LayerDefinition> model, Function<ResourceLocation, RenderType> look, Animation animation
	) {
		String name = type.getId().getPath();
		ModelLayerLocation layer = new ModelLayerLocation(type.getId(), "main");
		ResourceLocation texture = ShrinkBeyond.id("textures/entity/" + name + ".png");
		modBus.addListener((EntityRenderersEvent.RegisterLayerDefinitions event) -> event.registerLayerDefinition(layer, model));
		modBus.addListener((EntityRenderersEvent.RegisterRenderers event) ->
			event.registerEntityRenderer(type.get(), context -> new MicrobeRenderer<>(context, context.bakeLayer(layer), texture, look, animation))
		);
	}

	private static LayerDefinition rod() {
		MeshDefinition mesh = new MeshDefinition();
		PartDefinition root = mesh.getRoot();
		root.addOrReplaceChild("inside", CubeListBuilder.create()
			.texOffs(0, 70).addBox(-3.0F, -2.0F, -9.0F, 6.0F, 4.0F, 18.0F)
			.texOffs(64, 70).addBox(2.0F, 2.0F, 4.0F, 3.0F, 3.0F, 3.0F)
			.texOffs(64, 70).addBox(-5.0F, -4.0F, -7.0F, 3.0F, 3.0F, 3.0F), PartPose.ZERO);
		CubeListBuilder skin = CubeListBuilder.create()
			.texOffs(0, 0).addBox(-8.0F, -7.0F, -14.0F, 16.0F, 14.0F, 28.0F)
			.texOffs(0, 44).addBox(-6.0F, -5.0F, -17.0F, 12.0F, 10.0F, 3.0F, REACHING_IN)
			.texOffs(0, 44).addBox(-6.0F, -5.0F, 14.0F, 12.0F, 10.0F, 3.0F, REACHING_IN);
		for (int i = 0; i < 7; i++) {
			float z = -11.0F + i * 3.7F;
			skin.texOffs(100, 0).addBox(i % 2 == 0 ? -4.0F : 3.0F, -10.0F, z, 1.0F, 3.0F, 1.0F, REACHING_IN);
			skin.texOffs(100, 0).addBox(i % 2 == 0 ? 8.0F : -10.0F, i % 3 - 2.0F, z, 2.0F, 1.0F, 1.0F, REACHING_IN);
		}
		root.addOrReplaceChild("skin", skin, PartPose.ZERO);
		root.addOrReplaceChild("eyes", CubeListBuilder.create()
			.texOffs(40, 44).addBox(-4.5F, -2.5F, -18.0F, 2.0F, 3.0F, 1.0F, new CubeDeformation(2 * APART))
			.texOffs(40, 44).addBox(2.5F, -2.5F, -18.0F, 2.0F, 3.0F, 1.0F, new CubeDeformation(2 * APART)), PartPose.ZERO);
		for (int tail = 0; tail < TAILS; tail++) {
			PartDefinition part = root;
			for (int i = 0; i < TAIL_LENGTH; i++) {
				PartPose pose = i == 0 ? PartPose.offset((tail - 1) * 3.5F, tail == 1 ? 2.0F : -2.0F, 16.5F) : PartPose.offset(0.0F, 0.0F, 5.5F);
				part = part.addOrReplaceChild(i == 0 ? "tail" + tail : "next", CubeListBuilder.create().texOffs(0, 100).addBox(-0.5F, -0.5F, 0.0F, 1.0F, 1.0F, 6.0F, new CubeDeformation(i % 2 * APART)), pose);
			}
		}
		return LayerDefinition.create(mesh, SHEET, SHEET);
	}

	private static LayerDefinition balls() {
		MeshDefinition mesh = new MeshDefinition();
		for (int i = 0; i < BALLS.length; i++) {
			float bigger = i * 4 * APART;
			CubeListBuilder ball = CubeListBuilder.create()
				.texOffs(0, 0).addBox(-4.0F, -4.0F, -4.0F, 8.0F, 8.0F, 8.0F, new CubeDeformation(bigger))
				.texOffs(0, 0).addBox(-5.0F, -3.0F, -3.0F, 10.0F, 6.0F, 6.0F, new CubeDeformation(bigger + APART))
				.texOffs(0, 0).addBox(-3.0F, -5.0F, -3.0F, 6.0F, 10.0F, 6.0F, new CubeDeformation(bigger + 2 * APART))
				.texOffs(0, 0).addBox(-3.0F, -3.0F, -5.0F, 6.0F, 6.0F, 10.0F, new CubeDeformation(bigger + 3 * APART));
			if (i == 4) {
				ball.texOffs(64, 0).addBox(-2.5F, -1.5F, -5.5F, 1.0F, 2.0F, 1.0F).texOffs(64, 0).addBox(1.5F, -1.5F, -5.5F, 1.0F, 2.0F, 1.0F);
			}
			mesh.getRoot().addOrReplaceChild("ball" + i, ball, PartPose.offset(BALLS[i][0], BALLS[i][1], BALLS[i][2]));
		}
		return LayerDefinition.create(mesh, SHEET, SHEET);
	}

	private static LayerDefinition spiral() {
		MeshDefinition mesh = new MeshDefinition();
		for (int i = 0; i < SPIRAL_LENGTH; i++) {
			float along = i - (SPIRAL_LENGTH - 1) / 2.0F;
			float size = 6.0F - Math.abs(along) * 0.55F;
			float angle = i * 0.95F;
			mesh.getRoot().addOrReplaceChild("part" + i, CubeListBuilder.create().texOffs(0, i % 2 * 20).addBox(-size / 2.0F, -size / 2.0F, -2.5F, size, size, 5.0F),
				PartPose.offsetAndRotation(Mth.cos(angle) * 4.0F, Mth.sin(angle) * 4.0F, along * 3.6F, 0.0F, 0.0F, angle));
		}
		return LayerDefinition.create(mesh, SHEET, SHEET);
	}

	private static LayerDefinition phage() {
		MeshDefinition mesh = new MeshDefinition();
		PartDefinition root = mesh.getRoot();
		for (int turn = 0; turn < 2; turn++) {
			root.addOrReplaceChild("head" + turn, CubeListBuilder.create()
				.texOffs(0, 0).addBox(-5.0F, -13.0F, -5.0F, 10.0F, 8.0F, 10.0F, new CubeDeformation(turn * APART))
				.texOffs(0, 24).addBox(-3.5F, -16.0F, -3.5F, 7.0F, 14.0F, 7.0F, new CubeDeformation(turn * APART)), PartPose.rotation(0.0F, turn * Mth.PI / 4.0F, 0.0F));
		}
		root.addOrReplaceChild("tail", CubeListBuilder.create()
			.texOffs(40, 0).addBox(-3.0F, -2.0F, -3.0F, 6.0F, 1.0F, 6.0F)
			.texOffs(64, 24).addBox(-2.0F, -1.0F, -2.0F, 4.0F, 10.0F, 4.0F)
			.texOffs(64, 0).addBox(-4.0F, 9.0F, -4.0F, 8.0F, 2.0F, 8.0F)
			.texOffs(40, 24).addBox(-0.5F, 11.0F, -0.5F, 1.0F, 4.0F, 1.0F), PartPose.ZERO);
		for (int i = 0; i < LEGS; i++) {
			PartDefinition leg = root.addOrReplaceChild("leg" + i, CubeListBuilder.create(), PartPose.offsetAndRotation(0.0F, 10.0F, 0.0F, 0.0F, i * Mth.TWO_PI / LEGS, 0.0F));
			limb(leg, "upper", 0.0F, -3.5F, -7.0F, -10.0F);
			limb(leg, "lower", -7.0F, -10.0F, 6.0F, -14.0F);
		}
		return LayerDefinition.create(mesh, SHEET, SHEET);
	}

	private static void limb(PartDefinition leg, String name, float fromY, float fromZ, float toY, float toZ) {
		float length = Mth.sqrt(Mth.square(toY - fromY) + Mth.square(toZ - fromZ));
		leg.addOrReplaceChild(name, CubeListBuilder.create().texOffs(0, 50).addBox(-0.5F, -0.5F, -length, 1.0F, 1.0F, length),
			PartPose.offsetAndRotation(0.0F, fromY, fromZ, (float) Mth.atan2(toY - fromY, fromZ - toZ), 0.0F, 0.0F));
	}
}
