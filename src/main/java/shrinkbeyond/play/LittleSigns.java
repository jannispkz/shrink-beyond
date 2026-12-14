package shrinkbeyond.play;

import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.state.properties.RotationSegment;
import net.minecraft.world.level.block.WallHangingSignBlock;
import net.minecraft.world.level.block.CeilingHangingSignBlock;
import net.minecraft.world.item.HangingSignItem;
import net.minecraft.tags.BlockTags;
import net.minecraft.core.Direction;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SignBlock;
import net.minecraft.world.level.block.entity.SignText;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import shrinkbeyond.giant.Protection;
import shrinkbeyond.net.Network;
import shrinkbeyond.pixel.PixelBlockEntity;
import shrinkbeyond.pixel.PixelLevel;
import shrinkbeyond.pixel.PixelRegion;
import shrinkbeyond.size.TinyVoices;

/** Signs of a single pixel, standing, on a wall or hanging, which are written on, dyed and waxed like big ones. */
public final class LittleSigns {
	/** The longest line the game takes from a player. */
	public static final int LONGEST_LINE = 384;

	/** What is on both sides of the sign at a pixel. */
	public record Writing(Block block, SignText front, SignText back, boolean waxed) {
		public SignText side(boolean front) {
			return front ? this.front : this.back;
		}

		private Writing with(boolean front, SignText text) {
			return new Writing(this.block, front ? text : this.front, front ? this.back : text, this.waxed);
		}

		/** Saved the way a big sign saves itself, so that a stand in of one can read it. */
		public CompoundTag save(HolderGetter.Provider registries) {
			CompoundTag tag = new CompoundTag();
			tag.putString("block", BuiltInRegistries.BLOCK.getKey(this.block).toString());
			var ops = registries.createSerializationContext(NbtOps.INSTANCE);
			SignText.CODEC.encodeStart(ops, this.front).ifSuccess(text -> tag.put("front_text", text));
			SignText.CODEC.encodeStart(ops, this.back).ifSuccess(text -> tag.put("back_text", text));
			tag.putBoolean("is_waxed", this.waxed);
			return tag;
		}

		public static Writing load(CompoundTag tag, HolderGetter.Provider registries) {
			var ops = registries.createSerializationContext(NbtOps.INSTANCE);
			return new Writing(
				BuiltInRegistries.BLOCK.getValue(Identifier.parse(tag.getStringOr("block", ""))),
				SignText.CODEC.parse(ops, tag.getCompoundOrEmpty("front_text")).result().orElse(SignText.EMPTY),
				SignText.CODEC.parse(ops, tag.getCompoundOrEmpty("back_text")).result().orElse(SignText.EMPTY),
				tag.getBooleanOr("is_waxed", false)
			);
		}
	}

	private static final Map<Block, Writing> BLANK = new HashMap<>();

	/** Who has which sign open to write on. */
	private static final Map<UUID, Editing> EDITING = new HashMap<>();

	private record Editing(Level level, PixelRegion region, boolean front) {
	}

	private LittleSigns() {
	}

	public static Writing blank(Block block) {
		return BLANK.computeIfAbsent(block, key -> new Writing(key, SignText.EMPTY, SignText.EMPTY, false));
	}

	/** Signs that can be put up tiny. */
	public static boolean isOne(BlockState state) {
		return state.getBlock() instanceof SignBlock;
	}

	/**
	 * How a hanging sign hangs under what is above it, as the game has it for a big one: on two chains under a flat side
	 * or in line under another one, and otherwise, or while sneaking, turned any way on chains that meet.
	 */
	static BlockState hanging(BlockState state, Player player, PixelLevel pixels, BlockPos at) {
		BlockPos above = at.above();
		BlockState holder = pixels.getBlockState(above);
		Direction ahead = Direction.fromYRot(player.getYRot());
		boolean sneaking = player.isSecondaryUseActive();
		boolean met = sneaking || !Block.isFaceFull(holder.getCollisionShape(pixels, above), Direction.DOWN);
		if (holder.is(BlockTags.ALL_HANGING_SIGNS) && !sneaking) {
			Direction way = holder.hasProperty(WallHangingSignBlock.FACING) ? holder.getValue(WallHangingSignBlock.FACING)
				: RotationSegment.convertToDirection(holder.getValue(CeilingHangingSignBlock.ROTATION)).orElse(null);
			if (way != null && way.getAxis() == ahead.getAxis()) {
				met = false;
			}
		}
		return state
			.setValue(CeilingHangingSignBlock.ATTACHED, met)
			.setValue(CeilingHangingSignBlock.ROTATION, met ? RotationSegment.convertToSegment(player.getYRot() + 180.0F)
				: RotationSegment.convertToSegment(ahead.getOpposite()));
	}

	/** A hanging sign on a wall sticks out from it, and faces as near to the one who puts it up as it can. */
	static BlockState sticking(BlockState state, Player player, Direction clicked, PixelLevel pixels, BlockPos at) {
		for (Direction looked : Direction.orderedByNearest(player)) {
			if (looked.getAxis().isHorizontal() && looked.getAxis() != clicked.getAxis()) {
				BlockState turned = state.setValue(WallHangingSignBlock.FACING, looked.getOpposite());
				if (((WallHangingSignBlock) turned.getBlock()).canPlace(turned, pixels, at)) {
					return turned;
				}
			}
		}
		// One of those that do not hold, and not one that would stick to some other wall.
		return state.setValue(WallHangingSignBlock.FACING, clicked.getClockWise());
	}

	/** The wall sign made of the same wood. */
	static Block onWall(Block standing) {
		String kind = standing instanceof CeilingHangingSignBlock ? "_hanging_sign" : "_sign";
		return BuiltInRegistries.BLOCK.getOptional(BuiltInRegistries.BLOCK.getKey(standing).withPath(path -> path.replace(kind, "_wall" + kind)))
			.orElse(standing);
	}

	/** A sign that was just put up is written on right away. */
	static void placed(Player player, PixelRegion region) {
		if (player instanceof ServerPlayer writer && player.level().getBlockEntity(region.pos()) instanceof PixelBlockEntity pixels
			&& isOne(pixels.grid().get(region.corner()))) {
			edit(writer, region, true);
		}
	}

	private static void edit(ServerPlayer player, PixelRegion region, boolean front) {
		EDITING.put(player.getUUID(), new Editing(player.level(), region, front));
		Network.sendTo(player, new Network.EditSign(region, front));
	}

	/** What the player wrote, when they close the sign. */
	public static void write(ServerPlayer player, PixelRegion region, boolean front, List<String> lines) {
		if (!new Editing(player.level(), region, front).equals(EDITING.remove(player.getUUID()))
			|| !PixelActions.canReach(player, region)
			|| !mayWrite(player, region)
			|| !(player.level().getBlockEntity(region.pos()) instanceof PixelBlockEntity pixels)
			|| !isOne(pixels.grid().get(region.corner()))
			|| pixels.writing(region.corner()).waxed()) {
			return;
		}
		SignText.Mutable text = pixels.writing(region.corner()).side(front).asMutable();
		for (int i = 0; i < Math.min(lines.size(), 4); i++) {
			String line = ChatFormatting.stripFormatting(lines.get(i));
			text.setLine(i, Component.literal(line.substring(0, Math.min(line.length(), LONGEST_LINE))));
		}
		pixels.write(region.corner(), pixels.writing(region.corner()).with(front, text.asImmutable()));
	}

	/** Those who may not build may not write either, as on a big sign. */
	private static boolean mayWrite(Player player, PixelRegion region) {
		return player.mayBuild() && Protection.letsChange(player, region.pos());
	}

	/** Someone tiny uses a little sign, with or without something in hand. */
	static boolean use(Player player, InteractionHand hand, Direction clicked, PixelRegion region, BlockState state) {
		ItemStack held = player.getItemInHand(hand);
		ItemStack normal = TinyItem.isTiny(held) ? TinyItem.grow(held) : ItemStack.EMPTY;
		// Another one hung on this one goes up, instead of this one being written on.
		if (normal.getItem() instanceof HangingSignItem && (state.getBlock() instanceof CeilingHangingSignBlock && clicked == Direction.DOWN
			|| state.getBlock() instanceof WallHangingSignBlock && clicked.getAxis() != state.getValue(WallHangingSignBlock.FACING).getAxis())) {
			return false;
		}
		if (!(player instanceof ServerPlayer writer) || !(player.level().getBlockEntity(region.pos()) instanceof PixelBlockEntity pixels)) {
			return hand == InteractionHand.MAIN_HAND || normal.has(DataComponents.DYE);
		}
		if (!mayWrite(player, region)) {
			return hand == InteractionHand.MAIN_HAND;
		}
		Writing writing = pixels.writing(region.corner());
		boolean front = isFacingFront(player, region, state);
		Writing applied = writing.waxed() ? null : apply(writing, front, normal, player);
		if (applied != null) {
			pixels.write(region.corner(), applied);
			player.awardStat(Stats.ITEM_USED.get(normal.getItem()));
			held.consume(1, player);
			return true;
		}
		if (hand != InteractionHand.MAIN_HAND) {
			return false;
		}
		if (writing.waxed()) {
			sound(player.level(), region, SoundEvents.WAXED_SIGN_INTERACT_FAIL);
		} else {
			edit(writer, region, front);
		}
		return true;
	}

	/** What dye, ink or wax make of the sign, or null when they do nothing to it. */
	private static Writing apply(Writing writing, boolean front, ItemStack stack, Player player) {
		Item item = stack.getItem();
		SignText text = writing.side(front);
		if (item == Items.HONEYCOMB) {
			return new Writing(writing.block(), writing.front(), writing.back(), true);
		}
		// Ink and dye need something written to colour.
		if (!text.hasMessage(player.isTextFilteringEnabled())) {
			return null;
		}
		DyeColor dye = stack.get(DataComponents.DYE);
		if (dye != null && text.getColor() != dye) {
			return writing.with(front, text.withColor(dye));
		}
		if (item == Items.GLOW_INK_SAC && !text.hasGlowingText()) {
			return writing.with(front, text.withGlowingText(true));
		}
		if (item == Items.INK_SAC && text.hasGlowingText()) {
			return writing.with(front, text.withGlowingText(false));
		}
		return null;
	}

	private static void sound(Level level, PixelRegion region, SoundEvent sound) {
		Vec3 at = region.box().getCenter();
		TinyVoices.little(level, null, at, sound, SoundSource.BLOCKS, 1.0F, 1.0F);
	}

	/** Which side of the sign the player stands on, as the game works it out for big ones. */
	private static boolean isFacingFront(Player player, PixelRegion region, BlockState state) {
		Vec3 middle = region.box().getCenter();
		float turned = ((SignBlock) state.getBlock()).getYRotationDegrees(state);
		float towards = (float) (Mth.atan2(player.getZ() - middle.z, player.getX() - middle.x) * 180.0F / (float) Math.PI) - 90.0F;
		return Mth.degreesDifferenceAbs(turned, towards) <= 90.0F;
	}
}
