package shrinkbeyond.giant;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.Vec3i;
import net.minecraft.core.component.BlockTransformer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.BambooStalkBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.VegetationBlock;
import net.minecraft.world.level.block.CactusBlock;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.ChorusFlowerBlock;
import net.minecraft.world.level.block.CocoaBlock;
import net.minecraft.world.level.block.GrowingPlantHeadBlock;
import net.minecraft.world.level.block.SugarCaneBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraftforge.event.PlayLevelSoundEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.common.util.Result;
import org.jetbrains.annotations.Nullable;

/**
 * A giant's hoe, shovel and axe, and what they plant, work on a patch as wide as their punch. The block they clicked is
 * done as always, and only when that worked the rest of the patch follows, each spot by the same rules as a click of its
 * own. Crouching does the one block.
 */
public final class GiantPatch {

	/** While a patch is being done, only one in this many of its sounds is heard, or none when it is 0. */
	private static int quiet;
	/** What a player is using on a block right now, as long as it has not been used yet. */
	@Nullable
	private static ItemStack expected;

	private GiantPatch() {
	}

	static void register() {
		PlayLevelSoundEvent.BUS.addListener(GiantPatch::hush);
	}

	private static boolean hush(PlayLevelSoundEvent event) {
		return quiet > 1 && event instanceof PlayLevelSoundEvent.AtPosition && event.getLevel() instanceof ServerLevel level && level.getRandom().nextInt(quiet) != 0;
	}

	public static void expect(@Nullable ItemStack stack) {
		expected = stack;
	}

	public static boolean isExpected(ItemStack stack) {
		return expected == stack;
	}

	/** Uses an item on a block, as the game is about to, and on the rest of the patch around it. */
	public static InteractionResult use(ItemStack stack, UseOnContext context) {
		// The patch is done with the same item, and only the first use of it comes here.
		expected = null;
		if (!(context.getPlayer() instanceof ServerPlayer giant) || !giant.mayBuild() || !Crushing.isAllowed(giant.level())) {
			return stack.useOn(context);
		}
		int width = GiantHand.width(giant);
		if (width > 1 && stack.getItem() instanceof BlockItem item && isPlant(item.getBlock())) {
			return plant(giant, stack, context, item.getBlock(), width);
		}
		if (width > 1 && isTool(stack)) {
			return work(giant, stack, context, width);
		}
		return stack.useOn(context);
	}

	/** Honeycomb changes blocks too, but is used up. */
	private static boolean isTool(ItemStack stack) {
		return stack.has(DataComponents.BLOCK_TRANSFORMER) && stack.isDamageableItem();
	}

	private static boolean isPlant(Block block) {
		// Crops, stems, saplings, flowers and mushrooms are all bushes.
		return block instanceof VegetationBlock || block instanceof SugarCaneBlock || block instanceof CactusBlock || block instanceof BambooStalkBlock
			|| block instanceof CocoaBlock || block instanceof GrowingPlantHeadBlock || block instanceof ChorusFlowerBlock;
	}

	private static InteractionResult work(ServerPlayer giant, ItemStack stack, UseOnContext context, int width) {
		ServerLevel level = giant.level();
		InteractionHand hand = context.getHand();
		// Fields and paths lie flat. An axe goes by the side it was swung at, to strip a whole wall.
		Direction face = stack.is(ItemTags.AXES) ? context.getClickedFace() : Direction.UP;
		InteractionResult result = stack.useOn(context);
		ItemStack tool = giant.getItemInHand(hand);
		if (!result.consumesAction() || tool.isEmpty()) {
			return result;
		}
		// A spare does the rest, so that one swing does not wear the tool by every block of it.
		ItemStack spare = tool.copy();
		giant.setItemInHand(hand, spare);
		int done = 0;
		List<Vec3i> patch = patch(face, width);
		quiet = Math.max(1, patch.size() / 12);
		try {
			for (Vec3i offset : patch) {
				BlockPos pos = context.getClickedPos().offset(offset);
				if (!level.isLoaded(pos)) {
					continue;
				}
				ItemStack held = giant.getItemInHand(hand);
				held.setDamageValue(0);
				BlockHitResult hit = new BlockHitResult(context.getClickLocation().add(Vec3.atLowerCornerOf(offset)), context.getClickedFace(), pos, false);
				UseOnContext there = new UseOnContext(giant, hand, hit);
				if (takes(level, level.getBlockState(pos), there) && allows(giant, hand, hit) && held.useOn(there).consumesAction()) {
					done++;
				}
			}
		} finally {
			quiet = 0;
			giant.setItemInHand(hand, tool);
		}
		// As with a punch, it wears by how wide the patch is.
		if (done > 0 && !giant.hasInfiniteMaterials() && tool.isDamageableItem()) {
			tool.hurtAndBreak(Math.min(done, width - 1), giant, hand.asEquipmentSlot());
		}
		return result;
	}

	/** Whether the tool has anything to do here. Asked first, so that nothing else hears of a click on the rest. */
	private static boolean takes(ServerLevel level, BlockState state, UseOnContext context) {
		Holder<BlockTransformer> work = context.getItemInHand().get(DataComponents.BLOCK_TRANSFORMER);
		if (work != null) {
			for (BlockTransformer.BlockTransformData change : work.value().transforms()) {
				if (!change.disallowedFaces().contains(context.getClickedFace())
					&& change.blockStateProvider().value().getOptionalState(level, level.getRandom(), context.getClickedPos()) != null) {
					return true;
				}
			}
		}
		return context.getItemInHand().is(ItemTags.SHOVELS) && CampfireBlock.isLitCampfire(state);
	}

	private static InteractionResult plant(ServerPlayer giant, ItemStack stack, UseOnContext context, Block block, int width) {
		ServerLevel level = giant.level();
		InteractionHand hand = context.getHand();
		BlockPos middle = new BlockPlaceContext(context).getClickedPos();
		// Plants stand on the ground, except those that hang from above or stick to the side of a log.
		Direction face = block instanceof CocoaBlock || context.getClickedFace() == Direction.DOWN ? context.getClickedFace() : Direction.UP;
		InteractionResult result = stack.useOn(context);
		// Food that could not be planted is eaten instead, which is not planting.
		if (!result.consumesAction() || !level.getBlockState(middle).is(block)) {
			return result;
		}
		List<Vec3i> patch = patch(face, width);
		quiet = Math.max(1, patch.size() / 12);
		try {
			for (Vec3i offset : patch) {
				ItemStack held = giant.getItemInHand(hand);
				if (!(held.getItem() instanceof BlockItem item) || item.getBlock() != block) {
					break;
				}
				BlockPos target = middle.offset(offset);
				BlockHitResult hit = spot(level, giant, hand, block, target, face);
				if (hit != null && allows(giant, hand, hit)) {
					held.useOn(new UseOnContext(giant, hand, hit));
				}
			}
		} finally {
			quiet = 0;
		}
		return result;
	}

	/** The click that would plant something here, or null where it would not take. */
	@Nullable
	private static BlockHitResult spot(ServerLevel level, ServerPlayer giant, InteractionHand hand, Block block, BlockPos target, Direction face) {
		BlockPos support = target.relative(face.getOpposite());
		if (!level.isLoaded(target) || !level.isLoaded(support) || !level.mayInteract(giant, target)) {
			return null;
		}
		BlockState under = level.getBlockState(support);
		if (under.isAir() || under.canBeReplaced()) {
			return null;
		}
		BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(support).add(Vec3.atLowerCornerOf(face.getUnitVec3i()).scale(0.5)), face, support, false);
		BlockPlaceContext place = new BlockPlaceContext(giant, hand, giant.getItemInHand(hand), hit);
		if (!place.getClickedPos().equals(target) || !place.canPlace()) {
			return null;
		}
		// Checked first, because food that does not take would be eaten.
		BlockState state = block.getStateForPlacement(place);
		return state != null && state.canSurvive(level, target) && level.isUnobstructed(state, target, CollisionContext.of(giant)) ? hit : null;
	}

	/** Land claims and the like get to refuse every spot, as they would a click there. */
	private static boolean allows(ServerPlayer giant, InteractionHand hand, BlockHitResult hit) {
		if (!giant.level().mayInteract(giant, hit.getBlockPos())) {
			return false;
		}
		PlayerInteractEvent.RightClickBlock event = new PlayerInteractEvent.RightClickBlock(giant, hand, hit.getBlockPos(), hit);
		return !PlayerInteractEvent.RightClickBlock.BUS.post(event) && event.getUseItem() != Result.DENY;
	}

	/** Where the rest of a patch lies from its middle, the nearest first, as wide as a punch into that side. */
	private static List<Vec3i> patch(Direction face, int width) {
		Direction across = face.getAxis() == Direction.Axis.X ? Direction.SOUTH : Direction.EAST;
		Direction along = face.getAxis() == Direction.Axis.Y ? Direction.SOUTH : Direction.UP;
		int first = -(width - 1) / 2;
		List<Vec3i> patch = new ArrayList<>();
		for (int a = first; a < first + width; a++) {
			for (int b = first; b < first + width; b++) {
				if (a != 0 || b != 0) {
					patch.add(BlockPos.ZERO.relative(across, a).relative(along, b));
				}
			}
		}
		patch.sort(Comparator.comparingDouble(offset -> offset.distSqr(Vec3i.ZERO)));
		return patch;
	}
}
