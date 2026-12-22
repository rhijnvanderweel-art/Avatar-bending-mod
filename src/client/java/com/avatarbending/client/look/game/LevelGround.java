package com.avatarbending.client.look.game;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

import com.avatarbending.client.look.Ground;

/**
 * What the looks ask about the world, answered by the real one (decision 139): where the ground is, how light a place is
 * (the light on the block, day and night counted in, never quite dark so bending can always be seen), and whether water,
 * ice or glass stands between the eye and a place.
 */
final class LevelGround implements Ground {
	/** Blocks looked down for the ground. */
	private static final int DEPTH = 4;
	/** How dark a look gets at most. */
	private static final float DARKEST = 0.40f;

	private final BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
	private float sky = 1f, least;
	private Vec3 eye = Vec3.ZERO;
	private boolean wet;

	/** Once a tick: how bright the sky is now, and where the eye is. */
	void tick(Minecraft mc, ClientLevel level) {
		sky = mc.gameRenderer.mainCamera().attributeProbe().getValue(EnvironmentAttributes.SKY_LIGHT_FACTOR, 1f);
		least = mc.player != null && mc.player.hasEffect(MobEffects.NIGHT_VISION) ? 0.95f : DARKEST;
		eye = mc.gameRenderer.mainCamera().position();
		wet = fluid(level, eye.x, eye.y, eye.z);
	}

	private static ClientLevel level() {
		return Minecraft.getInstance().level;
	}

	@Override
	public double floor(double x, double y, double z) {
		ClientLevel level = level();
		if (level == null) return Double.NaN;
		int bx = Mth.floor(x), by = Mth.floor(y), bz = Mth.floor(z);
		for (int d = 0; d <= DEPTH; d++) {
			at.set(bx, by - d, bz);
			BlockState state = level.getBlockState(at);
			if (state.isAir()) continue;
			// one layer of snow stops nobody's foot, but it is the ground one sees
			VoxelShape shape = state.is(Blocks.SNOW) ? state.getShape(level, at) : state.getCollisionShape(level, at);
			if (!shape.isEmpty()) return by - d + shape.max(Direction.Axis.Y);
		}
		return Double.NaN;
	}

	@Override
	public boolean solid(double x, double y, double z) {
		ClientLevel level = level();
		if (level == null) return false;
		at.set(Mth.floor(x), Mth.floor(y), Mth.floor(z));
		BlockState state = level.getBlockState(at);
		return !state.isAir() && !state.getCollisionShape(level, at).isEmpty();
	}

	@Override
	public float light(double x, double y, double z) {
		ClientLevel level = level();
		if (level == null) return 1f;
		at.set(Mth.floor(x), Mth.floor(y), Mth.floor(z));
		float s = curve(level.getBrightness(LightLayer.SKY, at)) * sky, b = curve(level.getBrightness(LightLayer.BLOCK, at));
		return Math.max(least, DARKEST + (1f - DARKEST) * Math.max(s, b));
	}

	/** The same for a light the game hands over with a body ({@code packed}): right in the inventory's picture too. */
	float light(int packed) {
		float s = curve(packed >> 20 & 15) * sky, b = curve(packed >> 4 & 15);
		return Math.max(least, DARKEST + (1f - DARKEST) * Math.max(s, b));
	}

	/** The game's own curve from a light level to how bright it looks. */
	private static float curve(int level) {
		float l = level / 15f;
		return l / (4f - 3f * l);
	}

	// ------------------------------------------------------------------ what stands in the way

	private boolean fluid(ClientLevel level, double x, double y, double z) {
		at.set(Mth.floor(x), Mth.floor(y), Mth.floor(z));
		return !level.getBlockState(at).getFluidState().isEmpty();
	}

	@Override
	public boolean veiled(double x, double y, double z) {
		ClientLevel level = level();
		if (level == null) return false;
		double dx = x - eye.x, dy = y - eye.y, dz = z - eye.z, d = Math.sqrt(dx * dx + dy * dy + dz * dz);
		int steps = Math.min(72, (int) Math.ceil(d / 0.75));
		int lx = Integer.MIN_VALUE, ly = 0, lz = 0;
		for (int i = 1; i <= steps; i++) {
			double f = i / (double) steps;
			int bx = Mth.floor(eye.x + dx * f), by = Mth.floor(eye.y + dy * f), bz = Mth.floor(eye.z + dz * f);
			if (bx == lx && by == ly && bz == lz) continue;
			lx = bx;
			ly = by;
			lz = bz;
			at.set(bx, by, bz);
			BlockState state = level.getBlockState(at);
			if (state.isAir()) {
				if (wet) return true;
				continue;
			}
			if (state.getFluidState().isEmpty() == wet) return true;
			// ice, glass, slime: whole blocks that do not hide what is behind them
			if (!state.canOcclude() && state.isCollisionShapeFullBlock(level, at)) return true;
		}
		return false;
	}

	@Override
	public boolean veiledRoughly(double x, double y, double z) {
		ClientLevel level = level();
		return level != null && fluid(level, x, y, z) != wet;
	}
}
