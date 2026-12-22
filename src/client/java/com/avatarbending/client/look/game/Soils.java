package com.avatarbending.client.look.game;

import java.lang.ref.WeakReference;
import java.util.HashMap;
import java.util.Map;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import com.avatarbending.client.look.Stuff;
import com.avatarbending.client.look.earth.Lift;
import com.avatarbending.client.look.earth.Soil;
import com.avatarbending.client.render.BlockCubes;
import com.avatarbending.client.render.EarthMaterial;

/**
 * What bent earth is made of in the game (decision 139): the real block of its ground, wearing the pictures its model has
 * and the tint it has at that very place, what lies under it, and the rock deeper down. Turf of a land this class does not
 * know shows its own underside inside.
 */
final class Soils {
	/** A block's look: its state, the colour of its tint there, and the one face shown on every side (-1 each its own). */
	private record Key(BlockState state, int tint, int face) {
	}

	/** Down, up and north in the order of the faces of {@link BlockCubes}. */
	private static final int DOWN = 0, UP = 1, NORTH = 2;
	private static final int MOST = 1024;
	private static final Map<Key, Stuff> KNOWN = new HashMap<>();
	private static WeakReference<Object> models = new WeakReference<>(null);

	private Soils() {
	}

	// ------------------------------------------------------------------ one block

	/** A block as it looks at a place. */
	static Stuff of(BlockState state, BlockPos at) {
		return stuff(state, at, -1);
	}

	/** The faces of real blocks lying near {@code at}, each on every side of its own (for a mass drawn as it lay). */
	static Lift.Faces faces(BlockPos at) {
		return (state, face) -> stuff(EarthMaterial.of(state), at, face);
	}

	private static Stuff stuff(BlockState state, BlockPos at, int face) {
		Object now = Minecraft.getInstance().getModelManager().getBlockStateModelSet();
		if (models.get() != now) {
			// the resource packs were loaded anew: other pictures in other places
			models = new WeakReference<>(now);
			KNOWN.clear();
			BlockCubes.clearCache();
		}
		BlockCubes.Material m = BlockCubes.material(state, at);
		int tint = -1;
		for (int kind : m.kinds()) {
			if (kind >= 0) {
				tint = BlockCubes.tint(state, kind, at);
				break;
			}
		}
		if (KNOWN.size() > MOST) KNOWN.clear();
		int there = tint;
		return KNOWN.computeIfAbsent(new Key(state, tint, face), k -> make(m, there, face));
	}

	private static Stuff make(BlockCubes.Material m, int tint, int face) {
		Stuff s = new Stuff();
		for (int side = 0; side < 3; side++) {
			int f = face >= 0 ? face : side == Stuff.TOP ? UP : side == Stuff.UNDER ? DOWN : NORTH;
			TextureAtlasSprite p = m.sprites()[f];
			int w = p.contents().width(), h = p.contents().height();
			// where it begins in the game's one big picture, from the corners it has in there
			int x = Math.round(p.getU0() * w / (p.getU1() - p.getU0())), y = Math.round(p.getV0() * h / (p.getV1() - p.getV0()));
			s.side(side, x, y, w, m.kinds()[f] >= 0 ? tint : 0xFFFFFF);
		}
		return s;
	}

	// ------------------------------------------------------------------ the ground

	/** The ground a block is the top of. */
	static Soil under(ClientLevel level, BlockState state, BlockPos at) {
		BlockState top = state.isSolid() ? state : Blocks.GRASS_BLOCK.defaultBlockState(), body = EarthMaterial.under(top), rock = rock(body);
		Stuff t = of(top, at), b = body == top ? inside(top, t, at) : of(body, at);
		return new Soil(t, b, rock == body ? b : of(rock, at), dust(level, body, at));
	}

	/** The same for a block the server named ({@code id}) at a place. */
	static Soil under(ClientLevel level, int id, double x, double y, double z) {
		return under(level, EarthMaterial.of(id), BlockPos.containing(x, y, z));
	}

	/** The ground at a place or right below it. */
	static Soil at(ClientLevel level, double x, double y, double z) {
		BlockPos ground = ground(level, x, y, z);
		return ground == null ? plain(level, Blocks.STONE.defaultBlockState(), BlockPos.containing(x, y, z)) : under(level, level.getBlockState(ground), ground);
	}

	/** One block all through. */
	static Soil plain(ClientLevel level, BlockState state, BlockPos at) {
		Stuff s = of(state, at);
		return new Soil(s, s, s, dust(level, state, at));
	}

	/** The solid block at a place or up to three below it; null when there is none. */
	static BlockPos ground(ClientLevel level, double x, double y, double z) {
		BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
		for (int d = 0; d <= 3; d++) {
			at.set(Mth.floor(x), Mth.floor(y + 0.1) - d, Mth.floor(z));
			BlockState state = level.getBlockState(at);
			if (!state.isAir() && state.getFluidState().isEmpty() && !state.getShape(level, at).isEmpty() && state.isSolid()) return at.immutable();
		}
		return null;
	}

	/** The colour of a block's dust: its own, as a map shows it. */
	static int dust(ClientLevel level, BlockState body, BlockPos at) {
		int rgb = body.getMapColor(level, at).col;
		return rgb == 0 ? Hue.PLAIN : rgb;
	}

	/** A block that lies on its own kind: turf we have no soil for shows its underside, everything else is itself all through. */
	private static Stuff inside(BlockState state, Stuff own, BlockPos at) {
		TextureAtlasSprite[] s = BlockCubes.material(state, at).sprites();
		return s[UP] != s[DOWN] && s[NORTH] != s[DOWN] ? own.core() : own;
	}

	/** The rock deeper down. */
	private static BlockState rock(BlockState body) {
		if (com.avatarbending.world.Soil.is(body) || body.is(Blocks.GRAVEL) || body.is(Blocks.CLAY)) return Blocks.STONE.defaultBlockState();
		if (body.is(Blocks.SAND)) return Blocks.SANDSTONE.defaultBlockState();
		if (body.is(Blocks.RED_SAND)) return Blocks.RED_SANDSTONE.defaultBlockState();
		return body;
	}
}
