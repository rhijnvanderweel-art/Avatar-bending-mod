package com.avatarbending.world.sanctuary;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;

import com.avatarbending.bender.Element;
import com.avatarbending.block.StatueBlockEntity;

/**
 * The Avatar statues (decision 115): which past Avatar each statue id shows, the element section it stands in, the
 * Blender mesh it is drawn with (and at what size), and what of it can glow. The meshes and textures are made by
 * {@code tools/blender/build_statues.py}; the plaque texts are the {@code statue.avatarbending.<id>} lang entries.
 */
public final class Statues {
	/** What lights up on a statue: nothing, its eyes (the air section's trial) or Roku's forehead gem. */
	public enum Glow {
		NONE, EYES, GEM
	}

	/**
	 * One statue: its element section, the mesh id ({@code models/mesh/statue_<mesh>.abm}, texture
	 * {@code textures/entity/statue/<mesh>.png}), the scale it is drawn at, and its glow.
	 */
	public record Info(String id, Element element, String mesh, float scale, Glow glow) {
	}

	private static final Map<String, Info> ALL = new LinkedHashMap<>();

	static {
		section(Element.AIR, Glow.EYES, "aang", "yangchen", "dawa", "lhamo");
		section(Element.WATER, Glow.NONE, "korra", "kuruk", "siku", "taqqiq");
		section(Element.FIRE, Glow.NONE, "roku", "szeto", "hoshen", "ryuka");
		section(Element.EARTH, Glow.NONE, "kyoshi", "salai", "bao_shan", "lan_yue");
		// the Fire Temple's Roku is the sanctuary statue drawn smaller, with his gem; Kyoshi Island's has its own pose
		ALL.put("roku_temple", new Info("roku_temple", Element.FIRE, "roku", 0.66f, Glow.GEM));
		ALL.put("kyoshi_island", new Info("kyoshi_island", Element.EARTH, "kyoshi_island", 1f, Glow.NONE));
	}

	private Statues() {
	}

	private static void section(Element element, Glow glow, String... ids) {
		for (String id : ids) ALL.put(id, new Info(id, element, id, 1f, glow));
	}

	/** The statue with this id, or null. */
	public static Info get(String id) {
		return ALL.get(id);
	}

	/** Every statue id, in section order. */
	public static List<String> ids() {
		return List.copyOf(ALL.keySet());
	}

	/** The sanctuary statues of one element section (not the Fire Temple's or Kyoshi Island's). */
	public static List<String> section(Element element) {
		List<String> out = new ArrayList<>();
		for (Info i : ALL.values()) {
			if (i.element == element && !i.id.equals("roku_temple") && !i.id.equals("kyoshi_island")) out.add(i.id);
		}
		return out;
	}

	/** The statue block entities within {@code radius} blocks of {@code centre}, in loaded chunks only. */
	public static List<StatueBlockEntity> near(Level level, BlockPos centre, int radius) {
		List<StatueBlockEntity> out = new ArrayList<>();
		int c0x = SectionPos.blockToSectionCoord(centre.getX() - radius), c1x = SectionPos.blockToSectionCoord(centre.getX() + radius);
		int c0z = SectionPos.blockToSectionCoord(centre.getZ() - radius), c1z = SectionPos.blockToSectionCoord(centre.getZ() + radius);
		long r2 = (long) radius * radius;
		for (int cx = c0x; cx <= c1x; cx++) {
			for (int cz = c0z; cz <= c1z; cz++) {
				if (!level.isLoaded(new BlockPos(cx << 4, centre.getY(), cz << 4))) continue;
				LevelChunk chunk = level.getChunk(cx, cz);
				for (BlockEntity be : chunk.getBlockEntities().values()) {
					if (be instanceof StatueBlockEntity s && s.getBlockPos().distSqr(centre) <= r2) out.add(s);
				}
			}
		}
		return out;
	}
}
