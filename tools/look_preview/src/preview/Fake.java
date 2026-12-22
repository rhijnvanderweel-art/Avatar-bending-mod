package preview;

import com.avatarbending.client.look.Stuff;
import com.avatarbending.client.look.earth.Soil;

/** The blocks of the previewed world (render.py's little atlas) as the earth looks ask for them. */
final class Fake {
	/** The tiles of render.py's {@code world_atlas}, in its order. */
	private static final int GRASS = 0, DIRT = 1, TURF = 2, STONE = 3, SAND = 6, SNOW = 7;

	private static Stuff stuff(int top, int side, int under) {
		return new Stuff().side(Stuff.TOP, top * 16, 0, 16, 0xFFFFFF).side(Stuff.SIDE, side * 16, 0, 16, 0xFFFFFF).side(Stuff.UNDER, under * 16, 0, 16, 0xFFFFFF);
	}

	static final Stuff ROCK = stuff(STONE, STONE, STONE), EARTH = stuff(DIRT, DIRT, DIRT);
	static final Soil MEADOW = new Soil(stuff(GRASS, TURF, DIRT), EARTH, ROCK, 0x977051), DESERT = new Soil(stuff(SAND, SAND, SAND), stuff(SAND, SAND, SAND), ROCK, 0xF7E9A3),
			MOUNTAIN = new Soil(ROCK, ROCK, ROCK, 0x707070), WINTER = new Soil(stuff(SNOW, SNOW, SNOW), EARTH, ROCK, 0xD8E0E8);

	/** The sides of a block by its material (as in {@link Shot#block}): down, up, north, south, west, east. */
	static Stuff face(int material, int side) {
		int[] t = switch (material) {
			case 0 -> new int[] {DIRT, GRASS, TURF};
			case 1 -> new int[] {DIRT, DIRT, DIRT};
			case 3 -> new int[] {SAND, SAND, SAND};
			case 4 -> new int[] {4, 4, 4};
			case 5 -> new int[] {5, 5, 5};
			case 6 -> new int[] {SNOW, SNOW, SNOW};
			default -> new int[] {STONE, STONE, STONE};
		};
		int k = t[Math.min(side, 2)];
		return stuff(k, k, k);
	}
}
