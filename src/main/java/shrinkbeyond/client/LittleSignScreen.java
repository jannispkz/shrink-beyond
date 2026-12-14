package shrinkbeyond.client;

import java.util.List;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.HangingSignEditScreen;
import net.minecraft.client.gui.screens.inventory.SignEditScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.CeilingHangingSignBlock;
import net.minecraft.world.level.block.WallHangingSignBlock;
import net.minecraft.world.level.block.entity.HangingSignBlockEntity;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignTextSlot;
import net.minecraft.world.level.block.state.BlockState;
import shrinkbeyond.Saving;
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
		super(standIn, slot(front), Minecraft.getInstance().isTextFilteringEnabled());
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
		boolean hanging = state.getBlock() instanceof CeilingHangingSignBlock || state.getBlock() instanceof WallHangingSignBlock;
		SignBlockEntity standIn = hanging
			? new HangingSignBlockEntity(region.pos(), state) {
				@Override
				public boolean playerIsTooFarAwayToEdit(UUID player) {
					return false;
				}
			}
			: new SignBlockEntity(region.pos(), state) {
				@Override
				public boolean playerIsTooFarAwayToEdit(UUID player) {
					return false;
				}
			};
		standIn.setLevel(level);
		standIn.loadWithComponents(Saving.reader(level.registryAccess(), pixels.writing(region.corner()).save(level.registryAccess())));
		Minecraft.getInstance().setScreenAndShow(hanging ? new Hanging(region, front, standIn) : new LittleSignScreen(region, front, standIn));
	}

	/** Sends what was written. The game would send it for the block the stand in claims to be at. */
	@Override
	public void removed() {
		send(this.region, this.front, this.standIn);
		this.minecraft.textInputManager().stopTextInput(this);
	}

	private static SignTextSlot slot(boolean front) {
		return front ? SignTextSlot.FRONT : SignTextSlot.BACK;
	}

	private static void send(PixelRegion region, boolean front, SignBlockEntity standIn) {
		boolean filtered = Minecraft.getInstance().isTextFilteringEnabled();
		List<String> lines = standIn.getText(slot(front)).getMessages(filtered).stream().map(Component::getString).toList();
		Network.sendToServer(new Network.WriteSign(region, front, lines));
	}

	/** The same for a hanging sign, which the game has a screen of its own for. */
	private static final class Hanging extends HangingSignEditScreen {
		private final PixelRegion region;
		private final boolean front;
		private final SignBlockEntity standIn;

		private Hanging(PixelRegion region, boolean front, SignBlockEntity standIn) {
			super(standIn, slot(front), Minecraft.getInstance().isTextFilteringEnabled());
			this.region = region;
			this.front = front;
			this.standIn = standIn;
		}

		@Override
		public void removed() {
			send(this.region, this.front, this.standIn);
			this.minecraft.textInputManager().stopTextInput(this);
		}
	}
}
