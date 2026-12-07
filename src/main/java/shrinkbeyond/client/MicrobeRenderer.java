package shrinkbeyond.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.function.Function;
import net.minecraft.client.model.HierarchicalModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import shrinkbeyond.microbe.Microbe;
import shrinkbeyond.microbe.Phage;

public class MicrobeRenderer<T extends Microbe> extends MobRenderer<T, MicrobeRenderer.Model<T>> {
	private final ResourceLocation texture;

	interface Animation {
		void move(ModelPart root, float age, float movement);
	}

	MicrobeRenderer(EntityRendererProvider.Context context, ModelPart root, ResourceLocation texture, Function<ResourceLocation, RenderType> look, Animation animation) {
		super(context, new Model<>(root, look, animation), 0.0F);
		this.texture = texture;
	}

	@Override
	public ResourceLocation getTextureLocation(T microbe) {
		return this.texture;
	}

	@Override
	protected void setupRotations(T microbe, PoseStack pose, float age, float yaw, float partialTick, float scale) {
		float middle = microbe.getBbHeight() / 2.0F / scale;
		pose.translate(0.0F, middle, 0.0F);
		super.setupRotations(microbe, pose, age, yaw, partialTick, scale);
		if (!(microbe instanceof Phage)) {
			pose.mulPose(Axis.XP.rotationDegrees(-Mth.lerp(partialTick, microbe.xRotO, microbe.getXRot())));
		}
		// The game moves every model up by this much afterwards, so that its feet are on the ground.
		pose.translate(0.0F, -1.501F, 0.0F);
	}

	static class Model<T extends Microbe> extends HierarchicalModel<T> {
		private final ModelPart root;
		private final Animation animation;

		private Model(ModelPart root, Function<ResourceLocation, RenderType> look, Animation animation) {
			super(look);
			this.root = root;
			this.animation = animation;
		}

		@Override
		public ModelPart root() {
			return this.root;
		}

		@Override
		public void setupAnim(T microbe, float swing, float movement, float age, float headYaw, float headPitch) {
			this.animation.move(this.root, age, movement);
		}
	}
}
