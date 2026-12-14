package shrinkbeyond.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.function.Function;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.resources.Identifier;
import shrinkbeyond.microbe.Microbe;
import shrinkbeyond.microbe.Phage;

public class MicrobeRenderer<T extends Microbe> extends MobRenderer<T, MicrobeRenderer.State, MicrobeRenderer.Model> {
	private final Identifier texture;

	interface Animation {
		void move(ModelPart root, float age, float movement);
	}

	static class State extends LivingEntityRenderState {
		/** Whether it looks up and down with all of its body. */
		private boolean tilts;
		/** How much that is, which is not what the game turns its head by. */
		private float tilt;
	}

	MicrobeRenderer(EntityRendererProvider.Context context, ModelPart root, Identifier texture, Function<Identifier, RenderType> look, Animation animation) {
		super(context, new Model(root, look, animation), 0.0F);
		this.texture = texture;
	}

	@Override
	public Identifier getTextureLocation(State state) {
		return this.texture;
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	public void extractRenderState(T microbe, State state, float partialTick) {
		super.extractRenderState(microbe, state, partialTick);
		state.tilts = !(microbe instanceof Phage);
		state.tilt = microbe.getXRot(partialTick);
	}

	@Override
	protected void setupRotations(State state, PoseStack pose, float yaw, float scale) {
		float middle = state.boundingBoxHeight / 2.0F / scale;
		pose.translate(0.0F, middle, 0.0F);
		super.setupRotations(state, pose, yaw, scale);
		if (state.tilts) {
			pose.rotateDegrees(Axis.XP, -state.tilt);
		}
		// The game moves every model up by this much afterwards, so that its feet are on the ground.
		pose.translate(0.0F, -1.501F, 0.0F);
	}

	static class Model extends EntityModel<State> {
		private final Animation animation;

		private Model(ModelPart root, Function<Identifier, RenderType> look, Animation animation) {
			super(root, look);
			this.animation = animation;
		}

		@Override
		public void setupAnim(State state) {
			super.setupAnim(state);
			this.animation.move(this.root(), state.ageInTicks, state.walkAnimationSpeed);
		}
	}
}
