package shrinkbeyond.play;

import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import shrinkbeyond.giant.Protection;
import shrinkbeyond.pixel.PixelRegion;
import shrinkbeyond.size.TinySize;
import shrinkbeyond.size.TinyVoices;

/**
 * An armour stand a sixteenth of the size. What it wears is kept at normal size, so that the game draws it, and comes
 * back as the tiny thing it was.
 */
public final class LittleStands {
	private LittleStands() {
	}

	public static boolean isLittle(ArmorStand stand) {
		return stand.getScale() <= TinySize.TINY_SCALE * 1.01;
	}

	static boolean isOne(ItemStack held) {
		return TinyItem.isTiny(held) && TinyItem.grow(held).is(Items.ARMOR_STAND);
	}

	/** Stands it where a tiny player clicked, turned towards them, as a big one is. */
	static boolean setUp(Player player, ItemStack held, BlockHitResult hit) {
		Level level = player.level();
		PixelRegion region = PixelRegion.inFrontOf(hit, 1);
		if (hit.getDirection() == Direction.DOWN || !player.mayBuild() || !Protection.letsChange(player, region.pos())) {
			return false;
		}
		AABB pixel = region.box();
		Vec3 at = new Vec3(pixel.getCenter().x, pixel.minY, pixel.getCenter().z);
		AABB space = EntityTypes.ARMOR_STAND.getDimensions().scale((float) TinySize.TINY_SCALE).makeBoundingBox(at);
		if (!level.noCollision(null, space) || !level.getEntities((Entity) null, space).isEmpty()) {
			return false;
		}
		if (level instanceof ServerLevel server) {
			ArmorStand stand = new ArmorStand(server, at.x, at.y, at.z);
			EntityType.<ArmorStand>createDefaultStackConfig(server, TinyItem.grow(held), player).apply(stand);
			stand.getAttribute(Attributes.SCALE).setBaseValue(TinySize.TINY_SCALE);
			stand.refreshDimensions();
			float turn = Mth.floor((Mth.wrapDegrees(player.getYRot() - 180.0F) + 22.5F) / 45.0F) * 45.0F;
			stand.snapTo(at.x, at.y, at.z, turn, 0.0F);
			server.addFreshEntity(stand);
			TinyVoices.little(level, null, at, SoundEvents.ARMOR_STAND_PLACE, SoundSource.BLOCKS, 0.75F, 0.8F);
			stand.gameEvent(GameEvent.ENTITY_PLACE, player);
		}
		held.consume(1, player);
		return true;
	}
}
