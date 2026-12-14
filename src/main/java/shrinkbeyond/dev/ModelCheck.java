package shrinkbeyond.dev;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.QuadInstance;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Field;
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
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentSkipListMap;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Stream;
import net.minecraft.client.Minecraft;
import net.minecraft.client.OptionInstance;
import net.minecraft.client.Options;
import net.minecraft.client.TextureFilteringMethod;
import net.minecraft.client.color.block.BlockColors;
import net.minecraft.client.model.geom.LayerDefinitions;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.BlockStateModelSet;
import net.minecraft.client.renderer.block.ModelBlockRenderer;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.renderer.item.CuboidItemModelWrapper;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.SpriteLoader;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.ModelManager;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.resources.model.geometry.ItemQuads;
import net.minecraft.client.resources.model.sprite.AtlasManager;
import net.minecraft.client.resources.model.sprite.SpriteId;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.PreparableReloadListener;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.tags.TagLoader;
import net.minecraft.util.RandomSource;
import net.minecraft.util.Util;
import net.minecraft.world.level.CardinalLighting;
import net.minecraft.world.level.ColorResolver;
import net.minecraft.world.level.FoliageColor;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.IronBarsBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraft.world.level.material.FluidState;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.common.data.ExistingFileHelper;
import net.minecraftforge.data.event.GatherDataEvent;
import net.minecraftforge.eventbus.api.listener.SubscribeEvent;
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
	private final Map<Identifier, Flicker.Skin> atlases = new ConcurrentHashMap<>();
	private BlockColors colors;
	private ModelManager manager;
	private BlockStateModelSet models;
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
			check.lookAtExtras();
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

	private void load(ExistingFileHelper files) throws Exception {
		// Without its tags, water would not even be water.
		BuiltInRegistries.REGISTRY.forEach(Registry::freeze);
		TagLoader.loadTagsForExistingRegistries(
			(ResourceManager) get(ExistingFileHelper.class, files, "serverData"), RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY)
		).forEach(Registry.PendingTags::apply);
		// The game only does this for its own blocks here.
		BuiltInRegistries.BLOCK.forEach(block -> block.getStateDefinition().getPossibleStates().forEach(BlockState::initCache));
		ResourceManager resources = (ResourceManager) get(ExistingFileHelper.class, files, "clientResources");
		Minecraft game = make(Minecraft.class);
		set(Minecraft.class, null, "instance", game);
		Options options = make(Options.class);
		OptionInstance<?> filtering = make(OptionInstance.class);
		set(OptionInstance.class, filtering, "value", TextureFilteringMethod.NONE);
		set(Options.class, options, "textureFiltering", filtering);
		set(Minecraft.class, game, "options", options);
		this.colors = BlockColors.createDefault();
		set(Minecraft.class, game, "blockColors", this.colors);
		EntityRenderersEvent.RegisterLayerDefinitions.BUS.post(new EntityRenderersEvent.RegisterLayerDefinitions());

		Executor executor = Util.backgroundExecutor();
		PreparableReloadListener.SharedState state = new PreparableReloadListener.SharedState(resources);
		AtlasManager atlases = this.loadAtlases(state, executor);
		ModelManager manager = new ModelManager(this.colors, atlases, null);
		set(Minecraft.class, game, "modelManager", manager);
		manager.reload(state, executor, new PreparableReloadListener.PreparationBarrier() {
			@Override
			public <T> CompletableFuture<T> wait(T ready) {
				return CompletableFuture.completedFuture(ready);
			}
		}, Runnable::run).join();
		this.manager = manager;
		this.models = manager.getBlockStateModelSet();
	}

	/** Puts the textures together like the game does, without handing them to a graphics card. */
	@SuppressWarnings("unchecked")
	private AtlasManager loadAtlases(PreparableReloadListener.SharedState state, Executor executor) throws Exception {
		AtlasManager atlases = make(AtlasManager.class);
		Map<Identifier, Object> byTexture = new HashMap<>();
		Map<Identifier, Object> byId = new HashMap<>();
		Class<?> entry = Class.forName(AtlasManager.class.getName() + "$AtlasEntry", true, AtlasManager.class.getClassLoader());
		var makeEntry = entry.getDeclaredConstructor(TextureAtlas.class, AtlasManager.AtlasConfig.class);
		makeEntry.setAccessible(true);
		Map<AtlasManager.AtlasConfig, TextureAtlas> textures = new HashMap<>();
		for (AtlasManager.AtlasConfig config : (List<AtlasManager.AtlasConfig>) get(AtlasManager.class, null, "KNOWN_ATLASES")) {
			TextureAtlas texture = make(TextureAtlas.class);
			set(TextureAtlas.class, texture, "location", config.textureId());
			textures.put(config, texture);
			byTexture.put(config.textureId(), makeEntry.newInstance(texture, config));
			byId.put(config.definitionLocation(), byTexture.get(config.textureId()));
		}
		set(AtlasManager.class, atlases, "atlasByTexture", byTexture);
		set(AtlasManager.class, atlases, "atlasById", byId);
		atlases.prepareSharedState(state);
		Map<SpriteId, TextureAtlasSprite> all = new HashMap<>();
		for (Map.Entry<AtlasManager.AtlasConfig, TextureAtlas> known : textures.entrySet()) {
			AtlasManager.AtlasConfig config = known.getKey();
			SpriteLoader.Preparations sprites = new SpriteLoader(config.textureId(), ATLAS_SIZE)
				.loadAndStitch(state.resourceManager(), config.definitionLocation(), 0, executor, config.additionalMetadata()).join();
			set(TextureAtlas.class, known.getValue(), "texturesByName", sprites.regions());
			set(TextureAtlas.class, known.getValue(), "missingSprite", sprites.missing());
			state.get(AtlasManager.PENDING_STITCH).get(config.definitionLocation()).complete(sprites);
			sprites.regions().forEach((name, sprite) -> all.put(new SpriteId(config.textureId(), name), sprite));
			this.atlases.put(config.textureId(), skin(sprites));
		}
		set(AtlasManager.class, atlases, "spriteLookup", all);
		return atlases;
	}

	private static Flicker.Skin skin(SpriteLoader.Preparations sprites) {
		int[] pixels = new int[sprites.width() * sprites.height()];
		for (TextureAtlasSprite sprite : sprites.regions().values()) {
			NativeImage image = sprite.contents().getOriginalImage();
			int[] own = image.getPixelsABGR();
			int left = Math.round(sprite.getU0() * sprites.width());
			int top = Math.round(sprite.getV0() * sprites.height());
			for (int y = 0; y < sprite.contents().height(); y++) {
				System.arraycopy(own, y * image.getWidth(), pixels, (top + y) * sprites.width() + left, sprite.contents().width());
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
				Set<BlockStateModel> seen = Collections.newSetFromMap(new IdentityHashMap<>());
				for (BlockState state : block.getStateDefinition().getPossibleStates()) {
					BlockStateModel model = this.models.get(state);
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

	/** Looks that no block has by itself. */
	@SuppressWarnings("unchecked")
	private void lookAtExtras() throws Exception {
		((Map<BlockState, BlockStateModel>) get(BlockStateModelSet.class, this.models, "modelByState")).forEach((state, model) -> {
			if (state.getBlock().getStateDefinition().getPossibleStates().contains(state) || !state.toString().contains("look=")) {
				return;
			}
			this.demand(state.toString(), model);
			List<BlockStateModelPart> parts = new ArrayList<>();
			model.collectParts(RandomSource.create(0), parts);
			Flicker flicker = new Flicker();
			for (BlockStateModelPart part : parts) {
				for (Direction side : Stream.concat(Stream.of(Direction.values()), Stream.of((Direction) null)).toList()) {
					this.draw(part.getQuads(side), flicker);
				}
			}
			this.note(state.toString(), flicker);
		});
	}

	/** A model that cannot be loaded looks fine here, since nothing of it is drawn. */
	private void demand(String name, BlockStateModel model) {
		if (model == this.models.missingModel()) {
			this.found.put(name, Set.of("the model could not be loaded, see above"));
		}
	}

	private static boolean isOurs(Block block, BlockStateModel model) {
		return model.getClass().getName().startsWith("shrinkbeyond.") || BuiltInRegistries.BLOCK.getKey(block).getNamespace().equals(ShrinkBeyond.ID)
			|| block instanceof IronBarsBlock || block == Blocks.VAULT;
	}

	private void lookAtItems() {
		this.manager.getItemModels().forEach((name, model) -> {
			if (!name.getNamespace().equals(ShrinkBeyond.ID)) {
				return;
			}
			if (model == this.manager.getMissingModel()) {
				this.found.put(name.toString(), Set.of("the model could not be loaded, see above"));
			}
			// Others put their look together from what is on the item.
			if (!(model instanceof CuboidItemModelWrapper)) {
				return;
			}
			try {
				Flicker flicker = new Flicker();
				this.draw(((ItemQuads) get(CuboidItemModelWrapper.class, model, "itemQuads")).all(), flicker);
				this.note(name.toString(), flicker);
			} catch (ReflectiveOperationException problem) {
				throw new IllegalStateException(problem);
			}
		});
	}

	private void draw(List<BakedQuad> quads, Flicker flicker) {
		for (BakedQuad quad : quads) {
			this.draw(quad, new QuadInstance(), new PoseStack(), "item", false, flicker);
		}
	}

	private void draw(BakedQuad quad, QuadInstance look, PoseStack pose, String name, boolean solid, Flicker flicker) {
		flicker.with(name, this.atlases.get(quad.materialInfo().sprite().atlasLocation()), solid).putBakedQuad(pose.last(), quad, look);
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
		ModelBlockRenderer renderer = new ModelBlockRenderer(true, true, this.colors);
		place.blocks.forEach((pos, state) -> {
			BlockPos from = pos.subtract(POS);
			flicker.given(!pos.equals(POS));
			renderer.tesselateBlock((x, y, z, quad, look) -> {
				PoseStack pose = new PoseStack();
				pose.translate(x, y, z);
				ChunkSectionLayer layer = quad.materialInfo().layer();
				this.draw(quad, look, pose, layer.label(), layer == ChunkSectionLayer.SOLID, flicker);
			}, from.getX(), from.getY(), from.getZ(), place, pos, state, this.models.get(state), state.getSeed(pos));
		});
		this.note(name, flicker);
	}

	/** The car, the microbes and whatever else is built out of boxes. */
	private void lookAtCreatures(ExistingFileHelper files) throws Exception {
		for (Map.Entry<ModelLayerLocation, LayerDefinition> layer : LayerDefinitions.createRoots().entrySet()) {
			String name = layer.getKey().model().getPath();
			if (!layer.getKey().model().getNamespace().equals(ShrinkBeyond.ID)) {
				continue;
			}
			Flicker flicker = new Flicker().bothSides();
			flicker.with("box", read(files, ShrinkBeyond.id("textures/entity/" + name + ".png")), false);
			layer.getValue().bakeRoot().render(new PoseStack(), flicker, 0, OverlayTexture.NO_OVERLAY);
			this.note(layer.getKey().toString(), flicker);
		}
	}

	private static Flicker.Skin read(ExistingFileHelper files, Identifier texture) throws IOException {
		try (InputStream in = files.getResource(texture, PackType.CLIENT_RESOURCES).open(); NativeImage image = NativeImage.read(in)) {
			return new Flicker.Skin(image.getWidth(), image.getHeight(), image.getPixelsABGR());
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
		public CardinalLighting cardinalLighting() {
			return CardinalLighting.DEFAULT;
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
			return FoliageColor.FOLIAGE_DEFAULT;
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
		public int getMinY() {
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
}
