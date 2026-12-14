package shrinkbeyond.giant;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.IntSupplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.GameMasterBlock;
import net.minecraft.world.level.block.IceBlock;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.Tags;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import org.jetbrains.annotations.Nullable;
import shrinkbeyond.pixel.PixelBlock;
import shrinkbeyond.pixel.PixelBlockEntity;

/**
 * A giant's hand. Bare, it breaks stone like a basic pickaxe, and no better. A punch is as wide and tall as a block is
 * to someone that big, and half as deep so that they can still climb out of what they dug. Whatever is in the way of it
 * gets hurt. Crouching picks out a single block, or hits a single creature.
 */
public final class GiantHand {
	/** How sharp the corners of a punched hole stay: a block with its far corners knocked off. */
	private static final double CORNERS = 4.0;
	/** The lump takes nothing that is much harder than what they dug at, or they would get obsidian by digging dirt. */
	private static final float HARDER = 1.5F;
	/** The most one punch leaves lying around of what is not ore. Beyond that it is crushed to nothing. */
	private static final int MOST_ITEMS = 64 * 64;
	private static final int PER_PART = 64;

	/** The tool a bare hand is as good as. Made when first needed, because items come after mods. */
	private static ItemStack pickaxe;
	/** When each giant's hand is ready for the next big punch. */
	private static final Map<UUID, Long> RESTING = new HashMap<>();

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
		MinecraftForge.EVENT_BUS.addListener(EventPriority.LOWEST, (AttackEntityEvent event) -> {
			// Only a hit with the whole arm behind it, as for the sweep of a sword.
			if (event.getEntity() instanceof ServerPlayer giant && event.getTarget() instanceof LivingEntity target
				&& giant.getAttackStrengthScale(0.5F) > 0.9F) {
				sweep(giant, target);
			}
		});
		MinecraftForge.EVENT_BUS.addListener((ServerStoppedEvent event) -> RESTING.clear());
		GiantPatch.register();
	}

	private static ItemStack pickaxe() {
		if (pickaxe == null) {
			pickaxe = new ItemStack(Items.WOODEN_PICKAXE);
		}
		return pickaxe;
	}

	private static boolean isBare(Player player) {
		return GiantSize.isGiant(player) && !isTool(player.getMainHandItem());
	}

	/** Whether this is something to dig with. A block or a bite to eat in the hand does not get in the way of a punch. */
	private static boolean isTool(ItemStack stack) {
		return stack.has(DataComponents.TOOL);
	}

	/** How many blocks wide and tall their punch is, 1 for those who dig one block at a time. */
	public static int width(Player player) {
		double scale = GiantSize.scaleOf(player);
		if (player.isShiftKeyDown() || player.isSpectator() || scale < GiantSize.BIG * 0.99) {
			return 1;
		}
		return (int) Math.round(Math.min(GiantSize.COLOSSAL, scale));
	}

	/** How long their hand takes to be ready for the next punch, in ticks: the bigger, the slower. */
	public static int pause(Player player) {
		int width = width(player);
		// Where giants may not break things, their hand is no slower than anyone's.
		return width <= 1 || !Crushing.isAllowed(player.level()) ? 0 : width <= 4 ? 6 : width <= 16 ? 9 : 30;
	}

	/**
	 * The blocks one punch takes.
	 *
	 * @param middle the block they aimed at
	 * @param face the side of it they hit
	 * @param feet the height of what they stand on, which a punch into a wall does not dig below
	 */
	public static List<BlockPos> hole(BlockPos middle, Direction face, int width, int feet) {
		int deep = Math.max(1, width / 2);
		// A punch into the ground also takes the bumps that stick up out of it.
		int proud = face == Direction.UP ? width / 4 : 0;
		Direction in = face.getOpposite();
		Direction across = face.getAxis() == Direction.Axis.X ? Direction.SOUTH : Direction.EAST;
		Direction along = face.getAxis() == Direction.Axis.Y ? Direction.SOUTH : Direction.UP;
		int first = -(width - 1) / 2;
		int lowest = first;
		if (along == Direction.UP && middle.getY() >= feet) {
			lowest = Math.max(first, feet - middle.getY());
		}

		List<BlockPos> hole = new ArrayList<>();
		for (int d = -proud; d < deep; d++) {
			double far = d < 0 ? 0.0 : (d + 0.5) / deep;
			for (int a = 0; a < width; a++) {
				double sideways = (a + 0.5) * 2.0 / width - 1.0;
				for (int b = 0; b < width; b++) {
					double up = (b + 0.5) * 2.0 / width - 1.0;
					if (Math.pow(Math.abs(sideways), CORNERS) + Math.pow(Math.abs(up), CORNERS) + Math.pow(far, CORNERS) <= 1.0) {
						hole.add(middle.relative(in, d).relative(across, first + a).relative(along, lowest + b));
					}
				}
			}
		}
		return hole;
	}

	/**
	 * They have just dug out a block. The rest of the punch comes with it.
	 *
	 * @param aimed what was there
	 * @param face the side they hit, or null when nobody said
	 * @param held how they held it before, to notice a tool that broke on it
	 */
	public static void dug(ServerPlayer player, BlockPos middle, BlockState aimed, @Nullable Direction face, boolean held) {
		int width = width(player);
		ItemStack tool = player.getMainHandItem();
		if (width == 1 || held && tool.isEmpty() || !Stomping.isBreaking(player)) {
			return;
		}
		ServerLevel level = player.serverLevel();
		long now = level.getGameTime();
		// One punch at a time, or holding the button down would eat the world.
		if (now < RESTING.getOrDefault(player.getUUID(), 0L)) {
			return;
		}
		// A little sooner than the pause in their own game, which the network does not keep to the tick.
		RESTING.put(player.getUUID(), now + pause(player) - 3);
		if (face == null) {
			Vec3 look = player.getLookAngle();
			face = Direction.getNearest(look.x, look.y, look.z).getOpposite();
		}
		// Grass and snow are no wall: a hand that big goes straight through them into the ground.
		if (aimed.canBeReplaced() && aimed.getFluidState().isEmpty() && level.getBlockState(middle.below()).isFaceSturdy(level, middle.below(), Direction.UP)) {
			middle = middle.below();
			aimed = level.getBlockState(middle);
			face = Direction.UP;
		}
		float hardness = aimed.getDestroySpeed(level, middle);
		// Swiping at a flower or a torch does not rip out the wall behind it.
		float hardest = hardness <= 0.0F ? 0.0F : hardness + HARDER;

		List<BlockPos> hole = hole(middle, face, width, Mth.ceil(player.getY() - 0.01));
		// From the top down, so that sand does not fall into what has just been cleared.
		BlockPos at = middle;
		hole.sort(Comparator.comparingInt((BlockPos pos) -> -pos.getY()).thenComparingDouble(pos -> pos.distSqr(at)));
		crush(player, hole);

		Punch punch = new Punch(player, middle, aimed, tool.copy(), hardest, hole.size());
		if (!player.hasInfiniteMaterials() && isTool(tool) && tool.isDamageableItem()) {
			// Wears by how wide the punch is, not by every block of it, or one swing would break anything.
			tool.hurtAndBreak(width - 1, player, EquipmentSlot.MAINHAND);
		}
		List<IntSupplier> parts = new ArrayList<>();
		for (int from = 0; from < hole.size(); from += PER_PART) {
			List<BlockPos> part = hole.subList(from, Math.min(hole.size(), from + PER_PART));
			parts.add(() -> punch.take(part));
		}
		Earthworks.start(player, false, parts, punch::finish);
	}

	/** What one punch is taking, which for the biggest goes on for a few ticks. */
	private static final class Punch {
		private final ServerPlayer player;
		private final ServerLevel level;
		private final BlockPos middle;
		private final BlockState aimed;
		/** The tool as it was when they swung. */
		private final ItemStack tool;
		private final float hardest;
		/** One in how many blocks is heard breaking. */
		private final int quiet;
		private final List<ItemStack> piles = new ArrayList<>();
		private int items;
		private int experience;

		Punch(ServerPlayer player, BlockPos middle, BlockState aimed, ItemStack tool, float hardest, int size) {
			this.player = player;
			this.level = player.serverLevel();
			this.middle = middle;
			this.aimed = aimed;
			this.tool = tool;
			this.hardest = hardest;
			this.quiet = Math.max(1, size / 12);
		}

		/** @return how much work that was, see {@link Earthworks} */
		int take(List<BlockPos> part) {
			int work = 0;
			for (BlockPos pos : part) {
				work++;
				if (!this.level.isLoaded(pos)) {
					continue;
				}
				BlockState state = this.level.getBlockState(pos);
				if (!comesAlong(this.player, this.tool, pos, state, this.hardest)) {
					continue;
				}
				int worth = Protection.ask(this.player, pos);
				if (worth < 0) {
					continue;
				}
				if (this.level.random.nextInt(this.quiet) == 0) {
					this.level.levelEvent(2001, pos, Block.getId(state));
				}
				work += Earthworks.TAKEN;
				this.experience += this.remove(pos, state) ? worth : 0;
			}
			return work;
		}

		/** Breaks one block. Returns whether they get what was in it. */
		private boolean remove(BlockPos pos, BlockState state) {
			BlockEntity entity = this.level.getBlockEntity(pos);
			boolean free = this.player.hasInfiniteMaterials();
			// Dug ground and melting ice see to themselves.
			boolean own = state.getBlock() instanceof PixelBlock || state.getBlock() instanceof IceBlock;
			boolean ore = state.is(Tags.Blocks.ORES);
			List<ItemStack> given = free || own || !ore && this.items >= MOST_ITEMS
				? List.of()
				: Block.getDrops(state, this.level, pos, entity, this.player, this.tool);
			// In creative, nothing that comes off along with it drops either.
			if (!this.level.setBlock(pos, state.getFluidState().createLegacyBlock(), free ? Block.UPDATE_ALL | Block.UPDATE_SUPPRESS_DROPS : Block.UPDATE_ALL)) {
				return false;
			}
			state.getBlock().destroy(this.level, pos, state);
			if (free) {
				return false;
			}
			if (own) {
				state.getBlock().playerDestroy(this.level, this.player, pos, state, entity, this.tool);
			} else {
				this.player.awardStat(Stats.BLOCK_MINED.get(state.getBlock()));
				given.forEach(this::add);
				state.spawnAfterBreak(this.level, pos, this.tool, false);
			}
			return true;
		}

		/** Puts the same things together, so that a punch does not fall apart into thousands of items. */
		private void add(ItemStack drop) {
			this.items += drop.getCount();
			for (int i = 0; i < this.piles.size() && !drop.isEmpty(); i++) {
				ItemStack pile = this.piles.get(i);
				if (ItemStack.isSameItemSameComponents(pile, drop)) {
					int moved = Math.min(drop.getCount(), pile.getMaxStackSize() - pile.getCount());
					pile.grow(moved);
					drop.shrink(moved);
					if (pile.getCount() >= pile.getMaxStackSize()) {
						Block.popResource(this.level, this.middle, this.piles.remove(i--));
					}
				}
			}
			if (!drop.isEmpty()) {
				this.piles.add(drop.copy());
			}
		}

		/** Leaves what the punch got, however far it got. */
		void finish() {
			this.piles.forEach(stack -> Block.popResource(this.level, this.middle, stack));
			this.piles.clear();
			if (this.experience > 0) {
				this.aimed.getBlock().popExperience(this.level, this.middle, this.experience);
			}
		}
	}

	/** Whether this block is swept up along with the one they aimed at. */
	private static boolean comesAlong(ServerPlayer player, ItemStack tool, BlockPos pos, BlockState state, float hardest) {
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
		// Ore comes out with the rock around it, whatever they hit it with, as it does when they stomp. Otherwise it would
		// be left hanging in the air.
		if (hardest > 0.0F && hardness >= 0.0F && hardness < Stomping.TOO_HARD_TO_DIG && material.is(Tags.Blocks.ORES)
			&& tool.getItem().canAttackBlock(state, level, pos, player)) {
			return true;
		}
		if (hardness < 0.0F || hardness > hardest || !tool.getItem().canAttackBlock(state, level, pos, player)) {
			return false;
		}
		// What the hand or tool cannot get stays where it is, instead of being lost.
		return player.hasInfiniteMaterials() || !material.requiresCorrectToolForDrops()
			|| (isTool(tool) ? tool : pickaxe()).isCorrectToolForDrops(material);
	}

	/** Whoever is standing where a punch comes down gets hit by it. */
	private static void crush(ServerPlayer giant, List<BlockPos> hole) {
		if (hole.isEmpty()) {
			return;
		}
		AABB box = new AABB(hole.getFirst());
		for (BlockPos pos : hole) {
			box = box.minmax(new AABB(pos));
		}
		// Standing on it counts too.
		box = box.expandTowards(0.0, 1.0, 0.0);
		Vec3 from = box.getCenter();
		for (LivingEntity victim : giant.serverLevel().getEntitiesOfClass(LivingEntity.class, box, victim -> canHit(giant, victim))) {
			hit(giant, victim, from);
		}
	}

	/** A fist that size does not stop at the one creature it was aimed at. */
	public static void sweep(ServerPlayer giant, LivingEntity target) {
		int width = width(giant);
		if (width == 1 || !Crushing.isAllowed(giant.level())) {
			return;
		}
		Vec3 from = target.position().add(0.0, target.getBbHeight() * 0.5, 0.0);
		double reach = width * 0.5;
		AABB box = AABB.ofSize(from, width, width, width);
		for (LivingEntity victim : giant.serverLevel().getEntitiesOfClass(LivingEntity.class, box, victim -> victim != target && canHit(giant, victim))) {
			if (victim.distanceToSqr(from) <= reach * reach) {
				hit(giant, victim, from);
			}
		}
	}

	private static boolean canHit(ServerPlayer giant, LivingEntity victim) {
		if (victim == giant || !victim.isAlive() || victim.isSpectator() || victim instanceof ArmorStand || giant.hasIndirectPassenger(victim)) {
			return false;
		}
		if (victim instanceof Player player && (player.isCreative() || !giant.canHarmPlayer(player) || !giant.server.isPvpAllowed())) {
			return false;
		}
		if (victim instanceof OwnableEntity pet && giant.getUUID().equals(pet.getOwnerUUID())) {
			return false;
		}
		// Someone as big as them is not just caught up in it.
		return GiantSize.height(victim) < GiantSize.height(giant) * 0.9;
	}

	/** Whatever is on the weapon counts for everyone caught, as it does for the sweep of a sword. */
	private static void hit(ServerPlayer giant, LivingEntity victim, Vec3 from) {
		ServerLevel level = giant.serverLevel();
		ItemStack weapon = giant.getWeaponItem();
		DamageSource source = giant.damageSources().playerAttack(giant);
		float damage = EnchantmentHelper.modifyDamage(level, weapon, victim, source, (float) giant.getAttributeValue(Attributes.ATTACK_DAMAGE));
		if (victim.hurt(source, damage)) {
			Vec3 away = victim.position().subtract(from);
			float knockback = EnchantmentHelper.modifyKnockback(level, weapon, victim, source, (float) giant.getAttributeValue(Attributes.ATTACK_KNOCKBACK));
			victim.knockback(0.4 + 0.1 * Math.sqrt(width(giant)) + 0.5 * knockback, -away.x, -away.z);
			victim.hurtMarked = true;
			// Being caught in it is no smash, or Wind Burst would go off once for every one of them.
			float fall = giant.fallDistance;
			giant.fallDistance = 0.0F;
			EnchantmentHelper.doPostAttackEffects(level, victim, source);
			giant.fallDistance = fall;
		}
	}
}
