package shrinkbeyond.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.commands.RenderPass;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.world.level.material.FogType;
import org.joml.Matrix4fStack;
import shrinkbeyond.depth.Depth;
import shrinkbeyond.giant.Orbit;

/** What is up there in worlds of our own, and what lies over the sky of the game's. */
public final class Skies {
	private static boolean game;

	private Skies() {
	}

	/** Called before the game draws the world. */
	public static void beginWorld(Camera camera) {
		Brush.prepare();
		OrbitView.load();
		LittleRainView.load();
		Titans.load();
		PixelShader.begin(camera, partialTick());
	}

	/** Called when the game has drawn the world, and before the hand. */
	public static void endWorld(Camera camera) {
		Matrix4fStack view = RenderSystem.getModelViewStack();
		view.pushMatrix();
		view.mul(state().viewRotationMatrix);
		try {
			Brush.onto("world", Minecraft.getInstance().gameRenderer.mainRenderTarget(), () -> {
				DepthEffects.drawGlow(camera, partialTick());
				OrbitView.draw(camera, partialTick());
				Homeward.draw(camera, partialTick());
			});
		} finally {
			view.popMatrix();
		}
		Titans.drawNames();
		Panorama.develop();
		PixelShader.end();
	}

	private static Camera camera() {
		return Minecraft.getInstance().gameRenderer.mainCamera();
	}

	private static float partialTick() {
		return state().cameraEntityPartialTicks;
	}

	static CameraRenderState state() {
		return Minecraft.getInstance().gameRenderer.gameRenderState().levelRenderState.cameraRenderState;
	}

	/**
	 * Whether there is a sky to draw at all, even where the game would have none.
	 *
	 * @param game whether the game would draw one
	 */
	public static boolean isNeeded(boolean game) {
		Skies.game = game;
		return game || TravelView.before() != null || isOurs();
	}

	private static boolean isOurs() {
		Minecraft client = Minecraft.getInstance();
		// Deep in lava or snow, or blind, there is no sky for anyone.
		FogType fog = state().fogType;
		return client.level != null && (Orbit.isIn(client.level) || Depth.of(client.level) != null)
			&& fog != FogType.LAVA && fog != FogType.POWDER_SNOW && !state().entityRenderState.doesMobEffectBlockSky;
	}

	/** Called before the picture that the sky goes into is opened. */
	public static void prepare() {
		Brush.prepare();
		Minecraft client = Minecraft.getInstance();
		if (client.level != null && Orbit.isIn(client.level)) {
			BlackHoleView.prepareSky(camera(), partialTick());
		}
	}

	/** Draws the sky of one of our own worlds. Returns false where the game has to draw its own. */
	public static boolean draw(RenderPass pass) {
		Minecraft client = Minecraft.getInstance();
		if (!isOurs()) {
			return !game;
		}
		Depth depth = Depth.of(client.level);
		Brush.into(pass, () -> {
			if (depth == null) {
				OrbitView.drawSky();
			} else if (depth == Depth.GAP && OldPlace.isKnown()) {
				OldPlace.pictures().draw((float) (1.0 - DepthEffects.gapDepth(camera(), 10.0, 110.0)), 1.0F);
			} else if (depth == Depth.ATOMS) {
				BlurrySky.draw(client.level.getGameTime() % 100000 + partialTick());
			}
		});
		return true;
	}

	/** Called when the sky is done, whoever drew it. */
	public static void drawOver(RenderPass pass) {
		Brush.into(pass, () -> {
			OrbitView.drawSpace(camera());
			TravelView.drawSky();
		});
	}
}
