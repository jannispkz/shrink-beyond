package shrinkbeyond.client;

import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.commands.CommandEncoder;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.device.GpuDevice;
import com.mojang.renderpearl.api.pipeline.BindGroupLayout;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.CompareOp;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuSampler;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.RenderPassLayouts;
import net.minecraft.client.renderer.texture.TextureHandle;
import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.lwjgl.system.MemoryStack;
import shrinkbeyond.ShrinkBeyond;

/**
 * Draws shapes of our own: into whatever picture the game has open right now, or into one of ours. Everything is made
 * of squares with four corners, and where they are counts from the camera.
 */
final class Brush {
	/** How a colour mixes with what is behind it. */
	enum Mix {
		/** Not at all. */
		COVER(null, ColorTargetState.WRITE_ALL),
		/** What is behind shows as much as the colour is see-through. */
		GLASS(BlendFunction.TRANSLUCENT, ColorTargetState.WRITE_ALL),
		/** The same, but the picture stays as see-through as it was. */
		FADE(BlendFunction.TRANSLUCENT, ColorTargetState.WRITE_COLOR),
		/** Adds its light to what is behind, less the more see-through it is. */
		LIGHT(BlendFunction.LIGHTNING, ColorTargetState.WRITE_COLOR),
		/** Only changes how see-through the picture is. */
		SOLIDNESS(null, ColorTargetState.WRITE_ALPHA);

		private final ColorTargetState state;

		Mix(@Nullable BlendFunction function, int channels) {
			this.state = new ColorTargetState(Optional.ofNullable(function), channels);
		}
	}

	/** What else in the world hides it. */
	enum Place {
		/** Nothing does. */
		FRONT,
		/** Everything that is closer does, and it hides nothing itself. */
		BEHIND,
		/** The same, and it hides what is further away. */
		SOLID
	}

	private record Style(VertexFormat corners, Mix mix, Place place) {
	}

	private static final Map<Style, RenderPipeline> PIPELINES = new HashMap<>();
	private static final Matrix4f SAME = new Matrix4f();
	/** More than any shape of ours has corners, because this cannot grow while something is being drawn. */
	private static final int CORNERS = 120000;
	@Nullable
	private static ByteBufferBuilder memory;
	@Nullable
	private static RenderPass open;
	private static Vector4f tint = new Vector4f(1.0F);
	private static boolean flat;

	private Brush() {
	}

	/** Whether there is a picture to draw into. */
	static boolean isReady() {
		return open != null;
	}

	/** Has to be called before the game opens the picture that {@link #into} is used with. */
	static void prepare() {
		RenderSystem.getSequentialBuffer(PrimitiveTopology.QUADS).getBuffer(CORNERS);
	}

	/** The game reads a picture from its file when it is first asked for, and cannot do that once something is being drawn. */
	static void load(Identifier... files) {
		for (Identifier file : files) {
			Minecraft.getInstance().getTextureManager().getTexture(file);
		}
	}

	/** Everything drawn meanwhile goes into this picture, which someone else has opened. */
	static void into(RenderPass pass, Runnable drawing) {
		RenderPass before = open;
		open = pass;
		try {
			RenderSystem.bindDefaultUniforms(pass);
			drawing.run();
		} finally {
			open = before;
		}
	}

	/** Opens a picture to draw into, on top of what it shows already. */
	static void onto(String name, RenderTarget target, Runnable drawing) {
		prepare();
		CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
		try (RenderPass pass = target.hasDepth()
			? encoder.createRenderPass(() -> "Shrink Beyond " + name, RenderPassLayouts.COLOR_DEPTH, target.getColorTextureView(), target.getDepthTextureView())
			: encoder.createRenderPass(() -> "Shrink Beyond " + name, RenderPassLayouts.COLOR_ONLY, target.getColorTextureView())) {
			into(pass, drawing);
		}
	}

	/** Draws only into a part of the picture. */
	static void part(int left, int bottom, int width, int height) {
		open.setViewport(left, bottom, width, height);
	}

	/** Meanwhile corners count from the middle of the picture, with its edges at 1 and -1. */
	static void flat(Runnable drawing) {
		boolean before = flat;
		flat = true;
		try {
			drawing.run();
		} finally {
			flat = before;
		}
	}

	/** Meanwhile every colour is multiplied with this one. */
	static void tinted(float red, float green, float blue, float alpha, Runnable drawing) {
		Vector4f before = tint;
		tint = new Vector4f(red, green, blue, alpha);
		try {
			drawing.run();
		} finally {
			tint = before;
		}
	}

	/** Plain colours. */
	static void draw(Mix mix, Place place, Consumer<BufferBuilder> shapes) {
		draw(new Style(DefaultVertexFormat.POSITION_COLOR, mix, place), null, null, shapes);
	}

	/** Parts of a picture. */
	static void draw(Mix mix, Place place, GpuTextureView picture, GpuSampler sampler, Consumer<BufferBuilder> shapes) {
		draw(new Style(DefaultVertexFormat.POSITION_TEX, mix, place), picture, sampler, shapes);
	}

	/** Parts of a picture, with a colour for every corner. */
	static void drawTinted(Mix mix, Place place, TextureHandle picture, Consumer<BufferBuilder> shapes) {
		draw(new Style(DefaultVertexFormat.POSITION_TEX_COLOR, mix, place), picture.textureView(), RenderSystem.getSamplerCache().getRepeat(FilterMode.NEAREST), shapes);
	}

	private static void draw(Style style, @Nullable GpuTextureView picture, @Nullable GpuSampler sampler, Consumer<BufferBuilder> shapes) {
		if (memory == null) {
			memory = new ByteBufferBuilder(1 << 18);
		}
		BufferBuilder builder = new BufferBuilder(memory, PrimitiveTopology.QUADS, style.corners);
		shapes.accept(builder);
		try (MeshData mesh = builder.build()) {
			if (mesh == null) {
				return;
			}
			open.setPipeline(RenderSystem.getCompiledPipeline(pipeline(style), open.activeSubpass()));
			open.setUniform("DynamicTransforms", RenderSystem.getDynamicUniforms().writeTransform(flat ? SAME : RenderSystem.getModelViewMatrixCopy(), tint));
			if (flat) {
				give("Projection", RenderSystem.PROJECTION_MATRIX_UBO_SIZE, numbers -> numbers.putMat4f(SAME));
			}
			if (picture != null) {
				open.setUniform("Sampler0", picture, sampler);
			}
			put(open, mesh);
			if (flat && RenderSystem.getProjectionMatrixBuffer() != null) {
				open.setUniform("Projection", RenderSystem.getProjectionMatrixBuffer());
			}
		}
	}

	/** Draws squares that the picture is all set up for. */
	static void put(RenderPass pass, MeshData mesh) {
		pass.setVertexBuffer(0, RenderSystem.getDevice().createCommandEncoder().transientMemory().uploadGpu(mesh.vertexBuffer(), 16, GpuBuffer.USAGE_VERTEX));
		RenderSystem.AutoStorageIndexBuffer order = RenderSystem.getSequentialBuffer(PrimitiveTopology.QUADS);
		int count = mesh.drawState().indexCount();
		pass.setIndexBuffer(order.getBuffer(count), order.type());
		pass.drawIndexed(count, 1, 0, 0, 0);
	}

	/** Runs a shader of our own over every spot of the open picture. */
	static void everywhere(RenderPipeline pipeline) {
		open.setPipeline(RenderSystem.getCompiledPipeline(pipeline, open.activeSubpass()));
		open.draw(3, 1, 0, 0);
	}

	/** Hands a picture or numbers to the shader that {@link #everywhere} runs next. */
	static void give(String name, GpuTextureView picture, GpuSampler sampler) {
		open.setUniform(name, picture, sampler);
	}

	/** @param size how many bytes all of them take together */
	static void give(String name, int size, Consumer<Std140Builder> numbers) {
		try (MemoryStack stack = MemoryStack.stackPush()) {
			Std140Builder builder = Std140Builder.onStack(stack, size);
			numbers.accept(builder);
			GpuDevice device = RenderSystem.getDevice();
			open.setUniform(name, device.createCommandEncoder().transientMemory()
				.uploadGpu(builder.align(16).get(), device.getDeviceInfo().limits().minUniformOffsetAlignment(), GpuBuffer.USAGE_UNIFORM));
		}
	}

	/**
	 * A shader of ours for {@link #everywhere}.
	 *
	 * @param needs the names of the pictures and the blocks of numbers it reads
	 */
	static RenderPipeline shader(String name, Mix mix, BindGroupLayout needs) {
		return RenderPipeline.builder()
			.withLocation(ShrinkBeyond.id("pipeline/" + name + "_" + mix.name().toLowerCase(Locale.ROOT)))
			.withVertexShader("core/screentriangle")
			.withFragmentShader(ShrinkBeyond.id("core/" + name))
			.withBindGroupLayout(needs)
			.withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
			.withColorTargetState(mix.state)
			.build();
	}

	private static RenderPipeline pipeline(Style style) {
		return PIPELINES.computeIfAbsent(style, Brush::build);
	}

	private static RenderPipeline build(Style style) {
		boolean picture = style.corners != DefaultVertexFormat.POSITION_COLOR;
		String shader = !picture ? "core/position_color" : style.corners == DefaultVertexFormat.POSITION_TEX ? "core/position_tex" : "core/position_tex_color";
		RenderPipeline.Builder builder = RenderPipeline.builder()
			.withLocation(ShrinkBeyond.id("pipeline/brush_" + PIPELINES.size()))
			.withVertexShader(shader)
			.withFragmentShader(shader)
			.withBindGroupLayout(BindGroupLayouts.GLOBALS)
			.withBindGroupLayout(BindGroupLayouts.PROJECTION)
			.withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
			.withVertexBinding(0, style.corners)
			.withPrimitiveTopology(PrimitiveTopology.QUADS)
			.withColorTargetState(style.mix.state)
			.withCull(false);
		if (picture) {
			builder.withBindGroupLayout(BindGroupLayouts.SAMPLER0);
		}
		if (style.place != Place.FRONT) {
			builder.withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, style.place == Place.SOLID));
		}
		return builder.build();
	}
}
