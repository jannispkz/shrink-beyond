package shrinkbeyond.client;

import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.SignEditScreen;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import shrinkbeyond.net.Network;
import shrinkbeyond.pixel.PixelBlockEntity;
import shrinkbeyond.pixel.PixelRegion;
import shrinkbeyond.play.LittleSigns;

/** The normal screen for writing on a sign, for a little one. */
public final class LittleSignScreen extends SignEditScreen {
	private final PixelRegion region;
	private final boolean front;
	private final SignBlockEntity standIn;

	private LittleSignScreen(PixelRegion region, boolean front, SignBlockEntity standIn) {
		super(standIn, front, Minecraft.getInstance().isTextFilteringEnabled());
		this.region = region;
		this.front = front;
		this.standIn = standIn;
	}

	public static void open(PixelRegion region, boolean front) {
		Level level = Minecraft.getInstance().level;
		if (level == null || !(level.getBlockEntity(region.pos()) instanceof PixelBlockEntity pixels)) {
			return;
		}
		BlockState state = pixels.grid().get(region.corner());
		if (!LittleSigns.isOne(state)) {
			return;
		}
		// The screen closes by itself when its sign is out of reach, which a stand in never is.
		SignBlockEntity standIn = new SignBlockEntity(region.pos(), state) {
			@Override
			public boolean playerIsTooFarAwayToEdit(UUID player) {
				return false;
			}
		};
		standIn.setLevel(level);
		standIn.loadWithComponents(pixels.writing(region.corner()).save(level.registryAccess()), level.registryAccess());
		Minecraft.getInstance().setScreen(new LittleSignScreen(region, front, standIn));
	}

	/** Sends what was written. The game would send it for the block the stand in claims to be at. */
	@Override
	public void removed() {
		boolean filtered = Minecraft.getInstance().isTextFilteringEnabled();
		List<String> lines = IntStream.range(0, 4).mapToObj(i -> this.standIn.getText(this.front).getMessage(i, filtered).getString()).toList();
		Network.sendToServer(new Network.WriteSign(this.region, this.front, lines));
	}
}
