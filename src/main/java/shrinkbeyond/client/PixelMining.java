package shrinkbeyond.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.TerrainParticle;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ServerboundPunchPacket;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.sounds.BlockSoundSet;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import shrinkbeyond.Sounds;
import shrinkbeyond.interact.Fixtures;
import shrinkbeyond.interact.Shells;
import shrinkbeyond.net.Network;
import shrinkbeyond.pixel.PixelGrid;
import shrinkbeyond.pixel.PixelRegion;
import shrinkbeyond.pixel.Pixels;
import shrinkbeyond.play.Brush;
import shrinkbeyond.play.PixelActions;
import shrinkbeyond.play.TinyItem;
import shrinkbeyond.size.TinySize;
import shrinkbeyond.size.TinyVoices;

/** Holding the attack button while tiny digs pixels instead of breaking the block. */
public final class PixelMining {
	/** The same wait the game has between two blocks. */
	private static final int PAUSE_TICKS = 5;

	@Nullable
	private static PixelRegion digging;
	private static int progress;
	private static int needed;
	private static int pause;
	private static int lastTick;

	private PixelMining() {
	}

	/** The piece you would dig right now, or null when you are not looking at anything that has pixels. */
	@Nullable
	public static PixelRegion target(Minecraft client) {
		return client.player == null ? null : lookedAt(client, Brush.forDigging(client.player));
	}

	@Nullable
	private static PixelRegion lookedAt(Minecraft client, int size) {
		LocalPlayer player = client.player;
		if (player == null || player.isSpectator() || !TinySize.isTiny(player) || TinySize.isSpeck(player) || !(client.hitResult instanceof BlockHitResult hit) || hit.getType() == HitResult.Type.MISS) {
			return null;
		}
		PixelRegion region = PixelRegion.lookedAt(hit, size);
		PixelGrid grid = Shells.diggable(player.level(), region.pos());
		return grid == null || grid.count() == 0 ? null : region;
	}

	public static float progress(PixelRegion region) {
		return region.equals(digging) && needed > 0 && Minecraft.getInstance().player.tickCount - lastTick <= 1 ? (float) progress / needed : 0.0F;
	}

	/** Middle click takes the block you look at in your hand, like it does for normal blocks. */
	public static boolean onPick(Minecraft client) {
		PixelRegion region = lookedAt(client, 1);
		if (region == null || Shells.isCarvable(client.level.getBlockState(region.pos())) || Fixtures.is(client.level.getBlockState(region.pos()))) {
			return false;
		}
		ItemStack block = new ItemStack(Pixels.read(client.level, region.pos()).get(region.corner()).getBlock());
		Inventory inventory = client.player.getInventory();
		int slot = inventory.findSlotMatchingItem(TinyItem.shrink(block));
		if (slot == -1) {
			slot = inventory.findSlotMatchingItem(block);
		}
		if (Inventory.isHotbarSlot(slot)) {
			inventory.setSelectedSlot(slot);
		} else if (slot != -1) {
			Network.sendToServer(new Network.PickSlot(slot));
		} else if (client.player.hasInfiniteMaterials()) {
			// What is picked off tiny blocks is a tiny block.
			ItemStack tiny = TinyItem.shrink(block);
			inventory.addAndPickItem(tiny);
			client.gameMode.handleCreativeModeItemAdd(tiny, 36 + inventory.getSelectedSlot());
		}
		return true;
	}

	/** Runs every tick the attack button is held. Returns true to keep the game from breaking the whole block. */
	public static boolean onAttack(Minecraft client) {
		LocalPlayer player = client.player;
		if (!TinySize.isTiny(player) || player.isSpectator() || !(client.hitResult instanceof BlockHitResult hit) || hit.getType() == HitResult.Type.MISS) {
			return false;
		}

		PixelRegion region = target(client);
		if (region == null) {
			digging = null;
			BlockPos pos = hit.getBlockPos();
			if (PixelActions.canKnockOver(player, pos, player.level().getBlockState(pos))) {
				return false;
			}
			player.sendOverlayMessage(TinySize.isSpeck(player)
				? Component.translatable("message.shrinkbeyond.too_small", Component.keybind("key.shrinkbeyond.right_hip"))
				: Component.translatable("message.shrinkbeyond.too_big_to_break"));
			return true;
		}

		// A fresh click is reported twice in one tick.
		if (player.tickCount == lastTick) {
			return true;
		}
		boolean held = player.tickCount == lastTick + 1;
		if (!held) {
			digging = null;
			pause = 0;
		}
		lastTick = player.tickCount;
		if (pause > 0) {
			pause--;
			return true;
		}

		PixelGrid grid = Shells.diggable(player.level(), region.pos());
		needed = PixelActions.digTicks(player, grid, region);
		player.swing(InteractionHand.MAIN_HAND, player.getMainHandItem().getAttackAnimation(), false);
		player.connection.send(ServerboundPunchPacket.INSTANCE);
		if (!region.equals(digging)) {
			digging = region;
			progress = 0;
			// With the button held down, the game takes a moment to start on the next block. Only a fresh click starts at once.
			if (held && needed != 1) {
				return true;
			}
		}
		BlockState material = materialOf(grid, region);
		if (material != null) {
			if (progress % 4 == 0) {
				knock(player, material, region);
			}
			if (needed != 1) {
				chip((ClientLevel) player.level(), material, region, hit.getDirection());
			}
		}
		if (needed >= 0 && ++progress >= needed) {
			finish(player, grid, region);
		}
		return true;
	}

	private static void finish(LocalPlayer player, PixelGrid grid, PixelRegion region) {
		burst((ClientLevel) player.level(), grid, region);
		Network.sendToServer(new Network.Dig(region));
		// A chest, sign, door and the like only change once the server says so.
		BlockState state = player.level().getBlockState(region.pos());
		if (!Shells.isCarvable(state) && !Fixtures.is(state)) {
			PixelActions.remove(player, region);
		}
		digging = null;
		progress = 0;
		// What breaks at the first hit has no wait after it, except in creative.
		pause = needed > 1 || player.hasInfiniteMaterials() ? PAUSE_TICKS : 0;
	}

	@Nullable
	private static BlockState materialOf(PixelGrid grid, PixelRegion region) {
		BlockState[] first = {null};
		region.forEach(index -> {
			if (first[0] == null && !grid.get(index).isAir()) {
				first[0] = grid.get(index);
			}
		});
		return first[0];
	}

	/** The sound of hitting it, as often as for a normal block. */
	private static void knock(LocalPlayer player, BlockState material, PixelRegion region) {
		BlockSoundSet sound = material.getSounds(player.level());
		Vec3 at = region.box().getCenter();
		TinyVoices.little(player.level(), player, at, Sounds.of(sound.hitSound()), SoundSource.BLOCKS, (sound.volume() + 1.0F) / 8.0F, sound.pitch() * 0.5F);
	}

	/** A bit flying off the side being hit, like off a normal block. */
	private static void chip(ClientLevel level, BlockState material, PixelRegion region, Direction side) {
		RandomSource random = level.getRandom();
		AABB box = region.box();
		// A tenth in from the edges of the side, and a tenth out in front of it.
		double edge = box.getXsize() * 0.1;
		AABB within = box.deflate(edge);
		double x = side.getAxis() == Direction.Axis.X ? box.getCenter().x + side.getStepX() * (box.getXsize() / 2.0 + edge) : Mth.nextDouble(random, within.minX, within.maxX);
		double y = side.getAxis() == Direction.Axis.Y ? box.getCenter().y + side.getStepY() * (box.getYsize() / 2.0 + edge) : Mth.nextDouble(random, within.minY, within.maxY);
		double z = side.getAxis() == Direction.Axis.Z ? box.getCenter().z + side.getStepZ() * (box.getZsize() / 2.0 + edge) : Mth.nextDouble(random, within.minZ, within.maxZ);
		Minecraft.getInstance().particleEngine.add(new TerrainParticle(level, x, y, z, 0.0, 0.0, 0.0, material, region.pos()).setPower(0.2F).scale(0.6F));
	}

	/** The burst a normal block gives when it breaks, in the space of what was dug. */
	private static void burst(ClientLevel level, PixelGrid grid, PixelRegion region) {
		AABB box = region.box();
		int size = region.size();
		for (int i = 0; i < 64; i++) {
			double x = ((i & 3) + 0.5) / 4.0;
			double y = ((i >> 4) + 0.5) / 4.0;
			double z = ((i >> 2 & 3) + 0.5) / 4.0;
			BlockState material = grid.get(PixelGrid.index(region.x() + (int) (x * size), region.y() + (int) (y * size), region.z() + (int) (z * size)));
			if (!material.isAir()) {
				Minecraft.getInstance().particleEngine.add(new TerrainParticle(
					level, box.minX + x * box.getXsize(), box.minY + y * box.getYsize(), box.minZ + z * box.getZsize(),
					x - 0.5, y - 0.5, z - 0.5, material, region.pos()
				));
			}
		}
	}
}
