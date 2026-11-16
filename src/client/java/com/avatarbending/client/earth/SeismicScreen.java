package com.avatarbending.client.earth;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;

import com.avatarbending.ability.earth.SeismicSense;
import com.avatarbending.bender.BenderData;
import com.avatarbending.client.ClientState;
import com.avatarbending.client.gui.Ui;
import com.avatarbending.client.screen.BendingScreen;
import com.avatarbending.client.screen.PixelButton;
import com.avatarbending.client.sound.ClientSounds;
import com.avatarbending.net.Payloads;

/**
 * Whom seismic sense shows (decision 115): every player online and every kind of creature, each shown or hidden with a
 * click, a page at a time. The choices are saved on the server with the player, so a hidden player stays hidden after
 * leaving and coming back.
 */
public final class SeismicScreen extends BendingScreen {
	private static final int ROWS = 10;
	/** Living kinds the "misc" category holds that should still be in the list. */
	private static final Set<String> MISC_LIVING = Set.of("minecraft:villager", "minecraft:wandering_trader", "minecraft:iron_golem",
			"minecraft:snow_golem", "minecraft:copper_golem");

	private record Entry(String key, Component name, boolean player) {
	}

	private final List<Entry> entries = new ArrayList<>();
	/** Choices made in this screen before the server's copy comes back. */
	private final Map<String, Boolean> changed = new HashMap<>();
	private int page;
	private int px, py, pw, ph;

	public SeismicScreen() {
		super(Component.translatable("screen.avatarbending.seismic.title"));
		Minecraft mc = Minecraft.getInstance();
		ClientPacketListener connection = mc.getConnection();
		List<Entry> players = new ArrayList<>();
		if (connection != null) {
			for (PlayerInfo info : connection.getOnlinePlayers()) {
				if (mc.player != null && info.getProfile().id().equals(mc.player.getUUID())) continue;
				players.add(new Entry("player:" + info.getProfile().id(), Component.literal(info.getProfile().name()), true));
			}
		}
		players.sort(Comparator.comparing(e -> e.name.getString()));
		List<Entry> kinds = new ArrayList<>();
		for (EntityType<?> type : BuiltInRegistries.ENTITY_TYPE) {
			Identifier id = BuiltInRegistries.ENTITY_TYPE.getKey(type);
			if (id.toString().equals("minecraft:player") || (type.getCategory() == MobCategory.MISC && !MISC_LIVING.contains(id.toString())
					&& !id.getNamespace().equals("avatarbending"))) continue;
			if (id.getNamespace().equals("avatarbending") && type.getCategory() == MobCategory.MISC && !id.getPath().equals("avatar_spirit")) continue;
			kinds.add(new Entry("type:" + id, type.getDescription(), false));
		}
		kinds.sort(Comparator.comparing(e -> e.name.getString()));
		entries.addAll(players);
		entries.addAll(kinds);
	}

	private boolean hidden(String key) {
		Boolean c = changed.get(key);
		if (c != null) return c;
		BenderData d = ClientState.data();
		return d != null && d.stat(SeismicSense.OFF + key) > 0;
	}

	private int pages() {
		return Math.max(1, (entries.size() + ROWS - 1) / ROWS);
	}

	@Override
	protected void layout() {
		pw = Math.min(this.width - 16, 300);
		ph = Math.min(this.height - 16, 40 + ROWS * 18 + 34);
		px = (this.width - pw) / 2;
		py = (this.height - ph) / 2;
		page = Math.max(0, Math.min(page, pages() - 1));
		for (int k = 0; k < ROWS; k++) {
			int i = page * ROWS + k;
			if (i >= entries.size()) break;
			Entry e = entries.get(i);
			buttons.add(new PixelButton(px + 10, py + 26 + k * 18, pw - 20, 16,
					() -> Component.literal(hidden(e.key) ? "✖  " : "✔  ").append(e.name).append(e.player
							? Component.translatable("screen.avatarbending.seismic.player") : Component.empty()),
					() -> toggle(e.key)));
		}
		int by = py + ph - 26;
		buttons.add(new PixelButton(px + 10, by, 50, 18, Component.literal("<"), () -> turn(-1)));
		buttons.add(new PixelButton(px + pw - 60, by, 50, 18, Component.literal(">"), () -> turn(1)));
		buttons.add(new PixelButton(px + pw / 2 - 40, by, 80, 18, Component.translatable("gui.done"), this::onClose));
	}

	private void toggle(String key) {
		boolean off = !hidden(key);
		changed.put(key, off);
		ClientPlayNetworking.send(new Payloads.PlayerSetting("seismic_off", key + (off ? "|1" : "|0")));
		ClientSounds.ui("ui.slot");
	}

	private void turn(int by) {
		page = Math.floorMod(page + by, pages());
		buttons.clear();
		layout();
	}

	@Override
	protected void extractContent(GuiGraphicsExtractor g, int mx, int my, float delta) {
		panel(g, px, py, pw, ph);
		g.centeredText(this.font, this.title, px + pw / 2, py + 9, Ui.TEXT_GOLD);
		g.centeredText(this.font, Component.literal((page + 1) + " / " + pages()), px + pw / 2, py + ph - 38, Ui.TEXT_DIM);
	}
}
