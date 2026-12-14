package shrinkbeyond.pixel;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Clearable;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.AbstractFurnaceBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.ChiseledBookShelfBlock;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.JukeboxBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.ShelfBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.util.LazyOptional;
import org.jetbrains.annotations.Nullable;
import shrinkbeyond.Saving;
import shrinkbeyond.circuit.Circuits;
import shrinkbeyond.play.BigNeighbours;
import shrinkbeyond.play.LittleContainer;
import shrinkbeyond.play.LittleDecor;
import shrinkbeyond.play.LittleDetails;
import shrinkbeyond.play.LittleKeepsakes;
import shrinkbeyond.play.LittleMachines;
import shrinkbeyond.play.LittlePortals;
import shrinkbeyond.play.LittleSigns;
import shrinkbeyond.play.LittleStores;
import shrinkbeyond.play.PixelKeepsakes;
import shrinkbeyond.play.PixelStations;
import shrinkbeyond.play.TinyFurnace;

public class PixelBlockEntity extends BlockEntity implements Clearable {
	private static final String FURNACES = "furnaces";
	private static final String CONTAINERS = "containers";
	private static final String SIGNALS = "signals";
	private static final String LOG_DISTANCE = "log_distance";
	private static final String LIDS = "lids";
	private static final String SIGNS = "signs";
	private static final int ALL_SIDES = 63;
	/** The time the game gives sand to start falling. */
	private static final int LOOK_DELAY = 2;

	/** Also read by the model while it builds the chunk on another thread. */
	private volatile PixelGrid grid = PixelGrid.EMPTY;
	/** The power the little redstone in here gives out on each side, four numbers a side. See Circuits. */
	private byte[] signals = new byte[24];
	/** What is in the little furnaces in here, by the pixel they are. Only the server knows. */
	private final Map<Integer, TinyFurnace> furnaces = new HashMap<>();
	/** The same for the little dispensers, droppers, hoppers, chests, barrels and shulker boxes. */
	private final Map<Integer, LittleContainer> containers = new HashMap<>();
	/** The little brewing stands, campfires and composters in here. */
	private final PixelStations stations = new PixelStations(this::setChanged);
	/** What the little banners, heads, pots, hives and lecterns in here keep. */
	private final PixelKeepsakes keepsakes = new PixelKeepsakes(() -> {
		this.setChanged();
		this.redraw();
	});
	/** What is written on the little signs in here, which everyone gets to see. */
	private final Map<Integer, LittleSigns.Writing> signs = new HashMap<>();
	/** Whether each of those has its insides, so that a hopper works before anyone has looked into it. */
	private boolean furnished;
	/** The sides where something changed that has not been looked at, see {@link #disturb}. */
	private int disturbed;
	/** How far dug leaves are from a log, or 0 when that has not been counted since they were whole. */
	private int logDistance;
	/** The little chests and the like that stand open, so that everyone sees them open. */
	private volatile int[] lids = new int[0];
	/** What {@link #details} were there when everything spilled, for whoever asks what is left of it. */
	@Nullable
	private Map<Integer, LittleDetails> lastDetails;
	/** Set when everything was taken along by a falling block, so that nothing comes out twice. */
	private boolean taken;

	public PixelBlockEntity(BlockPos pos, BlockState state) {
		super(Pixels.BLOCK_ENTITY.get(), pos, state);
	}

	public PixelGrid grid() {
		return this.grid;
	}

	/**
	 * What something next to this side is given.
	 *
	 * @param strong whether it is the power that goes on through a solid block
	 */
	int signal(Direction side, boolean strong) {
		if (strong && Circuits.isListening(this)) {
			return 0;
		}
		int at = side.ordinal() * 4 + (strong ? 2 : 0);
		int all = this.signals[at];
		int other = this.signals[at + 1];
		if (Circuits.isDustAsking()) {
			// One wire to the next gets weaker, also from little to big.
			return strong ? other : Math.max(other, all - 1);
		}
		return all;
	}

	/** Returns whether anything is different. */
	public boolean setSignals(byte[] signals) {
		if (Arrays.equals(this.signals, signals)) {
			return false;
		}
		this.signals = signals;
		this.setChanged();
		return true;
	}

	/** Big hoppers and droppers next to this block reach the little containers in it. */
	@Override
	public <T> LazyOptional<T> getCapability(Capability<T> capability, @Nullable Direction side) {
		LazyOptional<T> little = BigNeighbours.capability(this, capability, side);
		return little != null ? little : super.getCapability(capability, side);
	}

	@Override
	public void onLoad() {
		super.onLoad();
		if (this.level != null) {
			Circuits.changed(this.level, this.worldPosition);
		}
		if (this.level instanceof ServerLevel server) {
			LittlePortals.remember(server, this.worldPosition, this.grid);
		}
	}

	@Override
	public void setRemoved() {
		super.setRemoved();
		if (this.level != null) {
			Circuits.removed(this.level, this.worldPosition);
		}
	}

	/** The little brewing stands, campfires and composters in here. */
	public PixelStations stations() {
		return this.stations;
	}

	/** What the little banners, heads, pots, hives and lecterns in here keep. */
	public PixelKeepsakes keepsakes() {
		return this.keepsakes;
	}

	/** The insides of the little furnace at this pixel. */
	public TinyFurnace furnace(int index) {
		return this.furnaces.computeIfAbsent(index, at -> new TinyFurnace(() -> {
			this.setChanged();
			// A little comparator may be reading how full it is.
			Circuits.contentsChanged(this, at);
		}));
	}

	/** The insides of the little container at this pixel, or null when there is none. */
	@Nullable
	public LittleContainer container(int index) {
		BlockState state = this.grid.get(index);
		if (!LittleContainer.isOne(state)) {
			return null;
		}
		return this.containers.computeIfAbsent(index, at -> this.newContainer(at, state.getBlock()));
	}

	private LittleContainer newContainer(int index, Block block) {
		return new LittleContainer(block, () -> {
			this.setChanged();
			// A little comparator may be reading how full it is.
			Circuits.contentsChanged(this, index);
			LittleStores.changed(this, index);
			if (block instanceof ShelfBlock) {
				// Everyone sees what is on it.
				this.redraw();
			}
		});
	}

	/** Gives every little container in here its insides. */
	private void furnish() {
		this.furnished = true;
		this.keepsakes.furnish(this.grid);
		if (this.grid.hasContainers()) {
			for (int i = 0; i < PixelGrid.VOLUME; i++) {
				this.container(i);
			}
		}
	}

	/** What is on the little sign at this pixel. */
	public LittleSigns.Writing writing(int index) {
		Block block = this.grid.get(index).getBlock();
		LittleSigns.Writing writing = this.signs.get(index);
		return writing != null && writing.block() == block ? writing : LittleSigns.blank(block);
	}

	public void write(int index, LittleSigns.Writing writing) {
		this.signs.put(index, writing);
		this.setChanged();
		this.redraw();
	}

	/** What is written on the little blocks in here and how they are named and set, by the pixel they are. */
	public Map<Integer, LittleDetails> details() {
		if (this.lastDetails != null) {
			return this.lastDetails;
		}
		Map<Integer, LittleDetails> all = new HashMap<>();
		this.containers.forEach((index, container) -> {
			LittleDetails details = container.details();
			if (details != null) {
				all.put(index, details);
			}
		});
		this.signs.forEach((index, writing) -> all.put(index, new LittleDetails(writing.block(), writing, null, 0)));
		return all;
	}

	/** The pixels of the little chests and the like that stand open. */
	public int[] lids() {
		return this.lids;
	}

	public void setLid(int index, boolean open) {
		int[] now = Arrays.stream(this.lids).filter(lid -> lid != index).toArray();
		if (open) {
			now = Arrays.copyOf(now, now.length + 1);
			now[now.length - 1] = index;
		}
		this.lids = now;
		this.redraw();
	}

	private void tickContainers(ServerLevel level) {
		if (!this.furnished) {
			this.furnish();
		}
		for (Map.Entry<Integer, LittleContainer> entry : List.copyOf(this.containers.entrySet())) {
			BlockState state = this.grid.get(entry.getKey());
			if (state.getBlock() instanceof HopperBlock) {
				LittleMachines.hop(level, new PixelRegion(this.worldPosition, entry.getKey(), 1), state, entry.getValue());
			} else if (state.getBlock() instanceof JukeboxBlock) {
				LittleDecor.tickJukebox(level, new PixelRegion(this.worldPosition, entry.getKey(), 1), state, entry.getValue());
			} else if (state.getBlock() instanceof ChiseledBookShelfBlock) {
				LittleKeepsakes.tickShelf(level, new PixelRegion(this.worldPosition, entry.getKey(), 1), state, entry.getValue());
			}
		}
	}

	void tick(ServerLevel level) {
		this.tickContainers(level);
		this.stations.tick(level, this.worldPosition, this.grid);
		if (this.furnaces.isEmpty()) {
			return;
		}
		List<Integer> relight = new ArrayList<>();
		this.furnaces.forEach((index, furnace) -> {
			BlockState state = this.grid.get(index);
			if (TinyFurnace.isOne(state)) {
				furnace.tick(level, new PixelRegion(this.worldPosition, index, 1), state);
				if (state.getValue(AbstractFurnaceBlock.LIT) != furnace.isLit()) {
					relight.add(index);
				}
			}
		});
		if (!relight.isEmpty()) {
			PixelLevel pixels = new PixelLevel(level);
			for (int index : relight) {
				pixels.set(new PixelRegion(this.worldPosition, index, 1).first(), Pixel.built(this.grid.get(index).cycle(AbstractFurnaceBlock.LIT)));
			}
			pixels.write();
		}
	}

	/** Empties the little furnaces and containers that are not there any more, or all of them. */
	void spill(boolean all) {
		if (this.taken) {
			return;
		}
		// A shulker box comes out as one thing with its insides, also one that has none yet.
		if (all) {
			this.furnish();
			this.lastDetails = this.details();
		}
		this.stations.spill(all, this.level, this.worldPosition, this.grid);
		this.keepsakes.spill(all, this.level, this.worldPosition, this.grid);
		this.containers.entrySet().removeIf(entry -> {
			if (!all && entry.getValue().stays(this.grid.get(entry.getKey()))) {
				return false;
			}
			entry.getValue().spill(this.level, new PixelRegion(this.worldPosition, entry.getKey(), 1));
			return true;
		});
		this.furnaces.entrySet().removeIf(entry -> {
			if (!all && TinyFurnace.isOne(this.grid.get(entry.getKey()))) {
				return false;
			}
			entry.getValue().spill(this.level, new PixelRegion(this.worldPosition, entry.getKey(), 1));
			return true;
		});
	}

	void setGrid(PixelGrid grid) {
		if (this.level != null && !this.level.isClientSide()) {
			// What goes away now has to have its insides to spill.
			this.furnish();
		}
		if (this.level instanceof ServerLevel server) {
			BigNeighbours.watchLittle(server, this.worldPosition, this.grid, grid);
			LittlePortals.remember(server, this.worldPosition, grid);
		}
		this.grid = grid;
		this.furnished = false;
		// What was on a sign goes with the sign.
		this.signs.entrySet().removeIf(sign -> !grid.get(sign.getKey()).is(sign.getValue().block()));
		if (this.level != null && !this.level.isClientSide()) {
			this.spill(false);
			Circuits.changed(this.level, this.worldPosition);
			if (grid.falls() || grid.isDugLeaves() || grid.hasLoose()) {
				this.lookLater();
			}
		}
		this.setChanged();
		this.redraw();
	}

	/**
	 * Something changed on these sides, one bit a direction. The block may have to fall, little things in it may have
	 * lost their hold, or leaves their log.
	 */
	void disturb(int sides) {
		if (this.grid.falls() || this.grid.isDugLeaves() || this.grid.isDugTnt() || this.grid.hasBuildings()) {
			this.disturbed |= sides;
			this.lookLater();
		}
	}

	private void lookLater() {
		this.level.scheduleTick(this.worldPosition, Pixels.BLOCK.get(), LOOK_DELAY);
	}

	/** The sides to look at now. All of them when that was forgotten because the world was closed in between. */
	int takeDisturbed() {
		int sides = this.disturbed == 0 ? ALL_SIDES : this.disturbed;
		this.disturbed = 0;
		return sides;
	}

	int leafDistance() {
		if (this.logDistance > 0) {
			return this.logDistance;
		}
		BlockState material = this.grid.material();
		return material.hasProperty(LeavesBlock.DISTANCE) ? material.getValue(LeavesBlock.DISTANCE) : LeavesBlock.DECAY_DISTANCE;
	}

	/** Counts how far dug leaves are from a log, as whole ones do, and tells the leaves around when that changed. */
	void countLeaves(ServerLevel level) {
		if (!this.grid.isDugLeaves()) {
			return;
		}
		int distance = LeavesBlock.DECAY_DISTANCE;
		for (Direction side : Direction.values()) {
			BlockPos next = this.worldPosition.relative(side);
			BlockState state = Pixels.asLeavesSee(level, next, level.getBlockState(next));
			distance = Math.min(distance, LeavesBlock.getOptionalDistanceAt(state).orElse(LeavesBlock.DECAY_DISTANCE) + 1);
		}
		if (distance != this.leafDistance()) {
			this.logDistance = distance;
			this.setChanged();
			this.getBlockState().updateNeighbourShapes(level, this.worldPosition, Block.UPDATE_ALL);
		}
	}

	boolean isWithering() {
		return this.grid.isDugLeaves() && !this.grid.material().getValue(LeavesBlock.PERSISTENT)
			&& this.leafDistance() == LeavesBlock.DECAY_DISTANCE;
	}

	/** Everything in here, for a block that starts to fall. Nothing spills out when the block is removed after this. */
	CompoundTag takeAll(HolderGetter.Provider registries) {
		this.furnish();
		CompoundTag all = this.saveWithoutMetadata(registries);
		all.remove(SIGNALS);
		this.furnaces.clear();
		this.containers.clear();
		this.stations.clear();
		this.keepsakes.clear();
		this.taken = true;
		return all;
	}

	/** The block is about to be gone, and this with it. */
	@Override
	public void preRemoveSideEffects(BlockPos pos, BlockState state) {
		this.spill(true);
	}

	/** A command that moves or replaces the block asks for this first, so that nothing spills out here as well. */
	@Override
	public void clearContent() {
		this.taken = true;
	}

	/** Puts back what {@link #takeAll} took, where the block came down. */
	void putAll(CompoundTag all, HolderGetter.Provider registries) {
		this.loadWithComponents(Saving.reader(registries, all));
		this.setGrid(this.grid);
		this.disturb(ALL_SIDES);
	}

	/** Empties what a falling block was holding, when it could not come down in one piece. */
	static void spill(ServerLevel level, BlockPos pos, CompoundTag all) {
		PixelBlockEntity pixels = new PixelBlockEntity(pos, Pixels.BLOCK.get().defaultBlockState());
		pixels.setLevel(level);
		pixels.loadWithComponents(Saving.reader(level.registryAccess(), all));
		pixels.spill(true);
	}

	/** Has a look at a block of pixels that was just put somewhere as a whole, from an item. */
	public static void settle(Level level, BlockPos pos) {
		if (!level.isClientSide() && level.getBlockEntity(pos) instanceof PixelBlockEntity pixels) {
			pixels.disturb(ALL_SIDES);
		}
	}

	/** On the server this sends the pixels to everyone nearby, on the client it draws them again. */
	private void redraw() {
		if (this.level != null) {
			this.level.sendBlockUpdated(this.worldPosition, this.getBlockState(), this.getBlockState(), Block.UPDATE_ALL_IMMEDIATE);
		}
	}

	@Override
	protected void saveAdditional(ValueOutput output) {
		super.saveAdditional(output);
		CompoundTag tag = new CompoundTag();
		this.save(tag, Saving.registries(this));
		Saving.add(output, tag);
	}

	private void save(CompoundTag tag, HolderGetter.Provider registries) {
		tag.merge(this.grid.save());
		ListTag list = new ListTag();
		this.furnaces.forEach((index, furnace) -> {
			CompoundTag saved = furnace.save(registries);
			saved.putInt("at", index);
			list.add(saved);
		});
		if (!list.isEmpty()) {
			tag.put(FURNACES, list);
		}
		ListTag inside = new ListTag();
		this.containers.forEach((index, container) -> {
			CompoundTag saved = container.save(registries);
			saved.putInt("at", index);
			inside.add(saved);
		});
		if (!inside.isEmpty()) {
			tag.put(CONTAINERS, inside);
		}
		this.stations.save(tag, registries);
		this.keepsakes.save(tag, registries);
		ListTag written = new ListTag();
		this.signs.forEach((index, writing) -> {
			CompoundTag saved = writing.save(registries);
			saved.putInt("at", index);
			written.add(saved);
		});
		if (!written.isEmpty()) {
			tag.put(SIGNS, written);
		}
		if (this.grid.isWired()) {
			tag.putByteArray(SIGNALS, this.signals);
		}
		if (this.logDistance > 0) {
			tag.putInt(LOG_DISTANCE, this.logDistance);
		}
	}

	@Override
	protected void loadAdditional(ValueInput input) {
		super.loadAdditional(input);
		CompoundTag tag = Saving.all(input);
		HolderGetter.Provider registries = input.lookup();
		// Emptied and filled anew without leaving, as world edits do with a block that only changes inside.
		this.taken = false;
		PixelGrid before = this.grid;
		PixelGrid loaded = PixelGrid.load(tag, registries.lookupOrThrow(Registries.BLOCK));
		// Whoever dug here saw it at once, and the server only confirms it. Starting to draw it again would hold that up.
		boolean known = before.isCopyOf(loaded);
		this.grid = known ? before : loaded;
		byte[] signals = tag.getByteArray(SIGNALS).orElseGet(() -> new byte[0]);
		this.signals = signals.length == 24 ? signals : new byte[24];
		this.logDistance = tag.getIntOr(LOG_DISTANCE, 0);
		this.lids = tag.getIntArray(LIDS).orElseGet(() -> new int[0]);
		this.signs.clear();
		for (Tag saved : tag.getListOrEmpty(SIGNS)) {
			this.signs.put(((CompoundTag) saved).getIntOr("at", 0), LittleSigns.Writing.load((CompoundTag) saved, registries));
		}
		this.furnaces.clear();
		for (Tag saved : tag.getListOrEmpty(FURNACES)) {
			this.furnace(((CompoundTag) saved).getIntOr("at", 0)).load((CompoundTag) saved, registries);
		}
		this.containers.clear();
		this.furnished = false;
		for (Tag saved : tag.getListOrEmpty(CONTAINERS)) {
			CompoundTag inside = (CompoundTag) saved;
			int index = inside.getIntOr("at", 0);
			LittleContainer container = this.newContainer(index, LittleContainer.blockIn(inside));
			container.load(inside, registries);
			this.containers.put(index, container);
		}
		this.stations.load(tag, registries);
		this.keepsakes.load(tag, registries);
		if (this.level != null && this.level.isClientSide() && !known) {
			this.redraw();
		}
	}

	/** Signs and banners are drawn from here too, also where there is nothing to bump into, and can stick out a little. */
	@Override
	public AABB getRenderBoundingBox() {
		return new AABB(this.worldPosition).inflate(2.0 / PixelGrid.SIZE);
	}

	@Override
	public CompoundTag getUpdateTag(HolderGetter.Provider registries) {
		CompoundTag tag = this.saveWithoutMetadata(registries);
		this.grid.squeeze(tag);
		tag.remove(FURNACES);
		// What is in the little things comes with their screens, but shelves show it.
		tag.getListOrEmpty(CONTAINERS).removeIf(saved -> !(LittleContainer.blockIn((CompoundTag) saved) instanceof ShelfBlock));
		tag.remove(SIGNALS);
		this.stations.forClient(tag);
		this.keepsakes.forClient(tag);
		if (this.lids.length > 0) {
			tag.putIntArray(LIDS, this.lids);
		}
		return tag;
	}

	@Override
	public Packet<ClientGamePacketListener> getUpdatePacket() {
		return ClientboundBlockEntityDataPacket.create(this);
	}
}
