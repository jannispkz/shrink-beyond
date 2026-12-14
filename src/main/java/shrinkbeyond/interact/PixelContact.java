package shrinkbeyond.interact;

import java.util.HashSet;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.InsideBlockEffectApplier;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BubbleColumnBlock;
import net.minecraft.world.level.block.WebBlock;
import net.minecraft.world.level.block.CactusBlock;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.FarmlandBlock;
import net.minecraft.world.level.block.HoneyBlock;
import net.minecraft.world.level.block.MagmaBlock;
import net.minecraft.world.level.block.NetherPortalBlock;
import net.minecraft.world.level.block.PowderSnowBlock;
import net.minecraft.world.level.block.SlimeBlock;
import net.minecraft.world.level.block.SweetBerryBushBlock;
import net.minecraft.world.level.block.WitherRoseBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.EntityCollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.event.TickEvent;
import org.jetbrains.annotations.Nullable;
import shrinkbeyond.giant.Protection;
import shrinkbeyond.pixel.Pixel;
import shrinkbeyond.pixel.PixelBlock;
import shrinkbeyond.pixel.PixelBlockEntity;
import shrinkbeyond.pixel.PixelGrid;
import shrinkbeyond.pixel.PixelLevel;
import shrinkbeyond.pixel.Pixels;
import shrinkbeyond.play.LittlePortals;
import shrinkbeyond.play.Support;
import shrinkbeyond.play.TinyItem;
import shrinkbeyond.size.TinySize;

/**
 * What pixels do to a body that stands on them or is in them: slime bounces, ice slides, magma burns and so on. For
 * tiny players and tiny items every pixel is a block of its own. Anything bigger only feels what a whole block of
 * pixels is made of, so a dug block of ice stays slippery but one little cactus does not sting a cow.
 * <p>
 * Little slime and honey that someone built are as big to them as real ones are at normal size, and act like it: an
 * equal bounce and a slow slide. Pieces dug out of a big block stay that big block, which bounces tiny players higher
 * and can be climbed.
 * <p>
 * How someone moves is decided by their own game, so everything here reads only the pixels, which both sides know.
 */
public final class PixelContact {
	/** How far under the feet something still counts as being stood on, in blocks. */
	private static final double UNDER = 1.0E-4;
	/** The same for something that only has to be touched, like a cactus. */
	private static final double TOUCH = 1.0E-4;
	/** Whether someone was on soul pixels the last time they were looked at. */
	private static final String ON_SOULS = "shrinkbeyond.on_souls";

	private PixelContact() {
	}

	static void register() {
		// The game only looks at Soul Speed again when someone enters another block, but pixels are smaller than that.
		TickEvent.PlayerTickEvent.Post.BUS.addListener(event -> {
			if (event.player() instanceof ServerPlayer player && TinySize.isTiny(player)) {
				BlockState on = movementState(player);
				boolean souls = on != null && on.is(BlockTags.SOUL_SPEED_BLOCKS);
				if (souls != player.getPersistentData().getBooleanOr(ON_SOULS, false)) {
					player.getPersistentData().putBoolean(ON_SOULS, souls);
					EnchantmentHelper.runLocationChangedEffects(player.level(), player);
				}
			}
		});
	}

	private static BlockState air() {
		return Blocks.AIR.defaultBlockState();
	}

	/** The pixel at a spot counted in pixels, or null when the block there is not made of them. */
	@Nullable
	private static Pixel pixel(BlockGetter level, BlockPos at) {
		return level.getBlockEntity(PixelLevel.blockOf(at)) instanceof PixelBlockEntity pixels
			? pixels.grid().pixel(at.getX() & 15, at.getY() & 15, at.getZ() & 15)
			: null;
	}

	private static BlockPos pixelAt(Vec3 at) {
		return BlockPos.containing(at.scale(PixelGrid.SIZE));
	}

	/** Every pixel a box reaches into. */
	private static Iterable<BlockPos> pixelsIn(AABB box) {
		return BlockPos.betweenClosed(
			BlockPos.containing(box.minX * PixelGrid.SIZE, box.minY * PixelGrid.SIZE, box.minZ * PixelGrid.SIZE),
			BlockPos.containing(box.maxX * PixelGrid.SIZE, box.maxY * PixelGrid.SIZE, box.maxZ * PixelGrid.SIZE)
		);
	}

	/** A box of a pixel's own shape, where it really is. */
	private static AABB inWorld(AABB box, BlockPos pixel) {
		double size = 1.0 / PixelGrid.SIZE;
		return new AABB(
			(pixel.getX() + box.minX) * size, (pixel.getY() + box.minY) * size, (pixel.getZ() + box.minZ) * size,
			(pixel.getX() + box.maxX) * size, (pixel.getY() + box.maxY) * size, (pixel.getZ() + box.maxZ) * size
		);
	}

	/** The pixel that holds someone tiny up, the one nearest their middle when there are several. Null for none. */
	@Nullable
	private static Pixel holding(BlockGetter level, Entity entity) {
		BlockPos at = holdingAt(level, entity);
		return at == null ? null : pixel(level, at);
	}

	/** Where that pixel is. */
	@Nullable
	private static BlockPos holdingAt(BlockGetter level, Entity entity) {
		AABB body = entity.getBoundingBox();
		AABB under = new AABB(body.minX, body.minY - UNDER, body.minZ, body.maxX, body.minY, body.maxZ);
		BlockPos nearest = null;
		double best = Double.MAX_VALUE;
		for (BlockPos at : pixelsIn(under)) {
			Pixel pixel = pixel(level, at);
			if (pixel == null || pixel.isAir()) {
				continue;
			}
			double x = (at.getX() + 0.5) / PixelGrid.SIZE - entity.getX();
			double z = (at.getZ() + 0.5) / PixelGrid.SIZE - entity.getZ();
			double distance = x * x + z * z;
			if (distance < best && pixel.collision().toAabbs().stream()
				.map(box -> inWorld(box, at))
				.anyMatch(box -> box.maxY <= body.minY + 1.0E-5 && box.intersects(under))) {
				nearest = at.immutable();
				best = distance;
			}
		}
		return nearest;
	}

	/** What someone standing on this block of pixels stands on, or air. */
	private static BlockState under(BlockGetter level, BlockPos pos, Entity entity) {
		if (!TinySize.fitsInTinyPlaces(entity)) {
			return level.getBlockEntity(pos) instanceof PixelBlockEntity pixels ? pixels.grid().material() : air();
		}
		Pixel pixel = holding(level, entity);
		return pixel == null ? air() : pixel.state();
	}

	/**
	 * The pixels that decide how someone moves, like the block below them does for the game, or null when there are no
	 * pixels there.
	 */
	@Nullable
	public static BlockState movementState(Entity entity) {
		Level level = entity.level();
		if (!TinySize.fitsInTinyPlaces(entity)) {
			BlockPos pos = entity.getBlockPosBelowThatAffectsMyMovement();
			if (!(level.getBlockEntity(pos) instanceof PixelBlockEntity pixels)) {
				return null;
			}
			return pixels.grid().material();
		}
		Pixel held = entity.onGround() ? holding(level, entity) : null;
		if (held != null) {
			return held.state();
		}
		// In the air it is what is half a block of their own size below, as it is at normal size.
		Pixel below = pixel(level, pixelAt(entity.position().subtract(0.0, 0.500001 / PixelGrid.SIZE, 0.0)));
		return below == null ? null : below.state();
	}

	/** What someone is up to their ankles in: soul sand and honey are not quite full height. */
	private static BlockState feetIn(Entity entity) {
		if (!TinySize.fitsInTinyPlaces(entity)) {
			return Pixels.material(entity.level(), entity.blockPosition());
		}
		Pixel pixel = pixel(entity.level(), pixelAt(entity.position()));
		return pixel == null ? air() : pixel.state();
	}

	/** How fast the ground lets someone go, given what the game made of it without the pixels. */
	public static float speedFactor(Entity entity, float usual) {
		float factor = feetIn(entity).getBlock().getSpeedFactor();
		if (factor != 1.0F) {
			return factor;
		}
		BlockState on = movementState(entity);
		return on == null || on.getBlock().getSpeedFactor() == 1.0F ? usual : on.getBlock().getSpeedFactor();
	}

	/** The same for jumping. */
	public static float jumpFactor(Entity entity, float usual) {
		float factor = feetIn(entity).getBlock().getJumpFactor();
		if (factor != 1.0F) {
			return factor;
		}
		BlockState on = movementState(entity);
		return on == null || on.getBlock().getJumpFactor() == 1.0F ? usual : on.getBlock().getJumpFactor();
	}

	/** How slippery a block of pixels is for whoever is on it. */
	public static float friction(LevelReader level, BlockPos pos, @Nullable Entity entity) {
		BlockState on;
		if (entity == null || !TinySize.fitsInTinyPlaces(entity)) {
			on = level.getBlockEntity(pos) instanceof PixelBlockEntity pixels ? pixels.grid().material() : air();
		} else {
			on = movementState(entity);
		}
		return on == null || on.isAir() ? Blocks.STONE.getFriction() : on.getFriction(level, pos, entity);
	}

	/** Lets a block do to someone what it does to whoever is in it, at once. */
	public static void touch(BlockState state, Level level, BlockPos pos, Entity entity) {
		InsideBlockEffectApplier.StepBasedCollector effects = new InsideBlockEffectApplier.StepBasedCollector();
		state.entityInside(level, pos, entity, effects, true);
		effects.applyAndClear(entity);
	}

	/** Someone walks on a block of pixels. */
	public static void stepOn(Level level, BlockPos pos, Entity entity) {
		BlockState on = under(level, pos, entity);
		Block block = on.getBlock();
		if (block instanceof SlimeBlock || block instanceof MagmaBlock) {
			block.stepOn(level, pos, on, entity);
		} else if (block instanceof CactusBlock) {
			// The top stings as well, and a whole pixel of it is not something anyone gets into.
			touch(on, level, pos, entity);
		}
	}

	/** Slime and honey take the harm out of a fall. False for everything else, after little farmland got trampled. */
	public static boolean fallOn(Level level, BlockPos pos, Entity entity, double distance) {
		BlockState on = under(level, pos, entity);
		if (on.getBlock() instanceof FarmlandBlock && level instanceof ServerLevel server && TinySize.fitsInTinyPlaces(entity)) {
			trample(server, entity, distance);
		}
		if (!(on.getBlock() instanceof SlimeBlock || on.getBlock() instanceof HoneyBlock)) {
			return false;
		}
		on.getBlock().fallOn(level, on, pos, entity, distance);
		return true;
	}

	/**
	 * The game's trampling at the size of whoever lands: the same odds for a fall as far for their size, and only by what
	 * is as bulky for its size as it takes at normal size.
	 */
	private static void trample(ServerLevel level, Entity entity, double distance) {
		double scale = TinySize.scaleOf(entity);
		double width = entity.getBbWidth() / scale;
		if (TinySize.isSpeck(entity) || !(entity instanceof LivingEntity) || width * width * entity.getBbHeight() / scale <= 0.512F
			|| !(entity instanceof Player || ForgeEventFactory.getMobGriefingEvent(level, entity))
			|| level.getRandom().nextFloat() >= distance / scale - 0.5) {
			return;
		}
		BlockPos at = holdingAt(level, entity);
		if (at == null || entity instanceof Player player && !Protection.letsChange(player, PixelLevel.blockOf(at))) {
			return;
		}
		PixelLevel pixels = new PixelLevel(level);
		pixels.set(at, Pixel.built(Blocks.DIRT.defaultBlockState()));
		if (!Support.settle(level, pixels, entity instanceof Player player ? player : null)) {
			return;
		}
		// Dirt is a little taller than farmland, so whoever stands there has to come up.
		AABB dirt = inWorld(Shapes.block().bounds(), at);
		for (Entity there : level.getEntities((Entity) null, dirt, other -> true)) {
			there.teleportRelative(0.0, dirt.maxY - there.getY(), 0.0);
		}
	}

	/** How much of a fall comes back as a bounce for whoever landed on this block, or less than nothing for the usual. */
	public static double bounciness(Entity entity, Block on) {
		Block under = on;
		if (on instanceof PixelBlock) {
			Pixel pixel = TinySize.fitsInTinyPlaces(entity) ? holding(entity.level(), entity) : null;
			under = pixel == null ? under(entity.level(), entity.getOnPosLegacy(), entity).getBlock() : pixel.state().getBlock();
			if (pixel != null && pixel.isBuilt()) {
				// The game's own bounce, which little slime and beds are the right size for.
				return usual(entity, under);
			}
		}
		if (under instanceof SlimeBlock) {
			double higher = Bounces.bounciness(entity);
			if (higher > 0.0) {
				return higher;
			}
		}
		// What is left of a big bed or anything else that has been dug into is no longer springy, only slime is.
		return under == on ? -1.0 : under instanceof SlimeBlock ? usual(entity, under) : 0.0;
	}

	private static double usual(Entity entity, Block block) {
		return block.getBounceRestitution() * (entity instanceof LivingEntity ? 1.0 : 0.8);
	}

	/** Someone is in a block of pixels, and may be up against a cactus, standing in a campfire and so on. */
	public static void inside(Level level, BlockPos pos, Entity entity) {
		if (!(level.getBlockEntity(pos) instanceof PixelBlockEntity pixels)) {
			return;
		}
		if (!TinySize.fitsInTinyPlaces(entity)) {
			BlockState material = pixels.grid().material();
			if (material.getBlock() instanceof CactusBlock) {
				touch(material, level, pos, entity);
			}
			return;
		}
		AABB body = entity.getBoundingBox();
		AABB near = body.inflate(TOUCH);
		AABB in = body.deflate(1.0E-7);
		// Each thing once, however many of its pixels they are in, as a big block would.
		Set<Block> felt = new HashSet<>();
		// A column of bubbles, and whether this is the top of it.
		BlockState column = null;
		boolean top = false;
		for (BlockPos at : pixelsIn(near)) {
			if (!PixelLevel.blockOf(at).equals(pos)) {
				continue;
			}
			Pixel pixel = pixels.grid().pixel(at.getX() & 15, at.getY() & 15, at.getZ() & 15);
			BlockState state = pixel.state();
			Block block = state.getBlock();
			if (block instanceof HoneyBlock && pixel.isBuilt() && in.intersects(inWorld(Shapes.block().bounds(), at)) && felt.add(block)) {
				slide(at, entity);
				continue;
			}
			if (block instanceof BubbleColumnBlock && pixel.isBuilt() && in.intersects(inWorld(Shapes.block().bounds(), at))) {
				column = state;
				top |= new PixelLevel(level).pixel(at.above()).isAir();
				continue;
			}
			if (block instanceof NetherPortalBlock && in.intersects(inWorld(Shapes.block().bounds(), at)) && felt.add(block)) {
				LittlePortals.enter(entity, at.immutable());
				continue;
			}
			if (!(block instanceof CactusBlock || block instanceof CampfireBlock || block instanceof WitherRoseBlock
				|| block instanceof SweetBerryBushBlock || block instanceof PowderSnowBlock || block instanceof WebBlock && pixel.isBuilt())) {
				continue;
			}
			// A cactus only has to be touched, the others have to be stood in.
			AABB reach = block instanceof CactusBlock ? near : in;
			if (!reach.intersects(inWorld(Shapes.block().bounds(), at)) || !felt.add(block)) {
				continue;
			}
			if (block instanceof WebBlock) {
				// Not the way a big web holds someone tiny, but the way it holds someone of its size.
				boolean weaving = entity instanceof LivingEntity living && living.hasEffect(MobEffects.WEAVING);
				entity.makeStuckInBlock(state, weaving ? new Vec3(0.5, 0.25, 0.5) : new Vec3(0.25, 0.05F, 0.25));
			} else if (block instanceof SweetBerryBushBlock) {
				prick(level, state, entity);
			} else if (block instanceof PowderSnowBlock) {
				sink(level, at, state, entity);
			} else {
				touch(state, level, pos, entity);
			}
		}
		if (column != null) {
			bubble(entity, pos, column.getValue(BubbleColumnBlock.DRAG_DOWN), top);
		}
	}

	/** Carried up or down by a column of little bubbles, as fast for its size as by a big one. */
	private static void bubble(Entity entity, BlockPos pos, boolean down, boolean top) {
		// The game's own way knows how small someone tiny is, but takes a tiny item for a normal one.
		if (!(entity instanceof ItemEntity)) {
			if (top) {
				entity.onAboveBubbleColumn(down, pos);
			} else {
				entity.onInsideBubbleColumn(down);
			}
			return;
		}
		double size = TinySize.TINY_SCALE;
		Vec3 movement = entity.getDeltaMovement();
		double speed = down
			? Math.max((top ? -0.9 : -0.3) * size, movement.y - 0.03 * size)
			: Math.min((top ? 1.8 : 0.7) * size, movement.y + (top ? 0.1 : 0.06) * size);
		entity.setDeltaMovement(movement.x, speed, movement.z);
		entity.resetFallDistance();
	}

	/** The game's slow slide down the side of honey, for a pixel of it. */
	private static void slide(BlockPos at, Entity entity) {
		double size = TinySize.TINY_SCALE;
		Vec3 movement = entity.getDeltaMovement();
		if (entity.onGround() || entity.getY() > (at.getY() + 0.9375) * size - 1.0E-7 || movement.y >= -0.08 * size) {
			return;
		}
		// Beside it, not above it.
		double side = 0.4375 * size + entity.getBbWidth() / 2.0;
		if (Math.abs((at.getX() + 0.5) * size - entity.getX()) + 1.0E-7 <= side
			&& Math.abs((at.getZ() + 0.5) * size - entity.getZ()) + 1.0E-7 <= side) {
			return;
		}
		double along = movement.y < -0.13 * size ? -0.05 * size / movement.y : 1.0;
		entity.setDeltaMovement(movement.x * along, -0.05 * size, movement.z * along);
		entity.resetFallDistance();
	}

	/** The game's berry bush, which tells moving from standing still by steps far bigger than tiny ones. */
	private static void prick(Level level, BlockState state, Entity entity) {
		if (!(entity instanceof LivingEntity) || entity.getType() == EntityTypes.FOX || entity.getType() == EntityTypes.BEE) {
			return;
		}
		entity.makeStuckInBlock(state, new Vec3(0.8F, 0.75, 0.8F));
		double step = 0.003 * TinySize.TINY_SCALE;
		if (!level.isClientSide() && state.getValue(SweetBerryBushBlock.AGE) > 0
			&& (Math.abs(entity.getX() - entity.xOld) >= step || Math.abs(entity.getZ() - entity.zOld) >= step)) {
			entity.hurt(level.damageSources().sweetBerryBush(), 1.0F);
		}
	}

	/** The game's powder snow, for a single pixel of it. */
	private static void sink(Level level, BlockPos at, BlockState state, Entity entity) {
		BlockState feet = feetIn(entity);
		if (!(entity instanceof LivingEntity) || feet.is(Blocks.POWDER_SNOW)) {
			entity.makeStuckInBlock(state, new Vec3(0.9F, 1.5, 0.9F));
		}
		entity.setIsInPowderSnow(true);
		if (!level.isClientSide()) {
			entity.freezeForTicks(1);
		}
		if (level instanceof ServerLevel server) {
			BlockPos block = PixelLevel.blockOf(at);
			if (entity.isOnFire() && (server.getGameRules().get(GameRules.MOB_GRIEFING) || entity instanceof Player)
				&& entity.mayInteract(server, block)) {
				PixelLevel pixels = new PixelLevel(server);
				pixels.set(at, Pixel.AIR);
				pixels.write();
			}
			entity.setSharedFlagOnFire(false);
		}
	}

	/** Leather boots climb up through powder snow, the way they do at normal size. */
	public static boolean climbsSnow(LivingEntity entity) {
		return TinySize.isTiny(entity) && feetIn(entity).is(Blocks.POWDER_SNOW) && PowderSnowBlock.canEntityWalkOnPowderSnow(entity);
	}

	/** Whether any of this armour, tiny or not, keeps the frost out. */
	public static boolean wearsWarmTinyClothes(LivingEntity entity) {
		for (EquipmentSlot slot : EquipmentSlot.values()) {
			if (slot.isArmor() && TinyItem.isTiny(entity.getItemBySlot(slot))
				&& TinyItem.grow(entity.getItemBySlot(slot)).is(ItemTags.FREEZE_IMMUNE_WEARABLES)) {
				return true;
			}
		}
		return false;
	}

	/** Whether the box reaches the side of a piece of a big honey block, which tiny players can climb. */
	static boolean touchesHoney(Level level, AABB reach) {
		for (BlockPos at : pixelsIn(reach)) {
			Pixel pixel = pixel(level, at);
			if (pixel != null && !pixel.isBuilt() && pixel.state().is(Blocks.HONEY_BLOCK) && pixel.collision().toAabbs().stream()
				.map(box -> inWorld(box, at))
				.anyMatch(box -> reach.minY < box.maxY - 1.0E-5 && reach.intersects(box))) {
				return true;
			}
		}
		return false;
	}

	private static final VoxelShape SNOW_AFTER_A_FALL = Shapes.box(0.0, 0.0, 0.0, 1.0, 0.9F, 1.0);

	/** Whether this one can stand on powder snow (1), and whether they come down on it hard (2). */
	public static int footing(CollisionContext context) {
		Entity entity = context instanceof EntityCollisionContext of ? of.getEntity() : null;
		if (entity == null || !TinySize.fitsInTinyPlaces(entity)) {
			return 0;
		}
		return (PowderSnowBlock.canEntityWalkOnPowderSnow(entity) ? 1 : 0) | (entity.fallDistance > 2.5F * TinySize.TINY_SCALE ? 2 : 0);
	}

	/**
	 * @param footing from {@link #footing}
	 * @param above whether they are above this pixel and not sneaking
	 */
	public static VoxelShape snowShape(int footing, boolean above) {
		if ((footing & 2) != 0) {
			return SNOW_AFTER_A_FALL;
		}
		return (footing & 1) != 0 && above ? Shapes.block() : Shapes.empty();
	}
}
