package shrinkbeyond.little;

import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.decoration.Cushion;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.CushionItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import shrinkbeyond.giant.Protection;
import shrinkbeyond.pixel.PixelGrid;
import shrinkbeyond.pixel.PixelLevel;
import shrinkbeyond.pixel.PixelRegion;
import shrinkbeyond.play.PixelActions;
import shrinkbeyond.play.TinyItem;
import shrinkbeyond.size.TinySize;
import shrinkbeyond.size.TinyVoices;

/** A cushion that covers one pixel, for tiny players to sit on. */
public final class LittleCushion extends Cushion {
	private static final double SCALE = TinySize.TINY_SCALE;

	@SuppressWarnings("unchecked")
	public LittleCushion(EntityType<? extends LittleCushion> type, Level level) {
		super((EntityType<Cushion>) (EntityType<?>) type, level);
	}

	public static boolean isOne(ItemStack held) {
		return TinyItem.isTiny(held) && TinyItem.grow(held).getItem() instanceof CushionItem;
	}

	/** Lays it on the pixel a tiny player clicked, as high as that is there. */
	public static boolean place(Player player, ItemStack held, BlockHitResult hit) {
		Level level = player.level();
		PixelRegion region = PixelRegion.inFrontOf(hit, 1);
		if (hit.getDirection() != Direction.UP || !player.mayBuild() || !Protection.letsChange(player, region.pos())) {
			return false;
		}
		Vec3 middle = region.box().getCenter();
		LittleCushion cushion = new LittleCushion(Littles.CUSHION.get(), level);
		cushion.snapTo(middle.x, hit.getLocation().y, middle.z, Direction.fromYRot(player.getYRot()).toYRot(), 0.0F);
		if (!cushion.survives() || !level.getEntitiesOfClass(LittleCushion.class, cushion.getBoundingBox()).isEmpty()) {
			return false;
		}
		if (level instanceof ServerLevel server) {
			EntityType.<LittleCushion>createDefaultStackConfig(server, TinyItem.grow(held), player).apply(cushion);
			server.addFreshEntity(cushion);
			cushion.destroyIfInFire(server);
			cushion.sound(SoundEvents.CUSHION_PLACE, 0.75F, 0.8F);
			cushion.gameEvent(GameEvent.ENTITY_PLACE, player);
		}
		held.consume(1, player);
		return true;
	}

	/** Something has to hold it up, and nothing may lie on all of it. */
	@Override
	public boolean survives() {
		AABB box = this.getBoundingBox().deflate(SCALE * 1.0E-3);
		VoxelShape below = Shapes.create(new AABB(box.minX, box.minY - SCALE / 64, box.minZ, box.maxX, box.minY, box.maxZ));
		boolean held = false;
		for (BlockPos pos : BlockPos.betweenClosed(BlockPos.containing(box.minX, box.minY - SCALE / 64, box.minZ), BlockPos.containing(box.maxX, box.minY, box.maxZ))) {
			held |= Shapes.joinIsNotEmpty(below, this.level().getBlockState(pos).getShape(this.level(), pos).move(pos), BooleanOp.AND);
		}
		VoxelShape open = Shapes.create(box);
		for (VoxelShape solid : this.level().getBlockCollisions(null, box)) {
			open = Shapes.join(open, solid, BooleanOp.ONLY_FIRST);
		}
		return held && !open.isEmpty();
	}

	/** Little flames and little lava take it as well. */
	@Override
	public void destroyIfInFire(ServerLevel level) {
		super.destroyIfInFire(level);
		Vec3 middle = this.getBoundingBox().getCenter();
		BlockState in = new PixelLevel(level).getBlockState(BlockPos.containing(middle.scale(PixelGrid.SIZE)));
		if (!this.isRemoved() && (in.is(BlockTags.FIRE) || in.getFluidState().is(FluidTags.LAVA))) {
			this.hurtServer(level, this.damageSources().inFire(), 1.0F);
		}
	}

	@Override
	protected boolean canAddPassenger(Entity rider) {
		return LittleBoat.hasSeatFor(rider) && super.canAddPassenger(rider);
	}

	@Override
	public InteractionResult interact(Player player, InteractionHand hand, Vec3 location) {
		return LittleBoat.hasSeatFor(player) ? super.interact(player, hand, location) : InteractionResult.PASS;
	}

	/** Someone who grew does not stay on it. */
	@Override
	public void tick() {
		super.tick();
		if (!this.level().isClientSide() && this.getFirstPassenger() instanceof Entity rider && !LittleBoat.hasSeatFor(rider)) {
			rider.stopRiding();
		}
	}

	@Override
	public void dropItem(ServerLevel level, @Nullable Entity causedBy) {
		this.playSound(SoundEvents.CUSHION_BREAK);
		ItemStack left = new ItemStack(Items.CUSHION.pick(this.getColor()));
		Vec3 middle = this.getBoundingBox().getCenter();
		level.sendParticles(new ItemParticleOption(ParticleTypes.ITEM, ItemStackTemplate.fromNonEmptyStack(left)),
			middle.x, middle.y, middle.z, 6, SCALE / 4, SCALE / 16, SCALE / 4, 0.0);
		if (level.getGameRules().get(GameRules.ENTITY_DROPS) && !(causedBy instanceof Player player && player.hasInfiniteMaterials())) {
			left.set(DataComponents.CUSTOM_NAME, this.getCustomName());
			PixelActions.dropTiny(level, middle, left);
		}
	}

	@Override
	public ItemStack getPickResult() {
		return TinyItem.shrink(super.getPickResult());
	}

	@Override
	public void playSound(SoundEvent sound, float volume, float pitch) {
		this.sound(sound, volume, pitch);
	}

	private void sound(SoundEvent sound, float volume, float pitch) {
		if (!this.isSilent()) {
			TinyVoices.little(this.level(), null, this.position(), sound, this.getSoundSource(), volume, pitch);
		}
	}
}
