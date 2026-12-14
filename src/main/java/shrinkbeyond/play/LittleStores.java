package shrinkbeyond.play;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.world.CompoundContainer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.monster.Shulker;
import net.minecraft.world.entity.monster.piglin.PiglinAi;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.AbstractChestBlock;
import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.CopperChestBlock;
import net.minecraft.world.level.block.EnderChestBlock;
import net.minecraft.world.level.block.JukeboxBlock;
import net.minecraft.world.level.block.ShulkerBoxBlock;
import net.minecraft.world.level.block.TrappedChestBlock;
import net.minecraft.world.level.block.WeatheringCopperCollection;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import org.jetbrains.annotations.Nullable;
import shrinkbeyond.circuit.Circuits;
import shrinkbeyond.pixel.Pixel;
import shrinkbeyond.pixel.PixelBlockEntity;
import shrinkbeyond.pixel.PixelGrid;
import shrinkbeyond.pixel.PixelLevel;
import shrinkbeyond.pixel.PixelRegion;
import shrinkbeyond.pixel.Pixels;
import shrinkbeyond.size.TinyVoices;

/**
 * Chests, barrels, shulker boxes and ender chests made of a single pixel: how they are placed, joined, opened and
 * heard, by the rules of the big ones. What is in them is a {@link LittleContainer}.
 */
public final class LittleStores {
	/** The ones somebody has open. */
	private static final Map<Spot, Lid> OPEN = new HashMap<>();

	private LittleStores() {
	}

	private record Spot(ResourceKey<Level> dimension, BlockPos pos, int index) {
	}

	private record Viewer(Player player, AbstractContainerMenu menu) {
	}

	private static final class Lid {
		private final List<Viewer> viewers = new ArrayList<>();
		/** How many had it open when that was last looked at. */
		private int count;
	}

	static void register() {
		TickEvent.ServerTickEvent.Post.BUS.addListener(event -> check(event.server()));
		ServerStoppedEvent.BUS.addListener(event -> OPEN.clear());
	}

	public static boolean isStore(BlockState state) {
		Block block = state.getBlock();
		return block instanceof AbstractChestBlock<?> || block instanceof BarrelBlock || block instanceof ShulkerBoxBlock;
	}

	/** A normal shulker box with things in it is too big to put down for someone tiny. An empty one is only a box. */
	static boolean isFullBigBox(ItemStack stack) {
		return !TinyItem.isTiny(stack) && Block.byItem(stack.getItem()) instanceof ShulkerBoxBlock
			&& stack.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).nonEmptyItemCopyStream().findAny().isPresent();
	}

	// Placing

	/** A chest joins one next to it into a double chest, by the rules of {@link ChestBlock}. */
	static BlockState joined(BlockState state, Player player, Direction clicked, BlockGetter pixels, BlockPos at) {
		BlockState joined = turned(state, player, clicked, pixels, at);
		if (joined.getValue(ChestBlock.TYPE) == ChestType.SINGLE || !(joined.getBlock() instanceof CopperChestBlock one)
			|| !(pixels.getBlockState(at.relative(ChestBlock.getConnectedDirection(joined))).getBlock() instanceof CopperChestBlock other)) {
			return joined;
		}
		// Both halves look like the one that weathered less, and stay so only when both were waxed.
		WeatheringCopperCollection.ByState<Block> kinds = one.isWaxed() && other.isWaxed() ? Blocks.COPPER_CHEST.waxed() : Blocks.COPPER_CHEST.weathering();
		return kinds.pick(one.getState().ordinal() < other.getState().ordinal() ? one.getState() : other.getState()).withPropertiesOf(joined);
	}

	private static BlockState turned(BlockState state, Player player, Direction clicked, BlockGetter pixels, BlockPos at) {
		boolean sneaking = player.isSecondaryUseActive();
		if (sneaking && clicked.getAxis().isHorizontal()) {
			// Sneaking joins the one that was clicked, whichever way that one is turned.
			Direction other = facingOfSingle(state, pixels, at.relative(clicked.getOpposite()));
			if (other == null || other.getAxis() == clicked.getAxis()) {
				return state;
			}
			return state.setValue(ChestBlock.FACING, other)
				.setValue(ChestBlock.TYPE, other.getCounterClockWise() == clicked.getOpposite() ? ChestType.RIGHT : ChestType.LEFT);
		}
		if (!sneaking) {
			Direction facing = state.getValue(ChestBlock.FACING);
			if (facing == facingOfSingle(state, pixels, at.relative(facing.getClockWise()))) {
				return state.setValue(ChestBlock.TYPE, ChestType.LEFT);
			}
			if (facing == facingOfSingle(state, pixels, at.relative(facing.getCounterClockWise()))) {
				return state.setValue(ChestBlock.TYPE, ChestType.RIGHT);
			}
		}
		return state;
	}

	@Nullable
	private static Direction facingOfSingle(BlockState chest, BlockGetter pixels, BlockPos at) {
		BlockState there = pixels.getBlockState(at);
		return ((ChestBlock) chest.getBlock()).chestCanConnectTo(there) && there.getValue(ChestBlock.TYPE) == ChestType.SINGLE ? there.getValue(ChestBlock.FACING) : null;
	}

	/** What the item said about the box goes into the little one: its name, and what a shulker box had in it. */
	static void placed(Level level, PixelRegion region, ItemStack item) {
		if (!level.isClientSide() && level.getBlockEntity(region.pos()) instanceof PixelBlockEntity pixels) {
			LittleContainer inside = pixels.container(region.corner());
			BlockState state = pixels.grid().get(region.corner());
			if (inside != null && !LittleKeepsakes.hasNoScreen(state) && !(state.getBlock() instanceof JukeboxBlock)) {
				inside.fillFrom(item);
			}
		}
	}

	/**
	 * Whether this change put down or took away a little shulker box, or a banner, head, pot or hive. Those cannot be
	 * undone: they go back into an item with all that is theirs, and undoing would make a second one.
	 */
	static boolean movesBoxes(PixelLevel pixels) {
		return pixels.before().entrySet().stream().anyMatch(pixel -> {
			Pixel now = pixels.after().get(pixel.getKey());
			return pixel.getValue() != now && (isBox(pixel.getValue()) || isBox(now));
		});
	}

	private static boolean isBox(Pixel pixel) {
		return pixel.isBuilt() && (pixel.state().getBlock() instanceof ShulkerBoxBlock || LittleKeepsakes.comesBackAsItWas(pixel.state()));
	}

	/** A dug block kept whole as an item leaves its little shulker boxes behind, which fall out with what is in them. */
	static PixelGrid withoutBoxes(PixelGrid grid) {
		PixelGrid.Editor editor = null;
		for (int i = 0; i < PixelGrid.VOLUME; i++) {
			if (isBox(grid.pixel(i))) {
				editor = editor == null ? grid.edit() : editor;
				editor.set(i, Pixel.AIR);
			}
		}
		return editor == null ? grid : editor.build();
	}

	// Double chests

	/** The other half of a double chest, or null when this is no half of one. */
	@Nullable
	private static PixelRegion otherHalf(Level level, PixelRegion region, BlockState state) {
		if (!(state.getBlock() instanceof ChestBlock) || state.getValue(ChestBlock.TYPE) == ChestType.SINGLE) {
			return null;
		}
		BlockPos pixel = region.first().relative(ChestBlock.getConnectedDirection(state));
		PixelRegion other = PixelRegion.of(pixel);
		PixelGrid grid = level.isLoaded(other.pos()) ? Pixels.read(level, other.pos()) : null;
		BlockState there = grid == null ? null : grid.get(other.corner());
		boolean fits = there != null && there.is(state.getBlock())
			&& there.getValue(ChestBlock.FACING) == state.getValue(ChestBlock.FACING)
			&& there.getValue(ChestBlock.TYPE) == state.getValue(ChestBlock.TYPE).getOpposite();
		return fits ? other : null;
	}

	/** Everything a hopper or comparator at this pixel reaches: both halves of a double chest, in the game's order. */
	@Nullable
	public static Container whole(PixelBlockEntity pixels, int index) {
		LittleContainer inside = pixels.container(index);
		Level level = pixels.getLevel();
		if (inside == null || level == null) {
			return inside;
		}
		BlockState state = pixels.grid().get(index);
		PixelRegion other = otherHalf(level, new PixelRegion(pixels.getBlockPos(), index, 1), state);
		if (other == null || !(level.getBlockEntity(other.pos()) instanceof PixelBlockEntity there)) {
			return inside;
		}
		LittleContainer second = there.container(other.corner());
		return state.getValue(ChestBlock.TYPE) == ChestType.RIGHT ? new CompoundContainer(inside, second) : new CompoundContainer(second, inside);
	}

	/** A comparator by one half of a double chest sees what changes in the other. */
	public static void changed(PixelBlockEntity pixels, int index) {
		Level level = pixels.getLevel();
		if (level == null || level.isClientSide()) {
			return;
		}
		PixelRegion other = otherHalf(level, new PixelRegion(pixels.getBlockPos(), index, 1), pixels.grid().get(index));
		if (other != null && level.getBlockEntity(other.pos()) instanceof PixelBlockEntity there) {
			Circuits.contentsChanged(there, other.corner());
		}
	}

	// Opening

	/** Someone tiny uses one. Only the server opens it, and only when the big one would open. */
	static void open(Player player, PixelRegion region, BlockState state) {
		Level level = player.level();
		if (!(level.getBlockEntity(region.pos()) instanceof PixelBlockEntity pixels)) {
			return;
		}
		Block block = state.getBlock();
		PixelLevel world = new PixelLevel(level);
		PixelRegion other = otherHalf(level, region, state);
		if (block instanceof AbstractChestBlock<?> && (isCovered(world, region) || other != null && isCovered(world, other))) {
			return;
		}
		if (block instanceof ShulkerBoxBlock && viewers(level, region.pos(), region.corner()) == 0
			&& !hasRoom(world, region, state.getValue(ShulkerBoxBlock.FACING))) {
			return;
		}

		Container shown;
		Component title;
		LittleContainer inside = pixels.container(region.corner());
		LittleContainer next = other != null && level.getBlockEntity(other.pos()) instanceof PixelBlockEntity there ? there.container(other.corner()) : null;
		if (block instanceof EnderChestBlock) {
			shown = player.getEnderChestInventory();
			title = Component.translatable("container.enderchest");
		} else {
			shown = whole(pixels, region.corner());
			if (shown == null) {
				return;
			}
			title = title(pixels, region, other);
		}
		AbstractContainerMenu before = player.containerMenu;
		LittleContainer.openStorage(player, shown, title, opener -> isStillThere(opener, block, inside, region)
			&& (other == null || isStillThere(opener, block, next, other))
			&& (PixelActions.canReach(opener, region) || other != null && PixelActions.canReach(opener, other)));
		if (player.containerMenu == before) {
			return;
		}

		player.awardStat(stat(block));
		PiglinAi.angerNearbyPiglins((ServerLevel) player.level(), player, true);
		if (!player.isSpectator()) {
			watch(level, region, player);
			if (other != null) {
				watch(level, other, player);
			}
		}
	}

	private static Component title(PixelBlockEntity pixels, PixelRegion region, @Nullable PixelRegion other) {
		Block block = pixels.grid().get(region.corner()).getBlock();
		Component name = pixels.container(region.corner()).name();
		if (name == null && other != null && pixels.getLevel().getBlockEntity(other.pos()) instanceof PixelBlockEntity there) {
			name = there.container(other.corner()).name();
		}
		if (name != null) {
			return name;
		}
		String kind = block instanceof BarrelBlock ? "barrel" : block instanceof ShulkerBoxBlock ? "shulkerBox" : other != null ? "chestDouble" : "chest";
		return Component.translatable("container." + kind);
	}

	private static Identifier stat(Block block) {
		if (block instanceof TrappedChestBlock) {
			return Stats.TRIGGER_TRAPPED_CHEST;
		}
		if (block instanceof EnderChestBlock) {
			return Stats.OPEN_ENDERCHEST;
		}
		if (block instanceof BarrelBlock) {
			return Stats.OPEN_BARREL;
		}
		return block instanceof ShulkerBoxBlock ? Stats.OPEN_SHULKER_BOX : Stats.OPEN_CHEST;
	}

	/** A chest stays shut under a solid block. */
	private static boolean isCovered(PixelLevel world, PixelRegion region) {
		BlockPos above = region.first().above();
		return world.getBlockState(above).isRedstoneConductor(world, above);
	}

	/** The lid of a shulker box needs the half of the space it opens into. */
	private static boolean hasRoom(PixelLevel world, PixelRegion region, Direction facing) {
		AABB lid = Shulker.getProgressDeltaAabb(1.0F, facing, 0.0F, 0.5F, Vec3.ZERO.add(0.5, 0.0, 0.5))
			.move(-facing.getStepX(), -facing.getStepY(), -facing.getStepZ())
			.deflate(1.0E-6);
		BlockPos next = region.first().relative(facing);
		VoxelShape there = world.canChange(next) ? world.pixel(next).collision() : world.getBlockState(next).getCollisionShape(world, next);
		return !Shapes.joinIsNotEmpty(there, Shapes.create(lid), BooleanOp.AND);
	}

	/** An ender chest has nothing inside that could have gone. */
	private static boolean isStillThere(Player player, Block block, @Nullable LittleContainer inside, PixelRegion pixel) {
		PixelGrid grid = Pixels.read(player.level(), pixel.pos());
		return grid != null && LittleContainer.isSame(block, grid.get(pixel.corner()).getBlock()) && (inside == null || inside.isIn(player.level(), pixel));
	}

	// Lids

	/** How many have the little box at this pixel open, which a little trapped chest turns into power. */
	public static int viewers(Level level, BlockPos pos, int index) {
		Lid lid = OPEN.get(new Spot(level.dimension(), pos, index));
		return lid == null ? 0 : lid.count;
	}

	private static void watch(Level level, PixelRegion region, Player player) {
		OPEN.computeIfAbsent(new Spot(level.dimension(), region.pos(), region.corner()), spot -> new Lid())
			.viewers.add(new Viewer(player, player.containerMenu));
	}

	private static void check(MinecraftServer server) {
		OPEN.entrySet().removeIf(entry -> {
			Lid lid = entry.getValue();
			lid.viewers.removeIf(viewer -> viewer.player().containerMenu != viewer.menu() || viewer.player().isRemoved());
			int count = lid.viewers.size();
			if (count != lid.count) {
				int before = lid.count;
				lid.count = count;
				ServerLevel level = server.getLevel(entry.getKey().dimension());
				if (level != null && level.isLoaded(entry.getKey().pos())) {
					opened(level, entry.getKey(), before, count);
				}
			}
			return count == 0;
		});
	}

	/** Somebody opened or shut it. */
	private static void opened(ServerLevel level, Spot spot, int before, int count) {
		if (!(level.getBlockEntity(spot.pos()) instanceof PixelBlockEntity pixels)) {
			return;
		}
		BlockState state = pixels.grid().get(spot.index());
		if (!isStore(state)) {
			return;
		}
		if (state.getBlock() instanceof TrappedChestBlock) {
			Circuits.contentsChanged(pixels, spot.index());
		}
		boolean open = count > 0;
		if (open == before > 0) {
			return;
		}
		PixelRegion region = new PixelRegion(spot.pos(), spot.index(), 1);
		// A double chest is only heard once.
		if (!(state.getBlock() instanceof ChestBlock) || state.getValue(ChestBlock.TYPE) != ChestType.LEFT) {
			Vec3 at = region.box().getCenter();
			if (state.getBlock() instanceof ChestBlock && state.getValue(ChestBlock.TYPE) == ChestType.RIGHT) {
				at = at.relative(ChestBlock.getConnectedDirection(state), 0.5 / PixelGrid.SIZE);
			}
			TinyVoices.little(level, null, at, sound(state.getBlock(), open), SoundSource.BLOCKS, 0.5F, level.getRandom().nextFloat() * 0.1F + 0.9F);
		}
		if (state.getBlock() instanceof BarrelBlock) {
			PixelLevel world = new PixelLevel(level);
			world.set(region.first(), Pixel.built(state.setValue(BarrelBlock.OPEN, open)));
			world.write();
		}
		pixels.setLid(spot.index(), open);
	}

	private static SoundEvent sound(Block block, boolean open) {
		if (block instanceof BarrelBlock) {
			return open ? SoundEvents.BARREL_OPEN : SoundEvents.BARREL_CLOSE;
		}
		if (block instanceof ShulkerBoxBlock) {
			return open ? SoundEvents.SHULKER_BOX_OPEN : SoundEvents.SHULKER_BOX_CLOSE;
		}
		if (block instanceof EnderChestBlock) {
			return open ? SoundEvents.ENDER_CHEST_OPEN : SoundEvents.ENDER_CHEST_CLOSE;
		}
		ChestBlock chest = (ChestBlock) block;
		return open ? chest.getOpenChestSound() : chest.getCloseChestSound();
	}
}
