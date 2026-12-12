package shrinkbeyond.dev;

import com.google.common.collect.ImmutableMap;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentSkipListMap;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Stream;
import net.minecraft.client.Minecraft;
import net.minecraft.client.OptionInstance;
import net.minecraft.client.Options;
import net.minecraft.client.color.block.BlockColors;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.renderer.ItemBlockRenderTypes;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.BlockModelShaper;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.block.ModelBlockRenderer;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.BlockModel;
import net.minecraft.client.renderer.texture.MissingTextureAtlasSprite;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.SpriteLoader;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.AtlasSet;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.BlockStateModelLoader;
import net.minecraft.client.resources.model.ModelBakery;
import net.minecraft.client.resources.model.ModelManager;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.RandomSource;
import net.minecraft.util.profiling.InactiveProfiler;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.ColorResolver;
import net.minecraft.world.level.FoliageColor;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraft.world.level.material.FluidState;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.ForgeHooksClient;
import net.minecraftforge.client.NamedRenderTypeManager;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.client.model.data.ModelData;
import net.minecraftforge.client.model.geometry.GeometryLoaderManager;
import net.minecraftforge.common.data.ExistingFileHelper;
import net.minecraftforge.data.event.GatherDataEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModLoader;
import net.minecraftforge.fml.common.Mod;
import org.jetbrains.annotations.Nullable;
import shrinkbeyond.ShrinkBeyond;
import shrinkbeyond.client.CloseUp;
import shrinkbeyond.pixel.Pixel;
import shrinkbeyond.pixel.PixelBlockEntity;
import shrinkbeyond.pixel.PixelGrid;
import shrinkbeyond.pixel.Pixels;
import sun.misc.Unsafe;

/**
 * Draws everything this mod makes models for and fails when two faces are in one spot, see {@link Flicker}. Part of every
 * build, as ./gradlew checkModels. The game loads its models here like it always does, only that it never opens a window.
 * What renderers draw on their own, without a model, is not looked at.
 */
@Mod.EventBusSubscriber(modid = ShrinkBeyond.ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class ModelCheck {
	private static final BlockPos POS = new BlockPos(8, 8, 8);
	/** How many different pixels of a block are dug, or built, to see what that looks like. */
	private static final int SPRINKLED = 120;
	/** What is built into the holes. */
	private static final BlockState[] LITTLE = {
		Blocks.STONE.defaultBlockState(), Blocks.GLASS.defaultBlockState(), Blocks.GRASS_BLOCK.defaultBlockState(), Blocks.OAK_STAIRS.defaultBlockState(),
		Blocks.TORCH.defaultBlockState(), Blocks.WATER.defaultBlockState(), Blocks.OAK_LEAVES.defaultBlockState(), Blocks.OAK_FENCE.defaultBlockState()
	};
	private static final int SHOWN = 40;
	private static final int ATLAS_SIZE = 8192;

	private final Map<String, Set<String>> found = new ConcurrentSkipListMap<>();
	private Flicker.Skin atlas;
	private ModelBlockRenderer renderer;
	private BlockModelShaper models;
	private ModelBakery bakery;
	private BakedModel missing;
	private final AtomicInteger drawn = new AtomicInteger();

	private ModelCheck() {
	}

	@SubscribeEvent
	public static void run(GatherDataEvent event) {
		if (!Boolean.getBoolean("shrinkbeyond.checkModels")) {
			return;
		}
		int code = 1;
		try {
			ModelCheck check = new ModelCheck();
			check.load(event.getExistingFileHelper());
			check.lookAtBlocks();
			check.lookAtItems();
			check.lookAtDugBlocks();
			check.lookAtCreatures(event.getExistingFileHelper());
			code = check.report();
		} catch (Throwable problem) {
			problem.printStackTrace();
		}
		System.out.flush();
		// Nothing is left to do, and the game would go on to write files.
		Runtime.getRuntime().halt(code);
	}

	private int report() {
		if (this.found.isEmpty()) {
			System.out.println("Looked at " + this.drawn + " models, and none of them flicker.");
			return 0;
		}
		System.err.println(this.found.size() + " of " + this.drawn + " models are not right. Where two faces are in the same spot they flicker. Places are in pixels from the corner of the block.");
		this.found.entrySet().stream().limit(SHOWN).forEach(entry -> {
			System.err.println("  " + entry.getKey());
			entry.getValue().stream().limit(4).forEach(clash -> System.err.println("    " + clash));
		});
		return 1;
	}

	private void note(String name, Flicker flicker) {
		this.drawn.incrementAndGet();
		List<String> clashes = flicker.find();
		if (!clashes.isEmpty()) {
			this.found.put(name, new TreeSet<>(clashes));
		}
	}

	// Loading

	@SuppressWarnings("unchecked")
	private void load(ExistingFileHelper files) throws Exception {
		ResourceManager resources = (ResourceManager) get(ExistingFileHelper.class, files, "clientResources");
		SpriteLoader.Preparations sprites = new SpriteLoader(InventoryMenu.BLOCK_ATLAS, ATLAS_SIZE, 0, 0)
			.loadAndStitch(resources, ResourceLocation.withDefaultNamespace("blocks"), 0, Runnable::run).join();
		this.atlas = skin(sprites);

		Minecraft game = make(Minecraft.class);
		set(Minecraft.class, null, "instance", game);
		Options options = make(Options.class);
		set(Options.class, options, "ambientOcclusion", OptionInstance.createBoolean("options.ao", true));
		set(Minecraft.class, game, "options", options);
		BlockColors colors = BlockColors.createDefault();
		set(Minecraft.class, game, "blockColors", colors);

		TextureAtlas texture = make(TextureAtlas.class);
		set(TextureAtlas.class, texture, "texturesByName", sprites.regions());
		set(TextureAtlas.class, texture, "missingSprite", sprites.regions().get(MissingTextureAtlasSprite.getLocation()));
		Class<?> entry = Class.forName(AtlasSet.class.getName() + "$AtlasEntry", true, AtlasSet.class.getClassLoader());
		var makeEntry = entry.getDeclaredConstructor(TextureAtlas.class, ResourceLocation.class);
		makeEntry.setAccessible(true);
		AtlasSet atlases = make(AtlasSet.class);
		set(AtlasSet.class, atlases, "atlases", Map.of(InventoryMenu.BLOCK_ATLAS, makeEntry.newInstance(texture, InventoryMenu.BLOCK_ATLAS)));
		ModelManager manager = make(ModelManager.class);
		this.models = new BlockModelShaper(manager);
		set(ModelManager.class, manager, "atlases", atlases);
		set(ModelManager.class, manager, "blockModelShaper", this.models);
		set(Minecraft.class, game, "modelManager", manager);
		set(Minecraft.class, game, "blockRenderer", new BlockRenderDispatcher(this.models, null, colors));
		this.renderer = new ModelBlockRenderer(colors);
		ItemBlockRenderTypes.setFancy(true);

		GeometryLoaderManager.init();
		NamedRenderTypeManager.init();
		Map<ResourceLocation, BlockModel> shapes = ((CompletableFuture<Map<ResourceLocation, BlockModel>>) call(ModelManager.class, null, "loadBlockModels", resources, (Executor) Runnable::run)).join();
		Map<ResourceLocation, List<BlockStateModelLoader.LoadedJson>> states =
			((CompletableFuture<Map<ResourceLocation, List<BlockStateModelLoader.LoadedJson>>>) call(ModelManager.class, null, "loadBlockStates", resources, (Executor) Runnable::run)).join();
		this.bakery = new ModelBakery(colors, InactiveProfiler.INSTANCE, shapes, states);
		Map<ResourceLocation, AtlasSet.StitchResult> all = new HashMap<>() {
			@Override
			public AtlasSet.StitchResult get(Object key) {
				return new AtlasSet.StitchResult(texture, sprites);
			}
		};
		Object loaded = call(ModelManager.class, manager, "loadModels", (ProfilerFiller) InactiveProfiler.INSTANCE, all, this.bakery);
		set(ModelManager.class, manager, "bakedRegistry", this.bakery.getBakedTopLevelModels());
		this.missing = (BakedModel) get(loaded.getClass(), loaded, "missingModel");
		set(ModelManager.class, manager, "missingModel", this.missing);
		this.models.replaceCache((Map<BlockState, BakedModel>) get(loaded.getClass(), loaded, "modelCache"));
	}

	private static Flicker.Skin skin(SpriteLoader.Preparations sprites) {
		int[] pixels = new int[sprites.width() * sprites.height()];
		for (TextureAtlasSprite sprite : sprites.regions().values()) {
			for (int y = 0; y < sprite.contents().height(); y++) {
				for (int x = 0; x < sprite.contents().width(); x++) {
					pixels[(sprite.getY() + y) * sprites.width() + sprite.getX() + x] = sprite.getPixelRGBA(0, x, y);
				}
			}
		}
		return new Flicker.Skin(sprites.width(), sprites.height(), pixels);
	}

	// Looking

	/** Every block whose model is made or changed by this mod, from far away and from close up. */
	private void lookAtBlocks() throws Exception {
		for (boolean near : new boolean[] {false, true}) {
			set(CloseUp.class, null, "middle", near ? SectionPos.of(POS) : null);
			BuiltInRegistries.BLOCK.stream().parallel().forEach(block -> {
				Set<BakedModel> seen = Collections.newSetFromMap(new IdentityHashMap<>());
				for (BlockState state : block.getStateDefinition().getPossibleStates()) {
					BakedModel model = this.models.getBlockModel(state);
					if (state.getRenderShape() == RenderShape.MODEL && isOurs(block, model) && seen.add(model)) {
						this.demand(state.toString(), model);
						Place place = new Place();
						place.put(POS, state);
						this.look(state + (near ? " close up" : ""), place);
					}
				}
			});
		}
	}

	/** A model that cannot be loaded looks fine here, since nothing of it is drawn. */
	private void demand(String name, BakedModel model) {
		if (model == this.missing) {
			this.found.put(name, Set.of("the model could not be loaded, see above"));
		}
	}

	private static boolean isOurs(Block block, BakedModel model) {
		return model.getClass().getName().startsWith("shrinkbeyond.") || BuiltInRegistries.BLOCK.getKey(block).getNamespace().equals(ShrinkBeyond.ID)
			|| block == Blocks.IRON_BARS || block == Blocks.VAULT;
	}

	private void lookAtItems() {
		this.bakery.getBakedTopLevelModels().forEach((location, model) -> {
			if (!location.id().getNamespace().equals(ShrinkBeyond.ID) || !location.getVariant().equals("inventory") && !location.getVariant().equals("standalone")) {
				return;
			}
			this.demand(location.toString(), model);
			Flicker flicker = new Flicker();
			flicker.with("item", this.atlas, false);
			for (Direction side : Stream.concat(Stream.of(Direction.values()), Stream.of((Direction) null)).toList()) {
				draw(model.getQuads(null, side, RandomSource.create(0), ModelData.EMPTY, null), flicker);
			}
			this.note(location.toString(), flicker);
		});
	}

	private static void draw(List<BakedQuad> quads, Flicker flicker) {
		for (BakedQuad quad : quads) {
			flicker.putBulkData(new PoseStack().last(), quad, 1.0F, 1.0F, 1.0F, 1.0F, 0, OverlayTexture.NO_OVERLAY);
		}
	}

	/** What tiny players can dig into, a few kinds of every block. */
	private void lookAtDugBlocks() throws Exception {
		set(CloseUp.class, null, "middle", SectionPos.of(POS));
		BuiltInRegistries.BLOCK.stream().parallel().forEach(block -> {
			List<BlockState> states = block.getStateDefinition().getPossibleStates();
			Stream.of(block.defaultBlockState(), states.get(states.size() / 3), states.get(states.size() * 2 / 3)).distinct().filter(Pixels::isMaterial).forEach(this::lookAtDug);
		});
	}

	/** With all sorts of holes, and things built in those. */
	private void lookAtDug(BlockState state) {
		Place whole = new Place();
		whole.put(POS, state);
		PixelGrid grid = Pixels.read(whole, POS);
		this.lookAtDug(state + " with a pixel gone", state, dig(grid, 0, 0, 0, 1, 1, 1));
		PixelGrid.Editor holes = dig(dig(grid, 3, 9, 12, 8, 16, 16), 0, 5, 6, 16, 8, 9).edit();
		this.lookAtDug(state + " with holes", state, holes.build());
		Random random = new Random(7);
		for (int i = 0; i < SPRINKLED; i++) {
			holes.set(random.nextInt(PixelGrid.VOLUME), Pixel.AIR);
		}
		this.lookAtDug(state + " crumbled", state, holes.build());
		for (int i = 0; i < SPRINKLED; i++) {
			holes.set(random.nextInt(PixelGrid.VOLUME), Pixel.built(LITTLE[i % LITTLE.length]));
		}
		this.lookAtDug(state + " built in", state, holes.build());
	}

	private static PixelGrid dig(PixelGrid grid, int fromX, int fromY, int fromZ, int toX, int toY, int toZ) {
		PixelGrid.Editor editor = grid.edit();
		for (int x = fromX; x < toX; x++) {
			for (int y = fromY; y < toY; y++) {
				for (int z = fromZ; z < toZ; z++) {
					editor.set(PixelGrid.index(x, y, z), Pixel.AIR);
				}
			}
		}
		return editor.build();
	}

	/** With a whole block of the same kind above it and beside it. */
	private void lookAtDug(String name, BlockState state, PixelGrid grid) {
		Place place = new Place();
		place.put(POS, Pixels.BLOCK.get().defaultBlockState());
		PixelBlockEntity pixels = new PixelBlockEntity(POS, Pixels.BLOCK.get().defaultBlockState());
		try {
			set(PixelBlockEntity.class, pixels, "grid", grid);
		} catch (ReflectiveOperationException problem) {
			throw new IllegalStateException(problem);
		}
		place.entities.put(POS, pixels);
		place.put(POS.east(), state);
		place.put(POS.above(), state);
		this.look(name, place);
	}

	private void look(String name, Place place) {
		Flicker flicker = new Flicker();
		place.blocks.forEach((pos, state) -> {
			BakedModel model = this.models.getBlockModel(state);
			ModelData data = model.getModelData(place, pos, state, ModelData.EMPTY);
			long seed = state.getSeed(pos);
			PoseStack pose = new PoseStack();
			BlockPos from = pos.subtract(POS);
			pose.translate(from.getX(), from.getY(), from.getZ());
			for (RenderType type : model.getRenderTypes(state, RandomSource.create(seed), data)) {
				this.renderer.tesselateBlock(
					place, model, state, pos, pose, flicker.with(nameOf(type), this.atlas, type == RenderType.solid()), true, RandomSource.create(), seed,
					OverlayTexture.NO_OVERLAY, data, type
				);
			}
		});
		this.note(name, flicker);
	}

	private static String nameOf(RenderType type) {
		return type.toString().replaceFirst("RenderType\\[(\\w+).*", "$1").replaceFirst("(?s):.*", "");
	}

	/** The car, the microbes and whatever else is built out of boxes. */
	private void lookAtCreatures(ExistingFileHelper files) throws Exception {
		ModLoader.get().postEvent(new EntityRenderersEvent.RegisterLayerDefinitions());
		ImmutableMap.Builder<ModelLayerLocation, LayerDefinition> all = ImmutableMap.builder();
		ForgeHooksClient.loadLayerDefinitions(all);
		for (Map.Entry<ModelLayerLocation, LayerDefinition> layer : all.build().entrySet()) {
			String name = layer.getKey().getModel().getPath();
			Flicker flicker = new Flicker().bothSides();
			flicker.with("box", read(files, ShrinkBeyond.id("textures/entity/" + name + ".png")), false);
			layer.getValue().bakeRoot().render(new PoseStack(), flicker, 0, OverlayTexture.NO_OVERLAY);
			this.note(layer.getKey().toString(), flicker);
		}
	}

	private static Flicker.Skin read(ExistingFileHelper files, ResourceLocation texture) throws IOException {
		try (InputStream in = files.getResource(texture, PackType.CLIENT_RESOURCES).open(); NativeImage image = NativeImage.read(in)) {
			int[] pixels = new int[image.getWidth() * image.getHeight()];
			for (int i = 0; i < pixels.length; i++) {
				pixels[i] = image.getPixelRGBA(i % image.getWidth(), i / image.getWidth());
			}
			return new Flicker.Skin(image.getWidth(), image.getHeight(), pixels);
		}
	}

	/** A few blocks in the open, in broad daylight. */
	private static final class Place implements BlockAndTintGetter {
		private final Map<BlockPos, BlockState> blocks = new HashMap<>();
		private final Map<BlockPos, BlockEntity> entities = new HashMap<>();

		void put(BlockPos pos, BlockState state) {
			this.blocks.put(pos, state);
		}

		@Override
		public float getShade(Direction side, boolean shade) {
			return !shade ? 1.0F : switch (side) {
				case DOWN -> 0.5F;
				case UP -> 1.0F;
				case NORTH, SOUTH -> 0.8F;
				case WEST, EAST -> 0.6F;
			};
		}

		@Override
		public int getBrightness(LightLayer layer, BlockPos pos) {
			return layer == LightLayer.SKY && !this.getBlockState(pos).canOcclude() ? 15 : 0;
		}

		@Override
		public LevelLightEngine getLightEngine() {
			throw new UnsupportedOperationException("there is no light engine, only daylight");
		}

		@Override
		public int getBlockTint(BlockPos pos, ColorResolver resolver) {
			return FoliageColor.getDefaultColor();
		}

		@Nullable
		@Override
		public BlockEntity getBlockEntity(BlockPos pos) {
			return this.entities.get(pos);
		}

		@Override
		public BlockState getBlockState(BlockPos pos) {
			return this.blocks.getOrDefault(pos, Blocks.AIR.defaultBlockState());
		}

		@Override
		public FluidState getFluidState(BlockPos pos) {
			return this.getBlockState(pos).getFluidState();
		}

		@Override
		public int getHeight() {
			return 64;
		}

		@Override
		public int getMinBuildHeight() {
			return 0;
		}
	}

	// The game has no window here, so the few parts of it that models ask for are put together by hand

	private static final Unsafe UNSAFE = unsafe();

	private static Unsafe unsafe() {
		try {
			Field field = Unsafe.class.getDeclaredField("theUnsafe");
			field.setAccessible(true);
			return (Unsafe) field.get(null);
		} catch (ReflectiveOperationException e) {
			throw new IllegalStateException(e);
		}
	}

	/** One of these without anything in it. */
	@SuppressWarnings("unchecked")
	private static <T> T make(Class<T> type) throws InstantiationException {
		return (T) UNSAFE.allocateInstance(type);
	}

	@SuppressWarnings("removal")
	private static void set(Class<?> type, @Nullable Object owner, String name, @Nullable Object value) throws ReflectiveOperationException {
		Field field = type.getDeclaredField(name);
		if (Modifier.isStatic(field.getModifiers())) {
			UNSAFE.putObjectVolatile(UNSAFE.staticFieldBase(field), UNSAFE.staticFieldOffset(field), value);
		} else {
			UNSAFE.putObjectVolatile(owner, UNSAFE.objectFieldOffset(field), value);
		}
	}

	private static Object get(Class<?> type, Object owner, String name) throws ReflectiveOperationException {
		Field field = type.getDeclaredField(name);
		field.setAccessible(true);
		return field.get(owner);
	}

	private static Object call(Class<?> type, @Nullable Object owner, String name, Object... with) throws ReflectiveOperationException {
		for (Method method : type.getDeclaredMethods()) {
			if (method.getName().equals(name) && method.getParameterCount() == with.length) {
				method.setAccessible(true);
				return method.invoke(owner, with);
			}
		}
		throw new NoSuchMethodException(name);
	}
}
