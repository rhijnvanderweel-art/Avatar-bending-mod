package koizillaframes;
import java.io.*;
import java.nio.*;
import java.nio.file.*;
import java.util.*;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import net.minecraft.resources.Identifier;
import com.avatarbending.client.render.KoizillaPoser;
import com.avatarbending.client.render.KoizillaRig;
import com.avatarbending.client.render.model.RigAsset;
import com.avatarbending.config.BendingConfig;
import com.avatarbending.config.ConfigTree;
import com.avatarbending.entity.KoizillaEntity;
/**
 * Runs the Koizilla's real poser ({@code KoizillaPoser}, compiled from {@code src/client}) through every action at the
 * config's own timings, three frames a tick as a game would draw them, and writes the skinned mesh at the moments that
 * matter (the wind-up, the tick a blow lands, the follow-through) for {@code render_frames.py} (decision 127). It prints
 * how far each palm is from the action's target, so a blow that lands short or late shows as a number.
 */
public class PoseFrames {
	static RigAsset rig;
	static Path out;
	static StringBuilder manifest = new StringBuilder("[\n");
	static int n = 0;
	static KoizillaEntity k;
	static KoizillaRig.Pose last;

	/** Advances the giant one tick (three frames), moving it by (dx, dz). */
	static void tick(double dx, double dz) {
		for (int f = 0; f < 3; f++) {
			float pt = f / 3f;
			k.x = k.xo + dx * pt;
			k.z = k.zo + dz * pt;
			last = KoizillaPoser.pose(rig, k, pt);
		}
		k.xo += dx; k.zo += dz; k.x = k.xo; k.z = k.zo;
		k.tickCount++;
		k.rider.tickCount++;
		if (k.rider.hurtTime > 0) k.rider.hurtTime--;
	}

	static void snap(String label, String view) throws IOException {
		Matrix4f[] ms = KoizillaRig.solve(rig, last);
		float[] pos = new float[rig.vertices * 3], nrm = new float[rig.vertices * 3];
		rig.skin(ms, pos, nrm);
		ByteBuffer b = ByteBuffer.allocate(pos.length * 4).order(ByteOrder.LITTLE_ENDIAN);
		for (float v : pos) b.putFloat(v);
		String file = String.format("f%03d.bin", n++);
		Files.write(out.resolve(file), b.array());
		Vector3f core = rig.marker(rig.marker("core"), ms, new Vector3f());
		Vector3f t = new Vector3f(k.target.x / k.scale(1f), (float) ((k.target.y + k.seat(1f)) / k.scale(1f)), k.target.z / k.scale(1f));
		Vector3f pl = rig.marker(rig.marker("palm_l"), ms, new Vector3f()), pr = rig.marker(rig.marker("palm_r"), ms, new Vector3f());
		System.out.printf(Locale.ROOT, "%-40s palm L %.2f R %.2f from the target (blocks: %.0f)%n", label, pl.distance(t), pr.distance(t), Math.min(pl.distance(t), pr.distance(t)) * 33.3);
		manifest.append(String.format(Locale.ROOT, "{\"file\":\"%s\",\"label\":\"%s\",\"view\":\"%s\",\"core\":[%f,%f,%f],\"target\":[%f,%f,%f],\"crouch\":%f,\"bow\":%f},%n",
				file, label, view, core.x, core.y, core.z, t.x, t.y, t.z, last.crouch, last.bow));
	}

	static void reset() {
		KoizillaPoser.clear();
		k = new KoizillaEntity();
		for (int i = 0; i < 30; i++) tick(0, 0);
	}

	static void act(int action, int arm, float mx, float my, float mz) {
		k.action = action; k.arm = arm; k.actionStart = k.tickCount; k.aimModel(mx, my, mz);
	}

	/** Runs the action until it is {@code age} ticks old and poses that very moment. */
	static void runTo(float age) {
		while (k.tickCount - k.actionStart < age) tick(0, 0);
		last = KoizillaPoser.pose(rig, k, 0f);
	}

	public static void main(String[] a) throws Exception {
		out = Paths.get(a[0]);
		Files.createDirectories(out);
		Path cfg = Files.createTempDirectory("cfg");
		BendingConfig.load(cfg, System.out::println);
		rig = RigAsset.get(Identifier.fromNamespaceAndPath("avatarbending", "models/rig/koizilla.abr"));
		ConfigTree.Section fists = BendingConfig.get().section("abilities.koizilla.fists");
		int ph = fists.i("punchHitTick"), pt = fists.i("punchTicks"), sh = fists.i("smashHitTick"), st = fists.i("smashTicks");
		int gt = fists.i("grabTakeTick"), gT = fists.i("grabTicks"), tr = fists.i("throwReleaseTick"), tT = fists.i("throwTicks");
		int sc = BendingConfig.get().i("abilities.koizilla.ice_spikes.castTicks");
		ConfigTree.Section dom = BendingConfig.get().section("abilities.koizilla.domain");
		System.out.printf("punch %d/%d smash %d/%d grab %d/%d throw %d/%d spikes %d domain %d+%d%n", ph, pt, sh, st, gt, gT, tr, tT, sc, dom.i("castTicks"), dom.i("holdTicks"));

		reset(); snap("standing", "front");
		reset();
		float walk = BendingConfig.get().f("koizilla.walkSpeed");
		for (int i = 0; i < 40; i++) tick(0, walk);
		snap("walking (stride 1)", "side");
		for (int i = 0; i < 6; i++) tick(0, walk);
		snap("walking (stride 2)", "side");

		reset(); act(KoizillaEntity.PUNCH, KoizillaEntity.RIGHT, -0.3f, 1.8f, 2.0f);
		runTo(ph * 0.48f); snap("punch: wind-up", "front3q");
		runTo(ph); snap("punch: impact (chest height)", "front3q");
		runTo(pt - 2); snap("punch: recovery", "front3q");
		reset(); act(KoizillaEntity.PUNCH, KoizillaEntity.LEFT, 0.25f, 0.15f, 1.0f);
		runTo(ph); snap("punch: impact (at its feet)", "side");

		reset(); act(KoizillaEntity.SMASH, KoizillaEntity.BOTH, 0f, 0f, 1.1f);
		runTo(sh * 0.55f); snap("smash: fists raised", "side");
		runTo(sh); snap("smash: impact (ground 37 blocks out)", "side");
		runTo(sh + 2); snap("smash: bounce", "front3q");
		reset(); act(KoizillaEntity.SMASH, KoizillaEntity.BOTH, 0f, 0f, 0.54f);
		runTo(sh); snap("smash: impact (near, 18 blocks)", "side");
		reset(); act(KoizillaEntity.SMASH, KoizillaEntity.BOTH, 0f, 0f, 1.44f);
		runTo(sh); snap("smash: impact (far, 48 blocks)", "side");

		reset(); act(KoizillaEntity.GRAB, KoizillaEntity.RIGHT, -0.3f, 0.0f, 1.0f);
		runTo(gt); snap("grab: the hand closes on the ground", "side");
		runTo(gT); k.hold = KoizillaEntity.HOLD_LUMP; k.action = KoizillaEntity.IDLE; for (int i = 0; i < 25; i++) tick(0, 0);
		snap("holding a lump", "front3q");
		act(KoizillaEntity.THROW, KoizillaEntity.RIGHT, -0.5f, 1.0f, 6.0f);
		runTo(tr * 0.62f); snap("throw: wound back", "front3q");
		k.hold = KoizillaEntity.HOLD_NONE;
		runTo(tr); snap("throw: release", "front3q");
		runTo(tr + 4); snap("throw: follow-through", "front3q");

		reset(); act(KoizillaEntity.SPIKES, KoizillaEntity.RIGHT, -0.4f, 0f, 3.0f);
		runTo(sc); snap("spikes: hand low", "front3q");
		runTo(sc + 4); snap("spikes: ripped up", "front3q");

		reset(); act(KoizillaEntity.DOMAIN, KoizillaEntity.BOTH, 0f, 0f, 0f);
		runTo(dom.i("castTicks") + 10); snap("domain: arms up, straining", "front");
		reset(); act(KoizillaEntity.RAISE, KoizillaEntity.BOTH, 0f, 0f, 2f);
		runTo(BendingConfig.get().i("abilities.koizilla.oceans_wrath.callTicks")); snap("Ocean's Wrath: raised", "front3q");
		act(KoizillaEntity.PUSH, KoizillaEntity.BOTH, 0f, 0f, 2f);
		runTo(8); snap("Ocean's Wrath: push", "front3q");

		reset(); k.swim = true;
		float swim = BendingConfig.get().f("koizilla.swimSpeed");
		for (int i = 0; i < 40; i++) tick(0, swim);
		snap("swimming", "front3q");

		reset(); k.rider.hurtTime = 10; tick(0, 0); tick(0, 0); tick(0, 0);
		snap("flinch", "front3q");

		manifest.setLength(manifest.length() - 2);
		manifest.append("\n]\n");
		Files.writeString(out.resolve("manifest.json"), manifest.toString());
		System.out.println("wrote " + n + " frames");
	}
}
