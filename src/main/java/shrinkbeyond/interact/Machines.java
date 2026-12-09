package shrinkbeyond.interact;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.Bee;
import net.minecraft.world.level.block.AbstractFurnaceBlock;
import net.minecraft.world.level.block.BeehiveBlock;
import net.minecraft.world.level.block.BellBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DispenserBlock;
import net.minecraft.world.level.block.EndPortalFrameBlock;
import net.minecraft.world.level.block.FlowerPotBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BellAttachType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingChangeTargetEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import org.jetbrains.annotations.Nullable;
import shrinkbeyond.size.TinySize;

/** Blocks that do something to whoever climbs in, like a lit furnace or a dispenser. */
public final class Machines {
	/** How fast a dispenser launches, in blocks per tick. Low enough that coming down does not hurt by itself. */
	private static final double LAUNCH_SIDEWAYS = 0.3;
	private static final double LAUNCH_LIFT = 0.02;
	private static final double LAUNCH_UP = 0.055;
	private static final double LAUNCH_DOWN = 0.2;
	/** How high in pixels the top of a head has to get to hit a bell: just what a jump from the ground below reaches. */
	private static final double CLAPPER = 2.9;
	private static final double BEE_SIGHT = 48.0;

	private static final Set<UUID> IN_A_BELL = new HashSet<>();

	private Machines() {
	}

	public static void register(IEventBus bus) {
		furnaces();
		dispensers();
		hives();
		lanterns();
		// Climb over the rim to sit in the soil. The ledge around the middle is the way back out.
		TinyShapes.gaps(state -> state.getBlock() instanceof FlowerPotBlock, state -> without(
			TinyShapes.normal(state), TinyShapes.box(6, 5, 6, 10, 6, 10), TinyShapes.box(7, 4, 7, 9, 6, 9)
		));
		// Two pixels deep, with a ledge to get out again.
		TinyShapes.room(state -> state.is(Blocks.END_PORTAL_FRAME) && !state.getValue(EndPortalFrameBlock.HAS_EYE), state -> without(
			TinyShapes.normal(state), TinyShapes.box(5, 12, 5, 11, 13, 11), TinyShapes.box(6, 11, 6, 10, 13, 10)
		));
		// The bell itself is hollow from below.
		TinyShapes.gaps(state -> state.is(Blocks.BELL), state -> without(
			TinyShapes.normal(state), TinyShapes.box(5, 4, 5, 11, 6, 11), TinyShapes.box(6, 4, 6, 10, 12, 10)
		));
		// The horns on top are solid, so what is between them is a real dip. Standing in it is stepping on the shrieker.
		TinyShapes.gaps(state -> state.is(Blocks.SCULK_SHRIEKER), state -> shrieker());

		MinecraftForge.EVENT_BUS.addListener((TickEvent.PlayerTickEvent.Pre event) -> {
			// Before the tick, because the server guesses ahead during it and then puts the player back.
			if (event.player instanceof ServerPlayer player && !player.isSpectator()) {
				tick(player);
			}
		});
		MinecraftForge.EVENT_BUS.addListener((LivingEvent.LivingJumpEvent event) -> {
			// Jumping with the head already up in a bell.
			if (event.getEntity() instanceof ServerPlayer player && IN_A_BELL.contains(player.getUUID())) {
				BlockPos bell = bellAround(player);
				if (bell != null) {
					ring(player, bell);
				}
			}
		});
		MinecraftForge.EVENT_BUS.addListener((LivingChangeTargetEvent event) -> {
			if (event.getEntity() instanceof Bee && event.getNewTarget() instanceof ServerPlayer player && isInHive(player)) {
				event.setCanceled(true);
			}
		});
		MinecraftForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedOutEvent event) -> IN_A_BELL.remove(event.getEntity().getUUID()));
	}

	private static void furnaces() {
		// Each mouth is where the fire shows. The inside glows like embers while it burns.
		TinyShapes.room(state -> state.is(Blocks.FURNACE), state -> front(
			state.getValue(AbstractFurnaceBlock.FACING),
			TinyShapes.box(2, 1, 2, 14, 8, 14),
			TinyShapes.box(3, 1, 0, 13, 3, 2),
			TinyShapes.box(4, 3, 0, 12, 4, 2),
			TinyShapes.box(5, 4, 0, 11, 5, 2)
		), state -> embers(state, Blocks.COBBLESTONE.defaultBlockState()));
		// A low door under the grate, which keeps its bars.
		TinyShapes.room(state -> state.is(Blocks.BLAST_FURNACE), state -> front(
			state.getValue(AbstractFurnaceBlock.FACING),
			TinyShapes.box(2, 1, 2, 14, 8, 14),
			TinyShapes.box(5, 1, 0, 10, 5, 2),
			TinyShapes.box(5, 5, 0, 6, 8, 2),
			TinyShapes.box(7, 5, 0, 8, 8, 2),
			TinyShapes.box(9, 5, 0, 10, 8, 2)
		), state -> embers(state, Blocks.SMOOTH_STONE.defaultBlockState()));
		TinyShapes.room(state -> state.is(Blocks.SMOKER), state -> front(
			state.getValue(AbstractFurnaceBlock.FACING),
			TinyShapes.box(2, 1, 2, 14, 7, 14),
			TinyShapes.box(3, 1, 0, 13, 6, 2)
		), state -> embers(state, Blocks.DARK_OAK_PLANKS.defaultBlockState()));
	}

	private static BlockState embers(BlockState furnace, BlockState cold) {
		return furnace.getValue(AbstractFurnaceBlock.LIT) ? Blocks.MAGMA_BLOCK.defaultBlockState() : cold;
	}

	private static void dispensers() {
		TinyShapes.room(state -> state.is(Blocks.DISPENSER), state -> {
			Direction facing = state.getValue(DispenserBlock.FACING);
			return switch (facing) {
				case UP -> TinyShapes.carve(TinyShapes.box(6, 15, 6, 10, 16, 10), TinyShapes.box(7, 14, 7, 9, 16, 9));
				case DOWN -> TinyShapes.carve(TinyShapes.box(2, 1, 2, 14, 8, 14), TinyShapes.box(6, 0, 6, 10, 1, 10));
				default -> front(
					facing,
					TinyShapes.box(2, 4, 2, 14, 12, 14),
					TinyShapes.box(7, 4, 0, 9, 8, 2),
					TinyShapes.box(6, 5, 0, 10, 7, 2)
				);
			};
		}, state -> Blocks.COBBLESTONE.defaultBlockState());
		TinyShapes.room(state -> state.is(Blocks.DROPPER), state -> {
			Direction facing = state.getValue(DispenserBlock.FACING);
			return switch (facing) {
				case UP -> TinyShapes.carve(TinyShapes.box(5, 15, 6, 11, 16, 10), TinyShapes.box(6, 14, 7, 10, 16, 9));
				case DOWN -> TinyShapes.carve(TinyShapes.box(2, 1, 2, 14, 8, 14), TinyShapes.box(5, 0, 6, 11, 1, 10));
				default -> front(
					facing,
					TinyShapes.box(2, 4, 2, 14, 12, 14),
					TinyShapes.box(7, 4, 0, 9, 5, 2),
					TinyShapes.box(6, 5, 0, 10, 6, 2),
					TinyShapes.box(5, 6, 0, 11, 7, 2)
				);
			};
		}, state -> Blocks.COBBLESTONE.defaultBlockState());
	}

	private static void hives() {
		// Both holes of a nest open into the same room, the lower one at floor height.
		TinyShapes.room(state -> state.is(Blocks.BEE_NEST), state -> front(
			state.getValue(BeehiveBlock.FACING),
			TinyShapes.box(2, 1, 2, 14, 13, 14),
			TinyShapes.box(11, 1, 0, 14, 4, 2),
			TinyShapes.box(2, 9, 0, 5, 12, 2)
		), state -> Blocks.HONEYCOMB_BLOCK.defaultBlockState());
		TinyShapes.room(state -> state.is(Blocks.BEEHIVE), state -> front(
			state.getValue(BeehiveBlock.FACING),
			TinyShapes.box(2, 4, 2, 14, 13, 14),
			TinyShapes.box(6, 4, 0, 10, 6, 2)
		), state -> Blocks.HONEYCOMB_BLOCK.defaultBlockState());
	}

	/** One pane of glass on the south side is missing. */
	private static void lanterns() {
		Function<BlockState, VoxelShape> lantern = state -> {
			int floor = state.getValue(LanternBlock.HANGING) ? 2 : 1;
			return without(TinyShapes.normal(state), TinyShapes.box(6, floor, 6, 10, floor + 5, 11));
		};
		TinyShapes.room(state -> state.is(Blocks.LANTERN), lantern, state -> Blocks.SHROOMLIGHT.defaultBlockState());
		TinyShapes.room(state -> state.is(Blocks.SOUL_LANTERN), lantern, state -> Blocks.SEA_LANTERN.defaultBlockState());
	}

	/** A full block hollowed out, drawn with its front to the north and then turned. */
	private static VoxelShape front(Direction facing, VoxelShape... holes) {
		return TinyShapes.turn(TinyShapes.carve(holes), facing);
	}

	private static VoxelShape without(VoxelShape shape, VoxelShape... holes) {
		for (VoxelShape hole : holes) {
			shape = Shapes.join(shape, hole, BooleanOp.ONLY_FIRST);
		}
		return shape;
	}

	private static VoxelShape shrieker() {
		VoxelShape corner = Shapes.or(TinyShapes.box(1, 8, 1, 5, 15, 2), TinyShapes.box(1, 8, 1, 2, 15, 5));
		VoxelShape shape = TinyShapes.box(0, 0, 0, 16, 8, 16);
		for (Direction direction : Direction.Plane.HORIZONTAL) {
			shape = Shapes.or(shape, TinyShapes.turn(corner, direction));
		}
		return shape;
	}

	/** The block the middle of someone is in, which is where they have climbed into. */
	private static BlockPos around(Entity entity) {
		return BlockPos.containing(entity.getX(), entity.getY() + entity.getBbHeight() / 2, entity.getZ());
	}

	private static boolean isInHive(ServerPlayer player) {
		return TinySize.isTiny(player) && player.level().getBlockState(around(player)).getBlock() instanceof BeehiveBlock;
	}

	private static void tick(ServerPlayer player) {
		if (!TinySize.isTiny(player)) {
			IN_A_BELL.remove(player.getUUID());
			return;
		}
		BlockPos pos = around(player);
		BlockState state = player.level().getBlockState(pos);

		if (state.getBlock() instanceof AbstractFurnaceBlock && TinyShapes.isRoom(state) && state.getValue(AbstractFurnaceBlock.LIT)) {
			burn(player);
		}
		if (state.getBlock() instanceof BeehiveBlock) {
			calmBees(player);
		}
		// An eye put in while someone sat in the socket lifts them on top of it.
		if (state.is(Blocks.END_PORTAL_FRAME) && state.getValue(EndPortalFrameBlock.HAS_EYE) && !player.level().noCollision(player)) {
			player.teleportTo(player.getX(), pos.getY() + 1.0, player.getZ());
		}

		BlockPos bell = bellAround(player);
		if (bell == null) {
			IN_A_BELL.remove(player.getUUID());
		} else if (IN_A_BELL.add(player.getUUID())) {
			ring(player, bell);
		}
	}

	private static void burn(ServerPlayer player) {
		if (!player.fireImmune() && !player.hasEffect(MobEffects.FIRE_RESISTANCE)) {
			player.igniteForSeconds(1.0F);
		}
		player.hurt(player.damageSources().inFire(), 1.0F);
	}

	/** Bees that were already after someone give up once they are in a hive. */
	private static void calmBees(ServerPlayer player) {
		player.level()
			.getEntitiesOfClass(Bee.class, player.getBoundingBox().inflate(BEE_SIGHT), bee -> bee.getTarget() == player || player.getUUID().equals(bee.getPersistentAngerTarget()))
			.forEach(Bee::stopBeingAngry);
	}

	/** The bell someone has their head in, or null. */
	@Nullable
	private static BlockPos bellAround(ServerPlayer player) {
		Vec3 head = player.position().add(0.0, player.getBbHeight(), 0.0);
		BlockPos pos = BlockPos.containing(head);
		if (!player.level().getBlockState(pos).is(Blocks.BELL)) {
			return null;
		}
		Vec3 pixel = head.subtract(Vec3.atLowerCornerOf(pos)).scale(16.0);
		boolean under = pixel.x > 5 && pixel.x < 11 && pixel.z > 5 && pixel.z < 11;
		return under && pixel.y >= CLAPPER && pixel.y <= 12.5 ? pos : null;
	}

	private static void ring(ServerPlayer player, BlockPos pos) {
		BlockState state = player.level().getBlockState(pos);
		Direction facing = state.getValue(BellBlock.FACING);
		BellAttachType attached = state.getValue(BellBlock.ATTACHMENT);
		// A bell on a wall swings across its bar, the others the way they face.
		Direction swing = attached == BellAttachType.FLOOR || attached == BellAttachType.CEILING ? facing : facing.getClockWise();
		if (((BellBlock) state.getBlock()).attemptToRing(player, player.level(), pos, swing)) {
			player.awardStat(Stats.BELL_RING);
		}
	}

	/** Called when a dispenser or dropper goes off: whoever is inside leaves the same way as its items. */
	public static void shootOut(ServerLevel level, BlockPos pos, BlockState state) {
		if (!TinyShapes.isRoom(state)) {
			return;
		}
		Direction facing = state.getValue(DispenserBlock.FACING);
		for (ServerPlayer player : level.getEntitiesOfClass(ServerPlayer.class, new AABB(pos), found -> TinySize.isTiny(found) && around(found).equals(pos))) {
			double outside = 0.5 + player.getBbWidth() / 2 + 0.001;
			Vec3 bottom = Vec3.atBottomCenterOf(pos);
			Vec3 mouth = switch (facing) {
				case UP -> bottom.add(0.0, 1.001, 0.0);
				case DOWN -> bottom.add(0.0, -player.getBbHeight() - 0.001, 0.0);
				default -> bottom.add(facing.getStepX() * outside, 4.0 / 16, facing.getStepZ() * outside);
			};
			// Blocked in front, they stay where they are.
			if (!level.noCollision(player, player.getDimensions(player.getPose()).makeBoundingBox(mouth))) {
				continue;
			}
			player.teleportTo(mouth.x, mouth.y, mouth.z);
			player.setDeltaMovement(switch (facing) {
				case UP -> new Vec3(0.0, LAUNCH_UP, 0.0);
				case DOWN -> new Vec3(0.0, -LAUNCH_DOWN, 0.0);
				default -> new Vec3(facing.getStepX() * LAUNCH_SIDEWAYS, LAUNCH_LIFT, facing.getStepZ() * LAUNCH_SIDEWAYS);
			});
			// Sends the speed to the player's own game.
			player.hurtMarked = true;
		}
	}
}
