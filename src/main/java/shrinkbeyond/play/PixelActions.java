package shrinkbeyond.play;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.piglin.PiglinAi;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.PlaceOnWaterBlockItem;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.AbstractFurnaceBlock;
import net.minecraft.world.level.block.AnvilBlock;
import net.minecraft.world.level.block.BaseRailBlock;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.CarvedPumpkinBlock;
import net.minecraft.world.level.block.BrewingStandBlock;
import net.minecraft.world.level.block.CartographyTableBlock;
import net.minecraft.world.level.block.CraftingTableBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.EnchantingTableBlock;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.FletchingTableBlock;
import net.minecraft.world.level.block.FlowerPotBlock;
import net.minecraft.world.level.block.GrindstoneBlock;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.LoomBlock;
import net.minecraft.world.level.block.ShulkerBoxBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.StonecutterBlock;
import net.minecraft.world.level.block.entity.BaseContainerBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.eventbus.api.Event;
import org.jetbrains.annotations.Nullable;
import shrinkbeyond.giant.Protection;
import shrinkbeyond.interact.Cakes;
import shrinkbeyond.interact.Fixtures;
import shrinkbeyond.interact.Hideouts;
import shrinkbeyond.interact.InnerLadder;
import shrinkbeyond.interact.Shells;
import net.minecraft.world.level.block.piston.PistonBaseBlock;
import net.minecraft.world.level.block.piston.PistonHeadBlock;
import net.minecraftforge.common.ToolActions;
import shrinkbeyond.circuit.Circuits;
import shrinkbeyond.little.LittleCart;
import shrinkbeyond.pixel.OreTrails;
import shrinkbeyond.pixel.Pixel;
import shrinkbeyond.pixel.TinyWater;
import shrinkbeyond.pixel.PixelGrid;
import shrinkbeyond.pixel.PixelLevel;
import shrinkbeyond.pixel.PixelRegion;
import shrinkbeyond.pixel.Pixels;
import shrinkbeyond.giant.Footprints;
import shrinkbeyond.size.Mushrooms;
import shrinkbeyond.size.TinySize;
import shrinkbeyond.size.TinyVoices;

/** Everything tiny players do with pixels. The client runs the same edits right away so nothing feels delayed. */
public final class PixelActions {
	private static final int UNDO_STEPS = 50;
	private static final int ALLOWED_BURST_TICKS = 40;
	/** How hungry digging one piece makes you, the same as breaking a block. */
	private static final float EXHAUSTION = 0.005F;
	/** How near what you did has to be to undo it, in blocks. Further than you can dig, as you may have stepped back to look at it. */
	private static final double UNDO_REACH = 16.0;

	private static final Map<UUID, Deque<PixelEdit>> HISTORY = new HashMap<>();
	private static final Map<UUID, Long> DIGGING_UNTIL = new HashMap<>();

	private PixelActions() {
	}

	public static void register() {
		MinecraftForge.EVENT_BUS.addListener((PlayerInteractEvent.RightClickBlock event) -> {
			boolean tiny = TinySize.isTiny(event.getEntity()) && !event.getEntity().isSpectator();
			BlockState state = event.getLevel().getBlockState(event.getPos());
			InteractionResult result = onUseBlock(event.getEntity(), event.getLevel(), event.getHand(), event.getHitVec());
			if (result != InteractionResult.PASS) {
				event.setCanceled(true);
				event.setCancellationResult(result);
			} else if (tiny && isTooBigToUse(state) || state.getBlock() instanceof FlowerPotBlock && Fixtures.isDead(event.getLevel(), event.getPos(), state)) {
				// What is in your hands still does what it does.
				event.setUseBlock(Event.Result.DENY);
				if (tiny && isStation(state)) {
					refuseStation(event.getEntity(), event.getHand());
				}
			}
		});
		MinecraftForge.EVENT_BUS.addListener((BlockEvent.BreakEvent event) -> {
			if (TinySize.isTiny(event.getPlayer()) && !canKnockOver(event.getPlayer(), event.getPos(), event.getState())) {
				event.setCanceled(true);
			}
		});
		TinyInventory.register();
		TinyDrops.register();
		HandAnimals.register();
		LittleStores.register();
		LittleBeds.register();
		Materials.register();
		MinecraftForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedOutEvent event) -> {
			Brush.forget(event.getEntity());
			HISTORY.remove(event.getEntity().getUUID());
			DIGGING_UNTIL.remove(event.getEntity().getUUID());
		});
	}

	/** Where you craft, smelt and the like. Someone tiny cannot work these, they have little ones of their own. */
	private static boolean isStation(BlockState state) {
		Block block = state.getBlock();
		return block instanceof CraftingTableBlock && !(block instanceof FletchingTableBlock) || block instanceof AbstractFurnaceBlock
			|| block instanceof StonecutterBlock || block instanceof GrindstoneBlock || block instanceof AnvilBlock || block instanceof LoomBlock
			|| block instanceof EnchantingTableBlock || block instanceof BrewingStandBlock || block instanceof CartographyTableBlock;
	}

	/** Stations, and a flower pot: its flower is as tall as a tree to someone tiny, so they cannot take it out or put one in. */
	private static boolean isTooBigToUse(BlockState state) {
		return isStation(state) || state.getBlock() instanceof FlowerPotBlock;
	}

	private static void refuseStation(Player player, InteractionHand hand) {
		boolean holding = !player.getMainHandItem().isEmpty() || !player.getOffhandItem().isEmpty();
		if (player instanceof ServerPlayer && hand == InteractionHand.MAIN_HAND && !(player.isSecondaryUseActive() && holding)) {
			player.displayClientMessage(Component.translatable("message.shrinkbeyond.too_big_to_use"), true);
		}
	}

	/** Small plants and the like break in one go, even for a tiny player. */
	public static boolean canKnockOver(Player player, BlockPos pos, BlockState state) {
		return !TinySize.isSpeck(player) && !Pixels.isMaterial(state) && !Fixtures.is(state) && state.getDestroySpeed(player.level(), pos) == 0.0F;
	}

	// Digging

	/** How long digging this piece takes, or -1 when it cannot be dug. */
	public static int digTicks(Player player, PixelGrid grid, PixelRegion region) {
		if (player.hasInfiniteMaterials()) {
			return 1;
		}
		float[] slowest = {Float.POSITIVE_INFINITY};
		// Nothing but water is nothing to dig.
		boolean[] solid = {false};
		BlockState block = player.level().getBlockState(region.pos());
		region.forEach(index -> {
			BlockState material = grid.get(index);
			if (!material.isAir() && !(TinyWater.isLiquid(material) && grid.pixel(index).isBuilt())) {
				// A lever or door is dug as quickly as it breaks, whatever the part is made of.
				material = Fixtures.is(block) ? block : material;
				solid[0] = true;
				slowest[0] = Math.min(slowest[0], material.getDestroyProgress(player, player.level(), region.pos()));
			}
		});
		return slowest[0] <= 0.0F || !solid[0] ? -1 : (int) Math.ceil(1.0F / (slowest[0] * Brush.speed(region.size())));
	}

	/** Called by the client when it finished digging a piece. */
	public static void dig(ServerPlayer player, PixelRegion region) {
		if (!region.isValid() || !player.serverLevel().isLoaded(region.pos())) {
			return;
		}
		PixelGrid grid = canWorkOn(player, region) && region.size() <= Brush.digLimit(player) ? Shells.diggable(player.level(), region.pos()) : null;
		// Asked before it is gone.
		boolean guarded = grid != null && isGuarded(player.level().getBlockState(region.pos()), grid, region);
		if (grid == null || !isFastEnough(player, digTicks(player, grid, region)) || !takeOut(player, grid, region)) {
			resend(player, region.pos());
		} else if (guarded) {
			PiglinAi.angerNearbyPiglins(player, false);
		}
	}

	/** Breaks pixels a speck bursts through while growing, as if they had dug them. */
	public static void breakOut(ServerPlayer player, PixelRegion region) {
		PixelGrid grid = Shells.diggable(player.level(), region.pos());
		if (grid != null) {
			takeOut(player, grid, region);
		}
	}

	/** Whether piglins mind this being dug: a piece of a block they guard, or of gold in one. */
	private static boolean isGuarded(BlockState block, PixelGrid grid, PixelRegion region) {
		boolean[] guarded = {block.is(BlockTags.GUARDED_BY_PIGLINS)};
		region.forEach(index -> guarded[0] |= grid.get(index).is(BlockTags.GUARDED_BY_PIGLINS));
		return guarded[0];
	}

	/** Chests, signs and the like keep being what they are, with a hole in them. */
	private static boolean takeOut(ServerPlayer player, PixelGrid grid, PixelRegion region) {
		Level level = player.level();
		BlockState state = level.getBlockState(region.pos());
		if (Fixtures.is(state)) {
			return takeApart(player, state, region);
		}
		if (Infested.burst(player, grid, region)) {
			wearDown(player, 1);
			player.causeFoodExhaustion(EXHAUSTION);
			return true;
		}
		if (!Shells.isCarvable(state)) {
			OreTrails.leave(level, region.pos());
			return remove(player, region);
		}
		BlockEntity entity = level.getBlockEntity(region.pos());
		// A locked one is locked all around.
		if (entity == null || entity instanceof BaseContainerBlockEntity container && !container.canOpen(player)) {
			return false;
		}
		HandTools.wakeBees(player, region.pos());
		List<BlockState> gone = Hideouts.dig(level, entity, region);
		if (gone.isEmpty()) {
			return false;
		}
		SoundType sound = gone.getFirst().getSoundType();
		Vec3 at = region.box().getCenter();
		TinyVoices.little(level, null, at, sound.getBreakSound(), SoundSource.BLOCKS, (sound.getVolume() + 1.0F) / 2.0F, sound.getPitch() * 0.8F);
		// A shulker box is not made of any block you could take home.
		if (!player.hasInfiniteMaterials() && !(state.getBlock() instanceof ShulkerBoxBlock)) {
			Map<Item, Long> parts = new LinkedHashMap<>();
			gone.forEach(material -> {
				if (Shells.isHive(state) && material.is(Blocks.HONEYCOMB_BLOCK)) {
					Materials.add(Items.HONEYCOMB, parts);
				} else {
					gather(player, player.getMainHandItem(), region.pos(), Pixel.natural(material), null, false, parts, new ArrayList<>());
				}
			});
			TinyDrops.drop(level, region, Materials.collect(player, parts, new HashMap<>()), player);
		}
		wearDown(player, gone.size());
		player.causeFoodExhaustion(EXHAUSTION);
		return true;
	}

	/** Levers, doors, rails and the like keep working with holes in them, as long as the working part is there. */
	private static boolean takeApart(ServerPlayer player, BlockState state, PixelRegion region) {
		ServerLevel level = player.serverLevel();
		// A door falls as one, also when its other half is on somebody else's land.
		if (state.getBlock() instanceof DoorBlock
			&& !Protection.letsChange(player, state.getValue(DoorBlock.HALF) == DoubleBlockHalf.LOWER ? region.pos().above() : region.pos().below())) {
			return false;
		}
		List<BlockState> gone = Fixtures.dig(level, region, player);
		if (gone.isEmpty()) {
			return false;
		}
		SoundType sound = gone.getFirst().getSoundType();
		Vec3 at = region.box().getCenter();
		TinyVoices.little(level, null, at, sound.getBreakSound(), SoundSource.BLOCKS, (sound.getVolume() + 1.0F) / 2.0F, sound.getPitch() * 0.8F);
		if (!player.hasInfiniteMaterials() && canCollect(player, player.getMainHandItem(), state)) {
			Map<Item, Long> parts = new LinkedHashMap<>();
			gone.forEach(material -> {
				Item piece = pieceIn(state, material);
				if (piece != null) {
					Materials.add(piece, parts);
				} else {
					Materials.gather(player, player.getMainHandItem(), region.pos(), material, parts);
				}
			});
			TinyDrops.drop(level, region, Materials.collect(player, parts, new HashMap<>()), player);
		}
		wearDown(player, gone.size());
		player.causeFoodExhaustion(EXHAUSTION);
		return true;
	}

	/** What a part of one of these gives when that is not simply what it looks like, or null. */
	@Nullable
	private static Item pieceIn(BlockState fixture, BlockState material) {
		// The handle of a lever and the sleepers of a rail.
		if ((fixture.getBlock() instanceof LeverBlock || fixture.getBlock() instanceof BaseRailBlock) && material.is(Blocks.OAK_PLANKS)) {
			return Items.STICK;
		}
		return fixture.getBlock() instanceof CampfireBlock && material.is(Blocks.COAL_BLOCK) ? Items.CHARCOAL : null;
	}

	/** Whether this is a piece that digging such a pixel out gives. */
	private static boolean isPieceOf(BlockState fixture, BlockState material, Item item) {
		Item piece = pieceIn(fixture, material);
		if (piece != null) {
			return item == piece;
		}
		Item made = Materials.madeFrom(material.getBlock());
		return made != null ? item == made : item == material.getBlock().asItem() || material.is(Blocks.STONE) && item == Items.COBBLESTONE;
	}

	/** Puts the right tiny pieces back into the holes of a lever, door, rail or the like. */
	private static boolean mendFixture(Player player, InteractionHand hand, BlockHitResult hit) {
		ItemStack held = player.getItemInHand(hand);
		if (!TinyItem.isTiny(held)) {
			return false;
		}
		PixelRegion region = PixelRegion.inFrontOf(hit, Brush.of(player));
		Level level = player.level();
		BlockState state = level.getBlockState(region.pos());
		if (!Fixtures.is(state)) {
			return false;
		}
		Item piece = TinyItem.grow(held).getItem();
		List<Integer> fitting = new ArrayList<>();
		Fixtures.missing(level, region).forEach((index, material) -> {
			if (isPieceOf(state, material, piece)) {
				fitting.add(index);
			}
		});
		if (fitting.isEmpty() || !canWorkOn(player, region)) {
			return false;
		}
		boolean free = player.hasInfiniteMaterials();
		if (!free && !TinyInventory.canPay(player, held, fitting.size())) {
			refuse(player, region, "message.shrinkbeyond.not_enough");
			return true;
		}
		SoundType sound = Fixtures.whole(state).get(fitting.getFirst()).getSoundType();
		playSound(player, region, sound, sound.getPlaceSound());
		// The client waits for the server to say where the holes are now.
		if (level instanceof ServerLevel server) {
			Fixtures.mend(server, region.pos(), fitting);
			if (!free) {
				TinyInventory.pay(player, held, fitting.size());
			}
		}
		return true;
	}

	public static boolean remove(Player player, PixelRegion region) {
		if (player.level() instanceof ServerLevel server) {
			Circuits.beforeTaking(server);
		}
		PixelLevel pixels = new PixelLevel(player.level());
		List<BlockPos> dug = new ArrayList<>(region.pixels());
		dug.removeIf(at -> pixels.pixel(at).isAir() || isWater(pixels.pixel(at)));
		if (dug.isEmpty()) {
			return false;
		}
		BlockState first = pixels.pixel(dug.getFirst()).state();
		withPistons(pixels, dug);
		PixelLevel without = new PixelLevel(player.level());
		dug.forEach(at -> without.set(at, remains(pixels.pixel(at))));
		without.updateNeighbours();
		if (!mayTakeAway(player, without)) {
			return false;
		}
		// Shears cut little string without setting it off, as with big string.
		if (player.level() instanceof ServerLevel server
			&& TinyItem.grow(player.getMainHandItem()).canPerformAction(ToolActions.SHEARS_DISARM)) {
			for (BlockPos at : dug) {
				if (pixels.pixel(at).isBuilt() && pixels.pixel(at).state().is(Blocks.TRIPWIRE)) {
					Circuits.disarm(server, PixelLevel.blockOf(at), PixelGrid.index(at.getX() & 15, at.getY() & 15, at.getZ() & 15));
				}
			}
		}
		LittleKeepsakes.digging(player, pixels, dug);
		dug.forEach(at -> pixels.set(at, remains(pixels.pixel(at))));
		if (!apply(player, region, pixels, List.of(), List.of())) {
			return false;
		}
		playSound(player, region, first.getSoundType(), first.getSoundType().getBreakSound());
		if (player instanceof ServerPlayer serverPlayer) {
			wearDown(serverPlayer, dug.size());
			serverPlayer.causeFoodExhaustion(EXHAUSTION);
		}
		return true;
	}

	/** What was wet leaves its water behind. */
	private static Pixel remains(Pixel dug) {
		return Pixel.built(dug.state().getFluidState().createLegacyBlock());
	}

	/**
	 * Whether everything that goes is this player's to take. That includes what comes off along with what they dig, like
	 * the other half of a bed or a sign on the back, which may be on somebody else's land.
	 */
	static boolean mayTakeAway(Player player, PixelLevel pixels) {
		return mayTakeAway(player, pixels, Set.of());
	}

	/** @param free pixels that may go whoever they belong to */
	static boolean mayTakeAway(Player player, PixelLevel pixels, Set<BlockPos> free) {
		Set<BlockPos> touched = new HashSet<>();
		pixels.before().forEach((at, pixel) -> {
			if (!free.contains(at) && isGone(pixel, pixels.after().get(at))) {
				touched.add(PixelLevel.blockOf(at));
			}
		});
		return touched.stream().allMatch(block -> Protection.letsChange(player, block));
	}

	private static boolean isGone(Pixel before, Pixel now) {
		return (now.isAir() || isWater(now)) && !before.isAir() && !isWater(before);
	}

	/** Digging the head of a little piston takes the piston along, as with a big one, and undoing brings back both. */
	private static void withPistons(PixelLevel pixels, List<BlockPos> dug) {
		for (BlockPos at : List.copyOf(dug)) {
			BlockState head = pixels.pixel(at).state();
			if (pixels.pixel(at).isBuilt() && head.getBlock() instanceof PistonHeadBlock) {
				Direction facing = head.getValue(PistonHeadBlock.FACING);
				BlockPos behind = at.relative(facing.getOpposite());
				BlockState base = pixels.pixel(behind).state();
				if (pixels.canChange(behind) && pixels.pixel(behind).isBuilt() && base.getBlock() instanceof PistonBaseBlock
					&& base.getValue(PistonBaseBlock.EXTENDED) && base.getValue(PistonBaseBlock.FACING) == facing && !dug.contains(behind)) {
					dug.add(behind);
				}
			}
		}
	}

	/** Whether there was time to dig this since the last one. The client only tells the server once it is done. */
	private static boolean isFastEnough(ServerPlayer player, int ticks) {
		if (ticks < 0) {
			return false;
		}
		long now = player.level().getGameTime();
		long done = DIGGING_UNTIL.getOrDefault(player.getUUID(), now - ticks) + ticks;
		// Lag can deliver several digs at once, so only a long streak of impossible digs is refused.
		if (done - now > ALLOWED_BURST_TICKS) {
			return false;
		}
		DIGGING_UNTIL.put(player.getUUID(), Math.max(now, done));
		return true;
	}

	/** A piece of a big block that came off without a player, like by a little explosion. */
	public static void dropPiece(ServerLevel level, PixelRegion region, BlockState material) {
		Item piece = Materials.pieceOf(level, region.pos(), material, null, ItemStack.EMPTY);
		if (piece != null) {
			TinyDrops.drop(level, region, List.of(TinyItem.shrink(new ItemStack(piece))));
		}
	}

	/** Drops these as tiny things where a little block was. */
	public static void dropTiny(ServerLevel level, Vec3 at, ItemStack stack) {
		ItemEntity item = new ItemEntity(level, at.x, at.y, at.z, TinyItem.shrink(stack.copy()));
		item.setDefaultPickUpDelay();
		level.addFreshEntity(item);
	}

	// Placing

	private static InteractionResult onUseBlock(Player player, Level level, InteractionHand hand, BlockHitResult hit) {
		if (player.isSpectator() || !TinySize.isTiny(player)) {
			return InteractionResult.PASS;
		}
		if (mendFixture(player, hand, hit)) {
			return InteractionResult.SUCCESS;
		}
		if (LittleDecor.use(player, hand, hit)) {
			return InteractionResult.SUCCESS;
		}
		// A click eats a mushroom, and placing one takes sneaking, the same as with a big one.
		if (Mushrooms.isMushroom(player.getItemInHand(hand)) && !player.isSecondaryUseActive()) {
			return InteractionResult.PASS;
		}
		if (HandTools.harvest(player, hand, hit)) {
			return InteractionResult.sidedSuccess(level.isClientSide);
		}
		Runnable work = HandTools.work(player, hand, hit);
		if (work != null) {
			// What opens or switches does that first, as with the tools below.
			InteractionResult used = useClickedBlock(player, level, hand, hit);
			if (used.consumesAction()) {
				return used;
			}
			work.run();
			return InteractionResult.sidedSuccess(level.isClientSide);
		}
		if (isCart(player, player.getItemInHand(hand)) && setDownCart(player, hand, hit)) {
			return InteractionResult.SUCCESS;
		}
		if (Gardening.isTool(player, player.getItemInHand(hand))) {
			// Whatever opens or switches still does that first, the same as with a normal tool.
			InteractionResult used = useClickedBlock(player, level, hand, hit);
			if (used.consumesAction()) {
				return used;
			}
			return Gardening.use(player, hand, hit) ? InteractionResult.SUCCESS : InteractionResult.PASS;
		}
		Block material = materialInHand(player, hand);
		if (material == null) {
			return InteractionResult.PASS;
		}

		// A ladder by an inner wall goes there, also on a hopper that would open otherwise.
		InnerLadder.Spot spot = material == Blocks.LADDER ? InnerLadder.spotFor(player, hit) : null;
		if (spot != null) {
			return hang(player, hand, spot) ? InteractionResult.SUCCESS : InteractionResult.FAIL;
		}

		InteractionResult used = useClickedBlock(player, level, hand, hit);
		if (used.consumesAction()) {
			return used;
		}
		boolean food = player.getItemInHand(hand).has(DataComponents.FOOD);
		if (place(player, hand, hit, material)) {
			return InteractionResult.SUCCESS;
		}
		// A carrot with nowhere to grow is eaten.
		return food ? InteractionResult.PASS : InteractionResult.FAIL;
	}

	private static boolean isCart(Player player, ItemStack held) {
		return (TinyItem.isTiny(held) || player.hasInfiniteMaterials()) && LittleCart.Kind.of(TinyItem.grow(held).getItem()) != null;
	}

	/** Puts a tiny minecart on the little rail that was clicked. */
	private static boolean setDownCart(Player player, InteractionHand hand, BlockHitResult hit) {
		PixelRegion region = PixelRegion.lookedAt(hit, 1);
		if (!canWorkOn(player, region) || !LittleCart.place(player.level(), region.first(), player.getItemInHand(hand))) {
			return false;
		}
		if (!player.hasInfiniteMaterials()) {
			player.getItemInHand(hand).shrink(1);
		}
		SoundType sound = Blocks.RAIL.defaultBlockState().getSoundType();
		playSound(player, region, sound, sound.getPlaceSound());
		return true;
	}

	/** What the thing in this hand is placed as, or null when it cannot be placed tiny. */
	@Nullable
	private static Block materialInHand(Player player, InteractionHand hand) {
		if (LittleStores.isFullBigBox(player.getItemInHand(hand)) || LittleKeepsakes.isTooBig(player.getItemInHand(hand))) {
			return null;
		}
		Block block = TinyItem.blockOf(player.getItemInHand(hand));
		// Some are wet by default, but go down dry, see LittleBlocks.
		return block != null && Pixels.canBuildWith(block.defaultBlockState().trySetValue(BlockStateProperties.WATERLOGGED, false)) ? block : null;
	}

	/** Doors, chests and buttons still work like normal, the same way the game itself checks them first. */
	private static InteractionResult useClickedBlock(Player player, Level level, InteractionHand hand, BlockHitResult hit) {
		boolean holding = !player.getMainHandItem().isEmpty() || !player.getOffhandItem().isEmpty();
		if (player.isSecondaryUseActive() && holding) {
			return InteractionResult.PASS;
		}
		BlockState state = level.getBlockState(hit.getBlockPos());
		if (isTooBigToUse(state)) {
			return InteractionResult.PASS;
		}
		ItemInteractionResult withItem = state.useItemOn(player.getItemInHand(hand), level, player, hand, hit);
		if (withItem.consumesAction()) {
			return withItem.result();
		}
		return withItem == ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION && hand == InteractionHand.MAIN_HAND
			? state.useWithoutItem(level, player, hit)
			: InteractionResult.PASS;
	}

	/** Looking into deep water there is no block to click, so what floats is put down from here. */
	static boolean setAfloat(Player player, InteractionHand hand) {
		Vec3 to = player.getEyePosition().add(player.getViewVector(1.0F).scale(player.blockInteractionRange()));
		Block block = materialInHand(player, hand);
		return block != null && block.asItem() instanceof PlaceOnWaterBlockItem && onWater(player, to) != null
			&& place(player, hand, new BlockHitResult(to, Direction.UP, BlockPos.containing(to), false), block);
	}

	/** Above the first poured water on the way to a spot. The look goes right through it, as that water is no block. */
	@Nullable
	private static PixelRegion onWater(Player player, Vec3 to) {
		Vec3 from = player.getEyePosition();
		Vec3 way = to.subtract(from);
		int steps = Math.max(1, (int) Math.ceil(way.length() * PixelGrid.SIZE * 4));
		for (int i = 0; i <= steps; i++) {
			Vec3 spot = from.add(way.scale((double) i / steps));
			double top = TinyWater.top(player.level(), spot);
			if (!Double.isNaN(top)) {
				return PixelRegion.of(BlockPos.containing(spot.x * PixelGrid.SIZE, Math.ceil(top * PixelGrid.SIZE - 1.0E-6), spot.z * PixelGrid.SIZE));
			}
		}
		return null;
	}

	private static boolean place(Player player, InteractionHand hand, BlockHitResult hit, Block block) {
		PixelLevel pixels = new PixelLevel(player.level());
		PixelRegion region = PixelRegion.lookedAt(hit, 1);
		Pixel clicked = pixels.pixel(region.first());
		BlockState more = LittleBlocks.withOneMore(clicked, block, hit.getDirection(), player);
		if (more == null) {
			more = LittleBlocks.onOneMoreSide(pixels, region.first(), block, null, player);
		}
		// Scaffolding clicked onto scaffolding goes to the end of it, which may be further than you can reach.
		boolean extending = block == Blocks.SCAFFOLDING && clicked.isBuilt() && clicked.state().is(block);
		// A block put on a flame goes where the flame is, as with big fire.
		if (more == null && !extending && !(clicked.state().getBlock() instanceof BaseFireBlock)) {
			// A shulker box goes down one at a time, each with its own insides, and so do banners, hives and the like.
			boolean one = block instanceof ShulkerBoxBlock || LittleKeepsakes.comesBackAsItWas(block.defaultBlockState());
			region = PixelRegion.inFrontOf(hit, Pixel.built(block.defaultBlockState()).isWhole() && !one ? Brush.of(player) : 1);
			// Half a slab or a few candles in that place take one more, whatever was clicked beside them.
			more = region.size() > 1 ? null : LittleBlocks.withOneMore(pixels.pixel(region.first()), block, null, player);
			if (more == null && region.size() == 1) {
				more = LittleBlocks.onOneMoreSide(pixels, region.first(), block, hit.getDirection().getOpposite(), player);
			}
		}
		PixelRegion afloat = block.asItem() instanceof PlaceOnWaterBlockItem ? onWater(player, hit.getLocation()) : null;
		if (afloat != null) {
			region = afloat;
		}
		if (!canWorkOn(player, region)) {
			return refuse(player, region, null);
		}
		if (extending) {
			BlockPos end = endOfScaffolding(player, hit.getDirection(), pixels, region.first());
			if (end == null || !Protection.letsChange(player, PixelLevel.blockOf(end))) {
				return refuse(player, region, null);
			}
			region = PixelRegion.of(end);
		}

		int needed;
		if (more != null) {
			needed = 1;
			pixels.set(region.first(), Pixel.built(more));
		} else {
			needed = fill(player, hit, block, pixels, region);
		}
		// The other half of a bed or door may be on somebody else's land.
		if (needed == 0 || !pixels.blocks().stream().allMatch(changed -> Protection.letsChange(player, changed)) || !isFree(player.level(), pixels.after())) {
			return refuse(player, region, null);
		}

		ItemStack held = player.getItemInHand(hand);
		boolean free = player.hasInfiniteMaterials();
		if (!free && !TinyInventory.canPay(player, held, needed)) {
			return refuse(player, region, "message.shrinkbeyond.not_enough");
		}
		List<ItemStack> price = free ? List.of() : TinyInventory.price(player, held, needed);
		List<ItemStack> emptied = TinyInventory.emptied(price);
		ItemStack used = held.copyWithCount(1);
		if (!apply(player, region, pixels, price, emptied)) {
			return refuse(player, region, null);
		}
		// Only what was put down just now, as a wide brush also covers what was standing there already.
		for (BlockPos at : region.pixels()) {
			Pixel now = pixels.after().get(at);
			if (now != null && now.isBuilt() && now.state().getBlock() != pixels.before().get(at).state().getBlock()) {
				PixelRegion put = PixelRegion.of(at);
				LittleStores.placed(player.level(), put, used);
				LittleSigns.placed(player, put);
				LittleKeepsakes.placed(player.level(), put, used);
			}
		}
		if (block instanceof CarvedPumpkinBlock && player.level() instanceof ServerLevel level) {
			region.pixels().forEach(at -> LittleGolems.build(level, at, player));
		}
		if (!free) {
			TinyInventory.pay(player, held, needed);
			TinyInventory.handBack(player, hand, emptied);
		}
		SoundType sound = block.defaultBlockState().getSoundType();
		playSound(player, region, sound, sound.getPlaceSound());
		return true;
	}

	/**
	 * Up the tower, or from the top out the way you face, as with big scaffolding. Sneaking goes by the side clicked.
	 * Null when there is no room at the end.
	 */
	@Nullable
	private static BlockPos endOfScaffolding(Player player, Direction face, PixelLevel pixels, BlockPos from) {
		Direction way = player.isSecondaryUseActive() ? face : face == Direction.UP ? player.getDirection() : Direction.UP;
		BlockPos at = from.relative(way);
		for (int out = 0; out < 7 && pixels.canChange(at); at = at.relative(way)) {
			Pixel there = pixels.pixel(at);
			if (!there.isBuilt() || !there.state().is(Blocks.SCAFFOLDING)) {
				return there.isAir() || isWater(there) ? at : null;
			}
			if (way.getAxis().isHorizontal()) {
				out++;
			}
		}
		return null;
	}

	/** Hangs a ladder inside a block that stays what it is. */
	public static boolean hang(Player player, InteractionHand hand, InnerLadder.Spot spot) {
		PixelRegion region = PixelRegion.of(spot.pixel());
		if (!canWorkOn(player, region)) {
			return refuse(player, region, null);
		}
		ItemStack held = player.getItemInHand(hand);
		boolean free = player.hasInfiniteMaterials();
		if (!free && !TinyInventory.canPay(player, held, 1)) {
			return refuse(player, region, "message.shrinkbeyond.not_enough");
		}
		SoundType sound = Blocks.LADDER.defaultBlockState().getSoundType();
		playSound(player, region, sound, sound.getPlaceSound());
		// There is nothing to guess ahead for the client, the server makes the ladder.
		if (!player.level().isClientSide) {
			InnerLadder.hang(player.level(), spot);
			if (!free) {
				TinyInventory.pay(player, held, 1);
			}
		}
		return true;
	}

	/** Fills the empty pixels of a region and returns how many blocks that takes, or 0 when it is not possible. */
	private static int fill(Player player, BlockHitResult hit, Block block, PixelLevel pixels, PixelRegion region) {
		List<BlockPos> empty = new ArrayList<>(region.pixels());
		empty.removeIf(at -> !pixels.canChange(at) || !pixels.pixel(at).isAir() && !isWater(pixels.pixel(at))
			&& !(pixels.pixel(at).state().getBlock() instanceof BaseFireBlock));
		int count = empty.size();
		// A hole in a big block is mended with more of that block, from the bottom up where it is sand.
		while (empty.removeIf(at -> mend(pixels, at, block))) {
			continue;
		}
		int price = count + (count - empty.size()) * (Materials.perPixel(block) - 1);
		for (BlockPos at : empty) {
			if (!LittleBlocks.putUp(pixels, at, LittleBlocks.turned(block, player, hit, pixels, at))) {
				return 0;
			}
		}
		return price;
	}

	/** Puts a piece back where the big block had one like it, whatever is left around it. */
	private static boolean mend(PixelLevel pixels, BlockPos at, Block block) {
		Pixel lost = pixels.lost(at, block);
		// Sand over a hole falls into it first.
		if (lost == null || block instanceof FallingBlock && pixels.canChange(at.below()) && pixels.pixel(at.below()).isAir()) {
			return false;
		}
		pixels.set(at, lost);
		return true;
	}

	/** A drop of water makes way for what is put there, and is not dug. */
	private static boolean isWater(Pixel pixel) {
		return pixel.isBuilt() && TinyWater.isLiquid(pixel.state());
	}

	/** Whether nobody stands where these pixels go. */
	private static boolean isFree(Level level, Map<BlockPos, Pixel> pixels) {
		AABB space = null;
		for (Map.Entry<BlockPos, Pixel> pixel : pixels.entrySet()) {
			// Scaffolding never gets in the way of whoever is not on top of it.
			if (!pixel.getValue().collision().isEmpty() && !pixel.getValue().state().is(Blocks.SCAFFOLDING)) {
				AABB box = pixel.getValue().collision().bounds().move(pixel.getKey());
				space = space == null ? box : space.minmax(box);
			}
		}
		if (space == null) {
			return true;
		}
		double size = 1.0 / PixelGrid.SIZE;
		return level.isUnobstructed(null, Shapes.create(new AABB(space.getMinPosition().scale(size), space.getMaxPosition().scale(size))));
	}

	private static boolean refuse(Player player, PixelRegion region, @Nullable String message) {
		if (player instanceof ServerPlayer serverPlayer) {
			if (message != null) {
				player.displayClientMessage(Component.translatable(message), true);
			}
			resend(serverPlayer, region.pos());
		}
		return false;
	}

	// Shared

	static boolean canWorkOn(Player player, PixelRegion region) {
		Level level = player.level();
		return TinySize.isTiny(player)
			&& !TinySize.isSpeck(player)
			&& player.isAlive()
			&& player.mayBuild()
			&& !player.isSpectator()
			&& !level.isOutsideBuildHeight(region.pos())
			&& canReach(player, region)
			&& Protection.letsChange(player, region.pos());
	}

	static boolean canReach(Player player, PixelRegion region) {
		return region.box().distanceToSqr(player.getEyePosition()) <= Math.pow(player.blockInteractionRange() + 0.15, 2);
	}

	/** @param back what the player is handed for what they spent, which undoing takes back again */
	private static boolean apply(Player player, PixelRegion region, PixelLevel pixels, List<ItemStack> spent, List<ItemStack> back) {
		Set<BlockPos> dug = withOtherHalves(pixels);
		pixels.updateNeighbours();
		if (!mayTakeAway(player, pixels)) {
			return false;
		}
		Map<BlockPos, LittleDetails> details = player.level().isClientSide ? Map.of() : LittleDetails.of(player.level(), pixels.before().keySet());
		if (!pixels.write()) {
			return false;
		}
		if (player instanceof ServerPlayer serverPlayer) {
			hear(serverPlayer, region, pixels);
			List<BlockState> gone = new ArrayList<>();
			List<ItemStack> gained = new ArrayList<>();
			Map<Item, Long> parts = new LinkedHashMap<>();
			pixels.before().forEach((at, pixel) -> {
				if (isGone(pixel, pixels.after().get(at))) {
					gone.add(pixel.state());
					if (!player.hasInfiniteMaterials()) {
						gather(serverPlayer, serverPlayer.getMainHandItem(), PixelLevel.blockOf(at), pixel, details.get(at), !dug.contains(at), parts, gained);
					}
				}
			});
			Map<Item, Long> change = new HashMap<>();
			Materials.collect(serverPlayer, parts, change).forEach(stack -> add(gained, stack));
			TinyDrops.drop(player.level(), region, gained, player);
			back.forEach(stack -> add(gained, stack.copy()));
			// Eaten cake does not come back, or the same piece could be eaten over and over. Nor do shulker boxes.
			if (Cakes.eat(serverPlayer, gone) || LittleStores.movesBoxes(pixels)) {
				return true;
			}

			Deque<PixelEdit> history = HISTORY.computeIfAbsent(serverPlayer.getUUID(), id -> new ArrayDeque<>());
			history.push(new PixelEdit(player.level().dimension(), pixels.before(), pixels.after(), gained, change, spent, details));
			if (history.size() > UNDO_STEPS) {
				history.removeLast();
			}
		}
		return true;
	}

	/** Everything that was changed so far, with the halves of doors and the like that go along with it. */
	private static Set<BlockPos> withOtherHalves(PixelLevel pixels) {
		Set<BlockPos> dug = new HashSet<>(pixels.before().keySet());
		pixels.before().forEach((at, pixel) -> pixel.state().getOptionalValue(BlockStateProperties.DOUBLE_BLOCK_HALF)
			.ifPresent(half -> dug.add(half == DoubleBlockHalf.LOWER ? at.above() : at.below())));
		return dug;
	}

	/** Little sculk sensors notice little blocks being put down and dug. */
	private static void hear(ServerPlayer player, PixelRegion region, PixelLevel pixels) {
		Pixel put = pixels.after().values().stream().filter(now -> !now.isAir() && !isWater(now)).findFirst().orElse(null);
		Pixel changed = put != null ? put : pixels.before().values().stream().findFirst().orElse(null);
		if (changed != null) {
			Circuits.hear(player.level(), region.box().getCenter(), put != null ? GameEvent.BLOCK_PLACE : GameEvent.BLOCK_DESTROY,
				GameEvent.Context.of(player, changed.state()));
		}
	}

	/**
	 * What a player gets for one pixel with the tool they hold. A little block somebody built goes into the items right
	 * away. A piece of a bigger block is only a part of an item, see {@link Materials}.
	 *
	 * @param cameOff whether it only lost its hold, which takes no tool, as at normal size
	 */
	private static void gather(
		ServerPlayer player, ItemStack tool, BlockPos pos, Pixel pixel, @Nullable LittleDetails details, boolean cameOff, Map<Item, Long> parts, List<ItemStack> items
	) {
		boolean loose = cameOff && pixel.isBuilt();
		if (!loose && !canCollect(player, tool, pixel.state())) {
			return;
		}
		if (!pixel.isBuilt()) {
			Materials.gather(player, tool, pos, pixel.state(), parts);
			return;
		}
		Materials.ofBuilt(player.serverLevel(), pos, pixel.state(), loose ? null : player, loose ? ItemStack.EMPTY : TinyItem.grow(tool))
			.forEach(stack -> add(items, details == null ? stack : details.named(stack)));
	}

	private static void add(List<ItemStack> stacks, ItemStack more) {
		for (ItemStack stack : stacks) {
			if (ItemStack.isSameItemSameComponents(stack, more)) {
				stack.grow(more.getCount());
				return;
			}
		}
		stacks.add(more);
	}

	private static boolean canCollect(Player player, ItemStack tool, BlockState material) {
		// A giant's bare hand gets stone too, see GiantHand. A tool that broke on this very block is no longer in the hand.
		return player.hasCorrectToolForDrops(material) || player.getMainHandItem().isEmpty()
			&& !TinyItem.isTooBigFor(player, tool) && tool.isCorrectToolForDrops(material);
	}

	/** A tiny tool is worth about one pixel of a normal tool, which a whole block wears down by about 8. */
	private static void wearDown(ServerPlayer player, int pixels) {
		ItemStack tool = player.getMainHandItem();
		if (tool.has(DataComponents.TOOL) && (TinyItem.isTiny(tool) || player.getRandom().nextInt(512) < pixels)) {
			tool.hurtAndBreak(1, player, EquipmentSlot.MAINHAND);
		}
	}

	private static void playSound(Player player, PixelRegion region, SoundType type, SoundEvent sound) {
		Vec3 at = region.box().getCenter();
		float pitch = region.size() >= 4 ? 0.6F : 0.8F;
		TinyVoices.little(player.level(), player, at, sound, SoundSource.BLOCKS, (type.getVolume() + 1.0F) / 2.0F, type.getPitch() * pitch);
	}

	/** Puts the real block back on a client that guessed wrong. */
	private static void resend(ServerPlayer player, BlockPos pos) {
		player.connection.send(new ClientboundBlockUpdatePacket(player.level(), pos));
		BlockEntity entity = player.level().getBlockEntity(pos);
		if (entity != null && entity.getUpdatePacket() != null) {
			player.connection.send(entity.getUpdatePacket());
		}
	}

	public static void undo(ServerPlayer player) {
		Level level = player.level();
		if (!player.isAlive() || player.isSpectator() || !player.mayBuild()) {
			return;
		}
		Deque<PixelEdit> history = HISTORY.get(player.getUUID());
		PixelEdit edit = history == null ? null : history.peek();
		if (edit == null || edit.dimension() != level.dimension() || !edit.after().keySet().stream().map(PixelLevel::blockOf).allMatch(level::isLoaded)) {
			player.displayClientMessage(Component.translatable("message.shrinkbeyond.nothing_to_undo"), true);
			return;
		}
		if (!edit.before().keySet().iterator().next().getCenter().scale(1.0 / PixelGrid.SIZE).closerThan(player.position(), UNDO_REACH)) {
			player.displayClientMessage(Component.translatable("message.shrinkbeyond.too_far_to_undo"), true);
			return;
		}
		if (!isFree(level, edit.before())) {
			player.displayClientMessage(Component.translatable("message.shrinkbeyond.in_the_way"), true);
			return;
		}

		history.pop();
		Circuits.beforeTaking(player.serverLevel());
		PixelLevel pixels = new PixelLevel(level);
		// Somebody else may have changed the same pixels since then.
		boolean same = edit.after().entrySet().stream().allMatch(pixel -> pixels.canChange(pixel.getKey()) && pixels.pixel(pixel.getKey()) == pixel.getValue());
		edit.before().forEach(pixels::set);
		// What was put on it since then comes off, which may be on somebody else's land. And what held the old things may be gone.
		PixelLevel without = new PixelLevel(level);
		edit.before().forEach(without::set);
		without.updateNeighbours();
		if (!same || !pixels.blocks().stream().allMatch(block -> Protection.letsChange(player, block)) || !mayTakeAway(player, without)
			|| edit.before().entrySet().stream().anyMatch(old -> isGone(old.getValue(), without.pixel(old.getKey()))
				|| old.getValue().isBuilt() && !old.getValue().state().canSurvive(without, old.getKey()))) {
			player.displayClientMessage(Component.translatable("message.shrinkbeyond.nothing_to_undo"), true);
			return;
		}
		// What the dig dropped may be picked up by now, or still lie there.
		AABB around = new AABB(PixelLevel.blockOf(edit.before().keySet().iterator().next())).inflate(4.0);
		if (!player.hasInfiniteMaterials()
			&& edit.gained().stream().anyMatch(stack -> TinyDrops.count(player, around, stack) + TinyInventory.count(player, stack) < stack.getCount())) {
			player.displayClientMessage(Component.translatable("message.shrinkbeyond.not_enough"), true);
			return;
		}
		// A sign that only turned or got wet keeps what is written on it now.
		List<BlockPos> returned = edit.details().keySet().stream()
			.filter(at -> !edit.after().get(at).state().is(edit.before().get(at).state().getBlock())).toList();
		if (!Support.settle(level, pixels, player)) {
			return;
		}
		returned.forEach(at -> edit.details().get(at).putBack(level, at));
		if (!player.hasInfiniteMaterials()) {
			edit.gained().forEach(stack -> TinyDrops.take(player, around, stack, stack.getCount() - TinyInventory.take(player, stack, stack.getCount())));
			Materials.takeBack(player, edit.parts());
			TinyInventory.give(player, edit.spent());
		}
	}

	/**
	 * A normal sized player broke a block of pixels. One with nothing missing comes back as itself. One that was dug into
	 * comes back with its holes, when the whole block would have come back as itself. Otherwise it gives its usual drop,
	 * less often the more is missing. What is only little things gives those back, or with silk touch all of it at once.
	 */
	public static void breakAll(ServerPlayer player, BlockPos pos, PixelGrid grid, Map<Integer, LittleDetails> details, ItemStack tool) {
		ServerLevel level = player.serverLevel();
		PixelGrid natural = grid.natural();
		// A giant's footprint is only pressed down, nothing is missing from it.
		BlockState trodden = Footprints.before(level, pos, grid);
		BlockState whole = trodden != null ? trodden : grid.untouched(pos);
		BlockState block = whole != null ? whole : natural.mainMaterial();
		boolean collects = !block.isAir() && canCollect(player, tool, block);
		// With silk touch, what is built on something like a slab stays on it.
		boolean together = collects && trodden == null && (whole == null || grid.hasBuildings() && hasSilkTouch(level, tool))
			&& DugBlock.isItself(Block.getDrops(block, level, pos, null, player, tool), block);
		if (whole != null && !together) {
			if (collects) {
				Block.dropResources(whole, level, pos, null, player, tool);
			}
			giveBack(player, tool, pos, grid, details, true, material -> false);
		} else if (block.isAir() ? hasSilkTouch(level, tool) : together) {
			Block.popResource(level, pos, DugBlock.of(level, pos, block, grid, details));
		} else {
			if (collects && level.random.nextFloat() < DugBlock.left(block, natural, pos)) {
				Block.dropResources(block, level, pos, null, player, tool);
			}
			// Pieces of something else that somebody put in there are not part of the block.
			Set<BlockState> own = block.isAir() ? Set.of() : DugBlock.whole(block, pos).counts().keySet();
			giveBack(player, tool, pos, grid, details, !block.isAir(), material -> !own.contains(material));
		}
	}

	/**
	 * What is left of a block of pixels that something other than a player broke, like a giant or a creeper: what a player
	 * would get from it, except that nothing needs a tool, as with any block broken that way.
	 */
	public static List<ItemStack> leftBy(ServerLevel level, BlockPos pos, PixelGrid grid, Map<Integer, LittleDetails> details) {
		PixelGrid natural = grid.natural();
		BlockState trodden = Footprints.before(level, pos, grid);
		BlockState whole = trodden != null ? trodden : grid.untouched(pos);
		BlockState block = whole != null ? whole : natural.mainMaterial();
		List<ItemStack> usual = block.isAir() ? List.of() : Block.getDrops(block, level, pos, null);
		if (whole == null && DugBlock.isItself(usual, block)) {
			return List.of(DugBlock.of(level, pos, block, grid, details));
		}

		List<ItemStack> items = new ArrayList<>();
		if (!usual.isEmpty() && (whole != null || level.random.nextFloat() < DugBlock.left(block, natural, pos))) {
			usual.forEach(stack -> add(items, stack));
		}
		Set<BlockState> own = block.isAir() ? Set.of() : DugBlock.whole(block, pos).counts().keySet();
		for (int i = 0; i < PixelGrid.VOLUME; i++) {
			Pixel pixel = grid.pixel(i);
			if (pixel.isBuilt()) {
				addBuilt(level, pos, pixel, details.get(i), items);
			} else if (whole == null && !pixel.isAir() && !own.contains(pixel.state())) {
				Item piece = Materials.pieceOf(level, pos, pixel.state(), null, ItemStack.EMPTY);
				if (piece != null) {
					add(items, TinyItem.shrink(new ItemStack(piece)));
				}
			}
		}
		return inStacks(items);
	}

	/** The little blocks built in here, as items. */
	public static List<ItemStack> builtIn(ServerLevel level, BlockPos pos, PixelGrid grid, Map<Integer, LittleDetails> details) {
		List<ItemStack> items = new ArrayList<>();
		for (int i = 0; i < PixelGrid.VOLUME; i++) {
			if (grid.pixel(i).isBuilt()) {
				addBuilt(level, pos, grid.pixel(i), details.get(i), items);
			}
		}
		return inStacks(items);
	}

	private static void addBuilt(ServerLevel level, BlockPos pos, Pixel pixel, @Nullable LittleDetails special, List<ItemStack> items) {
		Materials.ofBuilt(level, pos, pixel.state(), null, ItemStack.EMPTY).forEach(stack -> add(items, special == null ? stack : special.named(stack)));
	}

	private static List<ItemStack> inStacks(List<ItemStack> items) {
		List<ItemStack> stacks = new ArrayList<>();
		for (ItemStack item : items) {
			while (!item.isEmpty()) {
				stacks.add(item.split(item.getMaxStackSize()));
			}
		}
		return stacks;
	}

	/**
	 * Little blocks built in it come back one by one, and so do natural pixels of the materials asked for.
	 *
	 * @param cameOff whether the little blocks only lost the bigger one they were on
	 */
	private static void giveBack(
		ServerPlayer player, ItemStack tool, BlockPos pos, PixelGrid grid, Map<Integer, LittleDetails> details, boolean cameOff, Predicate<BlockState> too
	) {
		List<ItemStack> items = new ArrayList<>();
		Map<Item, Long> parts = new LinkedHashMap<>();
		for (int i = 0; i < PixelGrid.VOLUME; i++) {
			Pixel pixel = grid.pixel(i);
			if (!pixel.isAir() && (pixel.isBuilt() || too.test(pixel.state()))) {
				gather(player, tool, pos, pixel, details.get(i), cameOff, parts, items);
			}
		}
		Materials.collect(player, parts, new HashMap<>()).forEach(stack -> add(items, stack));
		inStacks(items).forEach(stack -> Block.popResource(player.level(), pos, stack));
	}

	private static boolean hasSilkTouch(Level level, ItemStack tool) {
		return EnchantmentHelper.getItemEnchantmentLevel(level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.SILK_TOUCH), tool) > 0;
	}
}
