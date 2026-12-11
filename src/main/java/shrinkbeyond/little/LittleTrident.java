package shrinkbeyond.little;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ThrownTrident;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import shrinkbeyond.depth.Depth;
import shrinkbeyond.play.TinyItem;
import shrinkbeyond.size.TinySize;

/** A thrown tiny trident. It sticks in things and comes back with Loyalty like a big one, at a sixteenth of the pace. */
public class LittleTrident extends ThrownTrident {
	private static final double SCALE = TinySize.TINY_SCALE;
	/** The big one keeps its glint to itself when it is made from saved data, which is how these start. */
	private static final EntityDataAccessor<Boolean> GLINT = SynchedEntityData.defineId(LittleTrident.class, EntityDataSerializers.BOOLEAN);

	public LittleTrident(EntityType<? extends LittleTrident> type, Level level) {
		super(type, level);
	}

	/** Throws the tiny trident a player holds. */
	static void throwBy(ServerLevel level, Player player, ItemStack stack) {
		// The game's own, with everything the trident gives it, handed on to a little one.
		ThrownTrident big = new ThrownTrident(level, player, stack);
		// Further down it is the player's own size.
		if (Depth.of(level) != null) {
			big.shootFromRotation(player, player.getXRot(), player.getYRot(), 0.0F, 2.5F, 1.0F);
			if (player.hasInfiniteMaterials()) {
				big.pickup = Pickup.CREATIVE_ONLY;
			}
			level.addFreshEntity(big);
			return;
		}
		LittleTrident trident = new LittleTrident(Littles.TRIDENT.get(), level);
		trident.load(big.saveWithoutId(new CompoundTag()));
		trident.setOwner(player);
		trident.setPos(player.getX(), player.getEyeY() - 0.1 * SCALE, player.getZ());
		trident.shootFromRotation(player, player.getXRot(), player.getYRot(), 0.0F, (float) (2.5 * SCALE), 1.0F);
		if (player.hasInfiniteMaterials()) {
			trident.pickup = Pickup.CREATIVE_ONLY;
		}
		level.addFreshEntity(trident);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder data) {
		super.defineSynchedData(data);
		data.define(GLINT, false);
	}

	@Override
	public boolean isFoil() {
		return this.entityData.get(GLINT);
	}

	@Override
	public void readAdditionalSaveData(CompoundTag tag) {
		super.readAdditionalSaveData(tag);
		this.entityData.set(GLINT, this.getPickupItemStackOrigin().hasFoil());
	}

	@Override
	protected double getDefaultGravity() {
		return super.getDefaultGravity() * SCALE;
	}

	@Override
	protected ItemStack getDefaultPickupItem() {
		return TinyItem.shrink(new ItemStack(Items.TRIDENT));
	}
}
