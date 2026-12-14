package shrinkbeyond.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuSampler;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.BiConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.pipeline.RenderPipelines;
import net.minecraft.client.renderer.pipeline.variant.EntityRenderPipelineVariant;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureHandle;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.network.chat.Component;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.PlayerModelType;
import net.minecraft.world.entity.player.PlayerSkin;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Team;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import org.jetbrains.annotations.Nullable;
import shrinkbeyond.net.Network;
import shrinkbeyond.size.TinyNameTag;

/**
 * The biggest giants as everyone sees them where the game itself does not show them: walking far away, taller than the
 * clouds, and going up into the sky for a while after they jumped off the world.
 */
public final class Titans {
	/** The model of a player is this much smaller than what they bump into. */
	private static final float MODEL = 0.9375F;
	private static final int LEAVING_TICKS = 140;
	/** How many ticks pass between two messages about where a giant is. */
	private static final float BETWEEN = 2.0F;

	private static final int MEMORY = 1 << 16;

	private static final Map<UUID, Titan> TITANS = new HashMap<>();
	@Nullable
	private static PlayerModel wide;
	@Nullable
	private static PlayerModel slim;
	@Nullable
	private static ByteBufferBuilder memory;

	private static final class Titan {
		private Vec3 from;
		private Vec3 spot;
		private float fromYaw;
		private float yaw;
		private float scale;
		private long heardAt;
		/** When they took off, or 0 while they are on the ground. */
		private long jumpedAt;
		/** How far the legs have swung, and how hard they are swinging. */
		private float walked;
		private float pace;
		private float fromWalked;
		private float fromPace;

		private Titan(Network.Titan first, long now) {
			this.from = this.spot = new Vec3(first.x(), first.y(), first.z());
			this.fromYaw = this.yaw = first.yaw();
			this.scale = first.scale();
			this.heardAt = now;
		}

		private void walkTo(Network.Titan next, long now) {
			this.from = this.spot;
			this.fromYaw = this.yaw;
			this.fromWalked = this.walked;
			this.fromPace = this.pace;
			this.spot = new Vec3(next.x(), next.y(), next.z());
			this.yaw = next.yaw();
			this.scale = next.scale();
			this.heardAt = now;
			// The same long, slow steps the game gives giants up close.
			float speed = Math.min(1.0F, (float) (this.spot.subtract(this.from).horizontalDistance() / BETWEEN / this.scale * 4.0 * Math.sqrt(this.scale)));
			this.pace += (speed - this.pace) * 0.4F;
			this.walked += this.pace * BETWEEN / (float) Math.sqrt(this.scale);
		}
	}

	private Titans() {
	}

	static void register() {
		ClientPlayerNetworkEvent.LoggingOut.BUS.addListener(event -> TITANS.clear());
	}

	public static void update(Network.Titan titan) {
		Minecraft client = Minecraft.getInstance();
		if (titan.state() == Network.Titan.GONE || client.level == null) {
			TITANS.remove(titan.id());
			return;
		}
		long now = client.level.getGameTime();
		Titan known = TITANS.get(titan.id());
		if (known == null || known.jumpedAt != 0) {
			known = new Titan(titan, now);
			TITANS.put(titan.id(), known);
		} else {
			known.walkTo(titan, now);
		}
		if (titan.state() == Network.Titan.JUMPED) {
			known.jumpedAt = now;
		}
	}

	/** Goes through all of them that the game does not show itself. */
	private static void forEach(BiConsumer<UUID, Titan> what) {
		Minecraft client = Minecraft.getInstance();
		if (TITANS.isEmpty() || client.level == null || client.getConnection() == null || client.level.dimension() != Level.OVERWORLD) {
			return;
		}
		long now = client.level.getGameTime();
		TITANS.values().removeIf(titan -> titan.jumpedAt != 0 && now - titan.jumpedAt > LEAVING_TICKS);
		TITANS.forEach((id, titan) -> {
			// Nobody sees themselves that way, and whoever is close enough is shown by the game.
			if ((client.player == null || !id.equals(client.player.getUUID())) && (titan.jumpedAt != 0 || client.level.getPlayerByUUID(id) == null)) {
				what.accept(id, titan);
			}
		});
	}

	/** How far between the last two spots they were heard from they are now. */
	private static float along(Titan titan, float partialTick) {
		return Math.clamp((Minecraft.getInstance().level.getGameTime() - titan.heardAt + partialTick) / BETWEEN, 0.0F, 1.0F);
	}

	/** Called before anything is drawn. */
	static void load() {
		forEach((id, titan) -> Brush.load(skin(id).body().texturePath()));
	}

	private static PlayerSkin skin(UUID id) {
		PlayerInfo info = Minecraft.getInstance().getConnection().getPlayerInfo(id);
		return info == null ? DefaultPlayerSkin.get(id) : info.getSkin();
	}

	/** Called while the game draws everything solid. */
	public static void draw(RenderPass pass) {
		CameraRenderState camera = Skies.state();
		forEach((id, titan) -> draw(pass, id, titan, camera.pos, camera.cameraEntityPartialTicks));
	}

	private static void draw(RenderPass pass, UUID id, Titan titan, Vec3 camera, float partialTick) {
		Minecraft client = Minecraft.getInstance();
		double since = titan.jumpedAt == 0 ? 0.0 : Math.max(0.0, client.level.getGameTime() - titan.jumpedAt + partialTick);
		float along = along(titan, partialTick);
		Vec3 spot = titan.from.lerp(titan.spot, along);
		float size = titan.scale * MODEL;
		PlayerSkin skin = skin(id);
		AvatarRenderState state = new AvatarRenderState();
		state.walkAnimationPos = Mth.lerp(along, titan.fromWalked, titan.walked);
		state.walkAnimationSpeed = titan.jumpedAt == 0 ? Mth.lerp(along, titan.fromPace, titan.pace) : 0.0F;
		PlayerModel model = model(skin.model());
		model.setupAnim(state);

		PoseStack stack = new PoseStack();
		stack.translate(spot.x - camera.x, spot.y - camera.y + 0.04 * since * since, spot.z - camera.z);
		stack.rotateDegrees(Axis.YP, 180.0F - Mth.rotLerp(along, titan.fromYaw, titan.yaw));
		stack.scale(-size, -size, size);
		stack.translate(0.0F, -1.501F, 0.0F);
		if (memory == null) {
			memory = new ByteBufferBuilder(MEMORY);
		}
		BufferBuilder builder = new BufferBuilder(memory, PrimitiveTopology.QUADS, DefaultVertexFormat.ENTITY);
		model.renderToBuffer(stack, builder, LightCoordsUtil.pack(0, 15), OverlayTexture.NO_OVERLAY, -1);
		TextureHandle looks = client.getTextureManager().getTexture(skin.body().texturePath());
		GpuSampler smooth = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);
		try (MeshData mesh = builder.buildOrThrow()) {
			pass.setPipeline(RenderSystem.getCompiledPipeline(
				RenderPipelines.entity(new RenderPipelines.EntityParameters(EntityRenderPipelineVariant.CUTOUT, null)), pass.activeSubpass()
			));
			pass.setUniform("DynamicTransforms", RenderSystem.getDynamicUniforms().writeTransform(RenderSystem.getModelViewMatrixCopy()));
			// Like a mountain on a clear day, they can be seen from far away.
			pass.setUniform("Fog", Puppets.noFog());
			pass.setUniform("Sampler0", looks.textureView(), looks.sampler());
			pass.setUniform("Sampler1", client.gameRenderer.overlayTexture().getTextureView(), smooth);
			pass.setUniform("Sampler2", client.gameRenderer.lightmap(), smooth);
			Brush.put(pass, mesh);
		}
		RenderSystem.bindDefaultUniforms(pass);
	}

	/** Called when the world is drawn, because a name is see-through and belongs on top. */
	public static void drawNames() {
		Minecraft client = Minecraft.getInstance();
		CameraRenderState camera = Skies.state();
		if (TITANS.isEmpty() || Panorama.isPhotographing() || client.gui.hud.isHidden()) {
			return;
		}
		Puppets.draw("names", client.gameRenderer.mainRenderTarget(), pass -> {
		}, camera.viewRotationMatrix, drawing -> forEach((id, titan) -> {
			PlayerInfo info = client.getConnection().getPlayerInfo(id);
			if (info != null && titan.jumpedAt == 0) {
				Vec3 spot = titan.from.lerp(titan.spot, along(titan, camera.cameraEntityPartialTicks));
				name(info, spot.subtract(camera.pos), titan.scale, camera, drawing);
			}
		}));
	}

	/** Their name over their head, the same as the game shows it when they are close enough. */
	private static void name(PlayerInfo info, Vec3 feet, float scale, CameraRenderState camera, SubmitNodeCollector drawing) {
		Minecraft client = Minecraft.getInstance();
		PlayerTeam team = info.getTeam();
		if (team != null) {
			boolean ours = client.player != null && client.player.getTeam() != null && team.isAlliedTo(client.player.getTeam());
			Team.Visibility shown = team.getNameTagVisibility();
			if (shown == Team.Visibility.NEVER || shown == Team.Visibility.HIDE_FOR_OTHER_TEAMS && !ours
				|| shown == Team.Visibility.HIDE_FOR_OWN_TEAM && ours) {
				return;
			}
		}
		Component name = PlayerTeam.formatNameForTeam(team, Component.literal(info.getProfile().name()));
		double letters = NameTags.letters(scale);
		float size = (float) (0.025 * letters);
		PoseStack stack = new PoseStack();
		stack.translate(feet.x, feet.y + TinyNameTag.height(1.8 * scale, scale, letters), feet.z);
		stack.rotate(camera.orientation);
		stack.scale(size, -size, size);
		int behind = (int) (client.options.getBackgroundOpacity(0.25F) * 255.0F) << 24;
		drawing.submitText(
			stack, -client.font.width(name) / 2.0F, 0.0F, name.getVisualOrderText(), false, Font.DisplayMode.NORMAL, LightCoordsUtil.pack(15, 15), -1, behind, 0
		);
	}

	private static PlayerModel model(PlayerModelType shape) {
		if (wide == null) {
			wide = bake(false);
			slim = bake(true);
		}
		return shape == PlayerModelType.SLIM ? slim : wide;
	}

	private static PlayerModel bake(boolean thinArms) {
		return new PlayerModel(Minecraft.getInstance().getEntityModels().bakeLayer(thinArms ? ModelLayers.PLAYER_SLIM : ModelLayers.PLAYER), thinArms);
	}
}
