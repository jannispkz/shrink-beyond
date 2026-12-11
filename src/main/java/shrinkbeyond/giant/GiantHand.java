package shrinkbeyond.giant;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.GameMasterBlock;
import net.minecraft.world.level.block.IceBlock;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.player.PlayerEvent;
import shrinkbeyond.pixel.PixelBlock;
import shrinkbeyond.pixel.PixelBlockEntity;

/**
 * A giant's hand. Bare, it breaks stone like a basic pickaxe, and no better. What it digs out is not one block but a
 * lump the size of the hand, unless they crouch to pick out a single one.
 */
public final class GiantHand {
	/** How far from the block they aimed at a lump reaches, squared: the first size takes the blocks touching it. */
	private static final double BIG_LUMP = 1.0;
	private static final double HUGE_LUMP = 6.25;
	/** The lump takes nothing that is much harder than what they dug at, or they would get obsidian by digging dirt. */
	private static final float HARDER = 1.5F;

	/** The tool a bare hand is as good as. Made when first needed, because items come after mods. */
	private static ItemStack pickaxe;

	private GiantHand() {
	}

	public static void register() {
		MinecraftForge.EVENT_BUS.addListener((PlayerEvent.HarvestCheck event) -> {
			if (isBare(event.getEntity()) && pickaxe().isCorrectToolForDrops(event.getTargetBlock())) {
				event.setCanHarvest(true);
			}
		});
		MinecraftForge.EVENT_BUS.addListener((PlayerEvent.BreakSpeed event) -> {
			if (isBare(event.getEntity()) && event.getState().is(BlockTags.MINEABLE_WITH_PICKAXE)) {
				event.setNewSpeed(event.getNewSpeed() * pickaxe().getDestroySpeed(event.getState()));
			}
		});
	}

	private static ItemStack pickaxe() {
		if (pickaxe == null) {
			pickaxe = new ItemStack(Items.WOODEN_PICKAXE);
		}
		return pickaxe;
	}

	private static boolean isBare(Player player) {
		return GiantSize.isGiant(player) && player.getMainHandItem().isEmpty();
	}

	/** How far a lump reaches for this player, squared, or 0 for those who dig one block at a time. */
	private static double lump(Player player) {
		double scale = GiantSize.scaleOf(player);
		if (player.isShiftKeyDown() || GiantSize.isColossal(player) || scale < GiantSize.BIG * 0.99) {
			return 0.0;
		}
		return scale >= GiantSize.HUGE * 0.99 ? HUGE_LUMP : BIG_LUMP;
	}

	/**
	 * They have just dug out a block. The rest of the lump comes with it.
	 *
	 * @param aimed what was there
	 * @param held how they held it before, to notice a tool that broke on it
	 */
	public static void dug(ServerPlayer player, BlockPos middle, BlockState aimed, boolean held) {
		double reach = lump(player);
		ItemStack tool = player.getMainHandItem();
		if (reach == 0.0 || player.isSpectator() || held && tool.isEmpty()) {
			return;
		}
		ServerLevel level = player.serverLevel();
		float hardness = aimed.getDestroySpeed(level, middle);
		// Swiping at a flower or a torch does not rip out the wall behind it.
		float hardest = hardness <= 0.0F ? 0.0F : hardness + HARDER;

		int far = (int) Math.sqrt(reach);
		List<BlockPos> around = new ArrayList<>();
		for (BlockPos pos : BlockPos.betweenClosed(middle.offset(-far, -far, -far), middle.offset(far, far, far))) {
			if (!pos.equals(middle) && pos.distSqr(middle) <= reach) {
				around.add(pos.immutable());
			}
		}
		// From the top down, so that sand does not fall into what has just been cleared.
		around.sort(Comparator.comparingInt((BlockPos pos) -> -pos.getY()).thenComparingDouble(pos -> pos.distSqr(middle)));

		List<ItemStack> drops = new ArrayList<>();
		int experience = 0;
		int heard = 0;
		for (BlockPos pos : around) {
			BlockState state = level.getBlockState(pos);
			if (!comesAlong(player, pos, state, hardest)) {
				continue;
			}
			int worth = Protection.ask(player, pos);
			if (worth < 0) {
				continue;
			}
			if (heard < 6 && level.random.nextInt(4) == 0) {
				heard++;
				level.levelEvent(2001, pos, Block.getId(state));
			}
			boolean worn = !tool.isEmpty();
			experience += take(player, pos, state, tool, drops) ? worth : 0;
			// A tool that broke does not finish the lump.
			if (worn && tool.isEmpty()) {
				break;
			}
		}
		drops.forEach(stack -> Block.popResource(level, middle, stack));
		if (experience > 0) {
			aimed.getBlock().popExperience(level, middle, experience);
		}
	}

	/** Whether this block is swept up along with the one they aimed at. */
	private static boolean comesAlong(ServerPlayer player, BlockPos pos, BlockState state, float hardest) {
		ServerLevel level = player.serverLevel();
		if (state.isAir() || state.getBlock() instanceof LiquidBlock || state.getBlock() instanceof GameMasterBlock) {
			return false;
		}
		BlockState material = state;
		if (state.getBlock() instanceof PixelBlock) {
			// What friends built tiny is not swept up, only ground that was dug into or trodden down.
			if (!(level.getBlockEntity(pos) instanceof PixelBlockEntity pixels) || pixels.grid().hasBuildings()) {
				return false;
			}
			material = pixels.grid().mainMaterial();
		} else if (state.hasBlockEntity()) {
			// Chests, furnaces, signs and the like hold things. Those they have to aim at.
			return false;
		}
		float hardness = state.getBlock() instanceof PixelBlock ? material.getDestroySpeed(level, pos) : state.getDestroySpeed(level, pos);
		if (hardness < 0.0F || hardness > hardest || !player.getMainHandItem().getItem().canAttackBlock(state, level, pos, player)) {
			return false;
		}
		// What the hand or tool cannot get stays where it is, instead of being lost.
		return player.hasInfiniteMaterials() || !material.requiresCorrectToolForDrops() || player.hasCorrectToolForDrops(material);
	}

	/** Breaks one block of the lump. Returns whether they get what was in it. */
	private static boolean take(ServerPlayer player, BlockPos pos, BlockState state, ItemStack tool, List<ItemStack> drops) {
		ServerLevel level = player.serverLevel();
		BlockEntity entity = level.getBlockEntity(pos);
		boolean free = player.hasInfiniteMaterials();
		// Dug ground and melting ice see to themselves.
		boolean own = state.getBlock() instanceof PixelBlock || state.getBlock() instanceof IceBlock;
		List<ItemStack> given = free || own ? List.of() : Block.getDrops(state, level, pos, entity, player, tool);
		if (!free) {
			tool.mineBlock(level, state, pos, player);
		}
		// In creative, nothing that comes off along with it drops either.
		if (!level.setBlock(pos, state.getFluidState().createLegacyBlock(), free ? Block.UPDATE_ALL | Block.UPDATE_SUPPRESS_DROPS : Block.UPDATE_ALL)) {
			return false;
		}
		state.getBlock().destroy(level, pos, state);
		if (free) {
			return false;
		}
		if (own) {
			state.getBlock().playerDestroy(level, player, pos, state, entity, tool);
		} else {
			player.awardStat(Stats.BLOCK_MINED.get(state.getBlock()));
			given.forEach(stack -> add(drops, stack));
			state.spawnAfterBreak(level, pos, tool, false);
		}
		return true;
	}

	/** Puts the same things together, so that a lump does not fall apart into dozens of items. */
	private static void add(List<ItemStack> drops, ItemStack drop) {
		for (ItemStack kept : drops) {
			if (ItemStack.isSameItemSameComponents(kept, drop)) {
				int moved = Math.min(drop.getCount(), kept.getMaxStackSize() - kept.getCount());
				kept.grow(moved);
				drop.shrink(moved);
			}
		}
		if (!drop.isEmpty()) {
			drops.add(drop.copy());
		}
	}
}
