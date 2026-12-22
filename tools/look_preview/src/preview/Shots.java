package preview;

import org.joml.Vector3f;

import com.avatarbending.client.look.Ink;
import com.avatarbending.client.look.Paint;
import com.avatarbending.client.look.Rand;
import com.avatarbending.client.look.fire.Boom;
import com.avatarbending.client.look.fire.Bow;
import com.avatarbending.client.look.fire.Comet;
import com.avatarbending.client.look.fire.Crown;
import com.avatarbending.client.look.fire.Daggers;
import com.avatarbending.client.look.fire.Guard;
import com.avatarbending.client.look.fire.Jets;
import com.avatarbending.client.look.fire.Puffs;
import com.avatarbending.client.look.fire.Scorch;
import com.avatarbending.client.look.fire.Torrent;

/** The moves the preview can show, by name. */
final class Shots {
	static Shot make(String name) {
		if (name.startsWith("water/")) return WaterShots.make(name);
		if (name.startsWith("air/")) return AirShots.make(name);
		if (name.startsWith("earth/")) return EarthShots.make(name);
		if (name.startsWith("clash/")) return DuelShots.make(name);
		return switch (name) {
			case "fire/fireball" -> new Shot() {
				{
					dummy(0, 0, 0, 0, 0).play("fire/fireball_r", 0);
					when(2, 20, 2);
				}

				@Override
				void draw(Paint p, float t) {
					float rel = 6f;
					if (t < rel) return;
					float z = 0.9f + (t - rel) * 1.1f;
					Vector3f o = Main.ORIGIN;
					Comet.draw(p, -0.32f - o.x, 1.35f - o.y, z - o.z, 0, 0, 1, 0.35f, Math.min(1f, (t - rel) / 3f), (t - rel) * 1.5f, Ink.FIRE, 7, t);
				}
			};
			case "fire/fireball_close" -> new Shot() {
				{
					see(2.6f, 1.9f, 1.2f, 0, 1.3f, 0.2f, 60).when(0, 7, 1);
				}

				@Override
				void draw(Paint p, float t) {
					Vector3f o = Main.ORIGIN;
					Comet.draw(p, -o.x, 1.35f - o.y, 1.6f - o.z, 0, 0, 1, 0.35f, 1f, 9f, Ink.FIRE, 7, t);
				}
			};
			case "fire/burst" -> new Shot() {
				{
					see(2.8f, 2.2f, -2.4f, 0, 0.9f, 1.2f, 60).when(0, 22, 2);
				}

				@Override
				void tick(int t) {
					if (t == 0) {
						stage.play(new Boom(Ink.FIRE, 0.9f, 0, 1, 0, true)).at(0, 0.02, 1.2);
						stage.play(new Scorch(0.9f, 0, 1, 0, false)).at(0, 0.0, 1.2);
					}
				}

				@Override
				void draw(Paint p, float t) {
				}
			};
			case "fire/explosion" -> new Shot() {
				{
					see(8f, 5f, -7f, 0, 2f, 2f, 60).when(0, 33, 3);
				}

				@Override
				void tick(int t) {
					if (t == 0) stage.play(new Boom(Ink.FIRE, 3.4f, 0, 1, 0, true)).at(0, 0.05, 2);
				}

				@Override
				void draw(Paint p, float t) {
				}
			};
			case "fire/stream" -> torrent(Torrent.Kind.STREAM, Ink.FIRE, "fire/flame_stream_start", "fire/flame_stream_loop", 7.5f, 1.5f, false).see(5.5f, 3.2f, -1.5f, 0, 1.1f, 3.6f, 60);
			case "fire/stream_blue" -> torrent(Torrent.Kind.STREAM, Ink.BLUE_FIRE, "fire/flame_stream_start", "fire/flame_stream_loop", 7.5f, 1.5f, false).see(-4.5f, 2.2f, 1.5f, 0, 1.1f, 3.6f, 60);
			case "fire/stream_self" -> torrent(Torrent.Kind.STREAM, Ink.FIRE, "fire/flame_stream_start", "fire/flame_stream_loop", 7.5f, 1.5f, true);
			case "fire/inferno" -> torrent(Torrent.Kind.INFERNO, Ink.FIRE, "fire/inferno_blast_start", "fire/inferno_blast_loop", 14f, 3f, false).see(9.5f, 5.2f, -3.5f, 0, 1.4f, 6f, 60);
			case "fire/inferno_self" -> torrent(Torrent.Kind.INFERNO, Ink.FIRE, "fire/inferno_blast_start", "fire/inferno_blast_loop", 14f, 3f, true);
			case "fire/inferno_noon" -> torrent(Torrent.Kind.NOON, Ink.SUN_FIRE, "fire/inferno_blast_noon_start", "fire/inferno_blast_loop", 64f, 24f, false).see(34f, 22f, -20f, 0, 4f, 24f, 60);
			case "fire/inferno_noon_near" -> torrent(Torrent.Kind.NOON, Ink.SUN_FIRE, "fire/inferno_blast_noon_start", "fire/inferno_blast_loop", 64f, 24f, false).see(5f, 3f, -5f, 0, 1.6f, 1f, 60);
			case "fire/guard" -> new Shot() {
				{
					dummy(0, 0, 0, 0, 0).play("fire/flame_guard", 0);
					see(2.2f, 2.1f, 3.6f, 0, 1.15f, 0.4f, 55).when(0, 22, 2);
				}

				@Override
				void tick(int t) {
					if (t == 13) stage.play(new Guard.Block(Ink.FIRE, 0, 0, 1)).at(0, 1.2, 0.95);
				}

				@Override
				void draw(Paint p, float t) {
					if (t < 4) return;
					Vector3f o = Main.ORIGIN;
					Guard.draw(p, new Vector3f(0, 1.27f, 0.75f).sub(o), new Vector3f(0, 0, 1), 1.05f, Math.min(1f, (t - 4) / 5f), Ink.FIRE, false, 5);
				}
			};
			case "fire/bow" -> new Shot() {
				{
					see(1.05f, 1.75f, 1.0f, 0, 1.5f, 0.1f, 55).when(0, 44, 4);
				}

				@Override
				void draw(Paint p, float t) {
					Vector3f o = Main.ORIGIN;
					Paint.Move m = p.move(-o.x, 1.5f - o.y, -o.z);
					float bend = Rand.smooth(18, 26, t);
					Vector3f nock = new Vector3f(0.03f, 0, Bow.TIP_Z - 0.42f * bend);
					Bow.draw(p, Rand.back(Rand.clamp01(t / 12f)), bend, nock, t, Ink.FIRE, 5);
					Bow.arrow(p, nock, new Vector3f(0, 0, 1), Rand.clamp01((t - 12) / 5f), Rand.clamp01((t - 26) / 12f), t, Ink.FIRE, 5);
					m.back();
				}
			};
			case "fire/shot" -> new Shot() {
				{
					see(7.5f, 4f, -2f, 0, 1.4f, 7, 60).when(0, 22, 2);
				}

				@Override
				void tick(int t) {
					if (t == 0) stage.play(new com.avatarbending.client.look.fire.Shot(Ink.FIRE, 0, 0, 22, 1f, 18)).at(0, 1.5, 0);
				}

				@Override
				void draw(Paint p, float t) {
				}
			};
			case "fire/dagger" -> new Shot() {
				{
					see(0.95f, 1.75f, 0.45f, 0, 1.5f, 0.45f, 55).when(0, 33, 3);
				}

				@Override
				void draw(Paint p, float t) {
					Vector3f o = Main.ORIGIN;
					Paint.Move m = p.move(-o.x, 1.5f - o.y, -o.z);
					Daggers.draw(p, 0.85f * Rand.clamp01(t / 6f), Rand.clamp01(t / 6f), Rand.hump((t - 20) / 8f, 0.3f), t, Ink.FIRE, 5);
					m.back();
				}
			};
			case "fire/jets" -> new Shot() {
				{
					dummy(0, 0.6f, 0, 0, 0).play("fire/fire_jet_loop", 0);
					see(3.2f, 1.8f, 2.2f, 0, 1.0f, 0, 60).when(0, 22, 2);
				}

				@Override
				void tick(int t) {
					if (t == 0) stage.play(new Jets.Start(Ink.FIRE)).at(0, 0.02, 0);
					for (int s = -1; s <= 1; s += 2) Jets.trail(stage, 0.13 * s, 0.6, 0, new Vector3f(0, -1, 0), 1f, Ink.FIRE);
				}

				@Override
				void draw(Paint p, float t) {
					Vector3f o = Main.ORIGIN;
					for (int s = -1; s <= 1; s += 2) Jets.jet(p, new Vector3f(0.13f * s, 0.62f, 0).sub(o), new Vector3f(0, -0.97f, -0.24f), 0.5f, Ink.FIRE, false, 5 + s);
				}
			};
			case "fire/flight" -> new Shot() {
				{
					see(3.4f, 3.0f, 3.4f, 0, 1.9f, -0.4f, 60).when(0, 22, 2);
				}

				@Override
				void draw(Paint p, float t) {
					Vector3f o = Main.ORIGIN;
					for (int s = -1; s <= 1; s += 2) Jets.jet(p, new Vector3f(0.13f * s, 2f, -0.8f).sub(o), new Vector3f(0, 0, -1), 1.8f, Ink.FIRE, false, 5 + s);
					Jets.wave(p, new Vector3f(0, 2.05f, 1.35f).sub(o), new Vector3f(0, 0, 1), Rand.clamp01(t / 14f), Ink.FIRE, 3);
				}
			};
			case "fire/slam" -> new Shot() {
				{
					dummy(0, 0, 0, 0, 0).play("fire/fire_slam", 0);
					see(8.5f, 5f, -6.5f, 0, 1.8f, 2.4f, 60).when(0, 46, 2);
				}

				@Override
				void tick(int t) {
					if (t == 0) stage.play(new Puffs.Gather(Ink.FIRE, 0.7f)).at(0, 2.5, 0);
					if (t == 18) {
						stage.play(new Boom(Ink.FIRE, 3.6f, 0, 1, 0, true)).at(0, 0.05, 4);
						stage.play(new Crown(Ink.FIRE, 3.6f)).at(0, 0.0, 4);
						stage.play(new Scorch(3.2f, 0, 1, 0, false)).at(0, 0.0, 4);
					}
				}

				@Override
				void draw(Paint p, float t) {
					Vector3f o = Main.ORIGIN;
					if (t < 12) Puffs.held(p, -o.x, 2.5f - o.y, -o.z, 0.7f, Rand.clamp01(t / 9f), Ink.FIRE, 5);
				}
			};
			case "fire/puffs" -> new Shot() {
				{
					see(0, 1.6f, -4.2f, 0, 1.2f, 0, 55).when(0, 11, 1);
				}

				@Override
				void tick(int t) {
					if (t == 0) {
						stage.play(new Puffs.Out(Ink.FIRE, 0.8f)).at(1.6, 1.0, 0);
						stage.play(new Puffs.Cut(Ink.FIRE, 0.9f, 0, 0, 1, 0.5f)).at(0, 1.2, 0);
						stage.play(new Guard.Block(Ink.FIRE, 0, 0, -1)).at(-1.6, 1.2, 0);
					}
				}

				@Override
				void draw(Paint p, float t) {
				}
			};
			default -> throw new IllegalArgumentException("no shot " + name);
		};
	}

	private static Shot torrent(Torrent.Kind kind, Ink ink, String start, String loop, float range, float radius, boolean self) {
		return new Shot() {
			{
				dummy(0, 0, 0, 0, 0).play(start, 0).play(loop, 8);
				when(6, 28, 2);
				if (self) {
					own = true;
					dummies.get(0).hidden = true;
					see(0, 1.62f, 0, 0, 1.62f, 10, 70);
				}
			}

			@Override
			void tick(int t) {
				if (t > 10) Torrent.tick(stage, 0, 1.62, 0, new Vector3f(0, 0, 1), range, radius, kind, ink, self, t);
			}

			@Override
			void draw(Paint p, float t) {
				if (t < 6) return;
				Vector3f o = Main.ORIGIN;
				Dummy d = dummies.get(0);
				Vector3f r = self ? new Vector3f(-0.4f, 1.2f, 0.95f) : d.hand(true), l = self ? new Vector3f(0.4f, 1.2f, 0.95f) : d.hand(false);
				Torrent.draw(p, r.sub(o), l.sub(o), new Vector3f(0, 1.62f, 0).sub(o), new Vector3f(0, 0, 1), range, radius, Math.min(1f, (t - 6) / 5f), kind, ink, self, 3);
			}
		};
	}
}
