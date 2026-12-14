package shrinkbeyond.little;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import shrinkbeyond.circuit.Hidden;
import shrinkbeyond.size.TinySize;

/** What there is to see of a little block of TNT that burns. The one that goes off is as big as any, in the hidden world. */
public class LittleTnt extends PrimedTnt {
	private static final Map<PrimedTnt, LittleTnt> SHOWN = new HashMap<>();

	public LittleTnt(EntityType<? extends LittleTnt> type, Level level) {
		super(type, level);
	}

	/** Shows the one that burns in the hidden world with its middle here, or only moves it when it is there already. */
	public static void show(PrimedTnt burning, Hidden.Place place) {
		ServerLevel level = place.level();
		Vec3 at = place.at().subtract(0.0, 0.5 * TinySize.TINY_SCALE, 0.0);
		LittleTnt tnt = SHOWN.get(burning);
		boolean there = tnt != null && !tnt.isRemoved() && tnt.level() == level;
		if (!there) {
			// Nobody is close enough to see it, and it does not burn down either.
			if (!level.isPositionEntityTicking(BlockPos.containing(at))) {
				return;
			}
			if (tnt != null) {
				tnt.discard();
			}
			tnt = Littles.TNT.get().create(level, EntitySpawnReason.TRIGGERED);
			tnt.setBlockState(burning.getBlockState());
			SHOWN.put(burning, tnt);
		}
		tnt.setFuse(burning.getFuse());
		tnt.setPos(at);
		if (!there) {
			level.addFreshEntity(tnt);
		}
	}

	/** Takes those away that went off. */
	public static void clear() {
		SHOWN.entrySet().removeIf(entry -> {
			if (entry.getKey().isRemoved()) {
				entry.getValue().discard();
			}
			return entry.getKey().isRemoved();
		});
	}

	/** Forgets all of them, with the world they were in. */
	public static void forget() {
		SHOWN.clear();
	}

	/** It falls and burns in the hidden world. */
	@Override
	public void tick() {
	}

	@Override
	public boolean isPickable() {
		return false;
	}
}
