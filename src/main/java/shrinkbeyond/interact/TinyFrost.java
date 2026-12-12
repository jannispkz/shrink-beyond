package shrinkbeyond.interact;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FrostedIceBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.BlockSnapshot;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import shrinkbeyond.giant.Protection;
import shrinkbeyond.pixel.Pixel;
import shrinkbeyond.pixel.PixelBlockEntity;
import shrinkbeyond.pixel.PixelGrid;
import shrinkbeyond.pixel.PixelLevel;
import shrinkbeyond.pixel.PixelRegion;
import shrinkbeyond.play.Support;
import shrinkbeyond.size.TinySize;

/**
 * Frost Walker for tiny feet reaches as many pixels as the normal one reaches blocks. Poured water freezes into little
 * frosted ice, which melts again like the big kind. Big water cannot freeze in part, so the blocks within that reach
 * turn to frosted ice, which is usually just the one ahead.
 */
public final class TinyFrost {
	/** The little frosted ice that is waiting to melt a bit more, and when. */
	private static final Map<GlobalPos, Long> MELTING = new HashMap<>();

	private TinyFrost() {
	}

	static void register() {
		MinecraftForge.EVENT_BUS.addListener((TickEvent.PlayerTickEvent.Post event) -> {
			if (event.player instanceof ServerPlayer player && TinySize.isTiny(player) && !TinySize.isSpeck(player)
				&& player.onGround() && !player.isPassenger() && !player.isSpectator()) {
				walk(player);
			}
		});
		MinecraftForge.EVENT_BUS.addListener((TickEvent.ServerTickEvent.Post event) -> melt(event.getServer()));
		MinecraftForge.EVENT_BUS.addListener((ServerStoppedEvent event) -> MELTING.clear());
	}

	private static void walk(ServerPlayer player) {
		var boots = player.getItemBySlot(EquipmentSlot.FEET);
		if (!boots.isEnchanted()) {
			return;
		}
		int strength = EnchantmentHelper.getItemEnchantmentLevel(
			player.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.FROST_WALKER), boots);
		if (strength > 0) {
			// The same as the game's radius.
			int reach = Math.min(16, 2 + strength);
			freezeDrops(player, reach);
			freezeBlocks(player, reach / (double) PixelGrid.SIZE);
		}
	}

	private static void freezeDrops(ServerPlayer player, int reach) {
		ServerLevel level = player.serverLevel();
		double x = player.getX() * PixelGrid.SIZE;
		double z = player.getZ() * PixelGrid.SIZE;
		int y = Mth.floor(player.getY() * PixelGrid.SIZE + 1.0E-3) - 1;
		PixelLevel pixels = new PixelLevel(level);
		List<BlockPos> frozen = new ArrayList<>();
		for (BlockPos at : BlockPos.betweenClosed(Mth.floor(x) - reach, y, Mth.floor(z) - reach, Mth.floor(x) + reach, y, Mth.floor(z) + reach)) {
			if (Mth.square(at.getX() + 0.5 - x) + Mth.square(at.getZ() + 0.5 - z) >= reach * reach
				|| !(level.getBlockEntity(PixelLevel.blockOf(at)) instanceof PixelBlockEntity)) {
				continue;
			}
			Pixel pixel = pixels.pixel(at);
			if (pixel.isBuilt() && pixel.state().is(Blocks.WATER) && pixel.state().getFluidState().isSource()
				&& pixels.pixel(at.above()).isAir() && pixels.canChange(at) && isClear(level, at)) {
				frozen.add(at.immutable());
			}
		}
		frozen.removeIf(at -> !Protection.letsHappen(player, PixelLevel.blockOf(at)));
		if (frozen.isEmpty()) {
			return;
		}
		frozen.forEach(at -> pixels.set(at, Pixel.built(Blocks.FROSTED_ICE.defaultBlockState())));
		if (Support.settle(level, pixels, player)) {
			frozen.forEach(at -> wait(level, at, Mth.nextInt(level.random, 60, 120)));
		}
	}

	/** Whether nobody is in the water of this pixel. */
	private static boolean isClear(ServerLevel level, BlockPos pixel) {
		double size = 1.0 / PixelGrid.SIZE;
		return level.isUnobstructed(null, Shapes.create(new AABB(pixel.getX() * size, pixel.getY() * size, pixel.getZ() * size,
			(pixel.getX() + 1) * size, (pixel.getY() + 1) * size, (pixel.getZ() + 1) * size)));
	}

	private static void freezeBlocks(ServerPlayer player, double reach) {
		ServerLevel level = player.serverLevel();
		int y = Mth.floor(player.getY() - 0.5 / PixelGrid.SIZE);
		BlockState ice = Blocks.FROSTED_ICE.defaultBlockState();
		for (BlockPos pos : BlockPos.betweenClosed(
			Mth.floor(player.getX() - reach), y, Mth.floor(player.getZ() - reach),
			Mth.floor(player.getX() + reach), y, Mth.floor(player.getZ() + reach))) {
			double x = Mth.clamp(player.getX(), pos.getX(), pos.getX() + 1.0) - player.getX();
			double z = Mth.clamp(player.getZ(), pos.getZ(), pos.getZ() + 1.0) - player.getZ();
			BlockState water = level.getBlockState(pos);
			if (x * x + z * z < reach * reach && water.is(Blocks.WATER) && water.getFluidState().isSource()
				&& level.getBlockState(pos.above()).is(BlockTags.AIR) && level.isUnobstructed(ice, pos, CollisionContext.empty())
				&& !ForgeEventFactory.onBlockPlace(player, BlockSnapshot.create(level.dimension(), level, pos), Direction.UP)
				&& level.setBlockAndUpdate(pos, ice)) {
				level.gameEvent(player, GameEvent.BLOCK_PLACE, pos);
			}
		}
	}

	private static void wait(ServerLevel level, BlockPos pixel, int ticks) {
		MELTING.put(GlobalPos.of(level.dimension(), pixel), level.getGameTime() + ticks);
	}

	private static void melt(MinecraftServer server) {
		if (MELTING.isEmpty()) {
			return;
		}
		List<GlobalPos> due = new ArrayList<>();
		MELTING.forEach((spot, when) -> {
			ServerLevel level = server.getLevel(spot.dimension());
			if (level == null || level.getGameTime() >= when) {
				due.add(spot);
			}
		});
		for (GlobalPos spot : due) {
			MELTING.remove(spot);
			ServerLevel level = server.getLevel(spot.dimension());
			// What is not loaded melts at a random tick later.
			if (level != null && level.isLoaded(PixelLevel.blockOf(spot.pos()))) {
				meltOne(level, new PixelLevel(level), spot.pos(), level.random);
			}
		}
	}

	/** The game's frosted ice for one pixel: it cracks in four steps, faster at the edges and only in enough light. */
	private static void meltOne(ServerLevel level, PixelLevel pixels, BlockPos at, RandomSource random) {
		Pixel pixel = pixels.pixel(at);
		if (!pixel.isBuilt() || !pixel.state().is(Blocks.FROSTED_ICE)) {
			return;
		}
		int age = pixel.state().getValue(FrostedIceBlock.AGE);
		BlockPos block = PixelLevel.blockOf(at);
		int light = Math.max(level.getMaxLocalRawBrightness(block), level.getMaxLocalRawBrightness(block.above()));
		int beside = 0;
		for (Direction side : Direction.values()) {
			beside += pixels.pixel(at.relative(side)).state().is(Blocks.FROSTED_ICE) ? 1 : 0;
		}
		if ((random.nextInt(3) == 0 || beside < 4) && light > 10 - age) {
			BlockState next = age < FrostedIceBlock.MAX_AGE ? pixel.state().setValue(FrostedIceBlock.AGE, age + 1)
				: level.dimensionType().ultraWarm() ? Blocks.AIR.defaultBlockState() : Blocks.WATER.defaultBlockState();
			pixels.set(at, next.isAir() ? Pixel.AIR : Pixel.built(next));
			Support.settle(level, pixels, null);
			if (!next.is(Blocks.FROSTED_ICE)) {
				return;
			}
		}
		wait(level, at, Mth.nextInt(random, 20, 40));
	}

	/** Little frosted ice that nobody is waiting on, because the world was closed in between, takes up melting again. */
	public static void randomTick(ServerLevel level, BlockPos pos) {
		if (!(level.getBlockEntity(pos) instanceof PixelBlockEntity entity)
			|| entity.grid().counts().keySet().stream().noneMatch(state -> state.is(Blocks.FROSTED_ICE))) {
			return;
		}
		PixelGrid grid = entity.grid();
		BlockPos first = new PixelRegion(pos, 0, 1).first();
		for (int i = 0; i < PixelGrid.VOLUME; i++) {
			if (grid.get(i).is(Blocks.FROSTED_ICE)) {
				BlockPos at = first.offset(i & 15, i >> 8, i >> 4 & 15);
				MELTING.putIfAbsent(GlobalPos.of(level.dimension(), at), level.getGameTime() + Mth.nextInt(level.random, 20, 40));
			}
		}
	}
}
