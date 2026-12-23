package preview;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import com.avatarbending.client.look.Ink;
import com.avatarbending.client.look.OwnArm;
import com.avatarbending.client.look.Paint;
import com.avatarbending.client.look.Rand;
import com.avatarbending.client.look.fire.Boom;
import com.avatarbending.client.look.fire.Bow;
import com.avatarbending.client.look.fire.Comet;
import com.avatarbending.client.look.fire.Crown;
import com.avatarbending.client.look.fire.Daggers;
import com.avatarbending.client.look.fire.Guard;
import com.avatarbending.client.look.fire.Jets;
import com.avatarbending.client.look.fire.OwnBow;
import com.avatarbending.client.look.fire.Puffs;
import com.avatarbending.client.look.fire.Scorch;
import com.avatarbending.client.look.fire.Skin;
import com.avatarbending.client.look.fire.Torrent;

/** The moves the preview can show, by name. */
final class Shots {
	/** Fire Daggers through their bender's own eyes: lit, held up, then a strike of the combo (0: none). */
	private static Shot daggers(int strike) {
		return new Shot() {
			final Dummy d = dummy(0, 0, 0, 0, 0).play("fire/fire_daggers_start", 0, 8).play("fire/fire_daggers_loop", 8);

			{
				if (strike > 0) d.play("fire/fire_daggers_combo_" + strike, 30);
				d.hidden = own = true;
				d.hold = OwnArm.Hold.BLADES;
				see(0, 1.62f, 0, 0, 1.62f, 10, 70);
			}

			@Override
			void draw(Paint p, float t) {
			}

			@Override
			void held(Paint p, float t) {
				float grow = Rand.clamp01(t / 6f);
				for (int i = 0; i < 2; i++) {
					float[] b = d.blade[i];
					Paint.Move m = p.move(Daggers.own(d.arm[i], i == 0, b[0], new Matrix4f()));
					Daggers.draw(p, 0.85f * (1f + b[3]) * grow, grow, b[4], t + 7.3f * i, Ink.FIRE, i == 0 ? 5 : 11);
					m.back();
				}
			}
		};
	}

	/** The Fire Bow through its archer's own eyes: formed, an arrow on it, drawn. */
	private static Shot bow() {
		return new Shot() {
			final Dummy d = dummy(0, 0, 0, 0, 0);

			{
				d.hidden = own = true;
				see(0, 1.62f, 0, 0, 1.62f, 10, 70).when(2, 46, 4);
			}

			@Override
			void draw(Paint p, float t) {
			}

			@Override
			void held(Paint p, float t) {
				float pull = Rand.smooth(20, 28, t);
				Matrix4f frame = OwnBow.frame(pull, new Matrix4f());
				for (int i = 0; i < 2; i++) {
					OwnBow.arm(i == 0, pull, d.arm[i]);
					OwnArm.flesh(d.arm[i], i == 0, 0.8f, OwnArm.stretch(d.arm[i]), d.flesh[i]);
				}
				Vector3f hand = new Matrix4f(frame).invert().transformPosition(OwnBow.jaw());
				Vector3f nock = new Vector3f(0f, 0f, Bow.TIP_Z).lerp(new Vector3f(hand.x, hand.y, Math.min(hand.z, Bow.TIP_Z)), pull);
				Vector3f from = new Vector3f(nock).add(0.03f, 0f, 0f), dir = OwnBow.rest().sub(nock).normalize();
				Paint.Move m = p.move(frame);
				Bow.draw(p, Rand.back(Rand.clamp01(t / 12f)), pull, nock, t, Ink.FIRE, 5);
				Bow.arrow(p, from, dir, Rand.clamp01((t - 12) / 5f), Rand.clamp01((t - 28) / 12f), t, Ink.FIRE, 9);
				m.back();
			}
		};
	}

	/** Fire Slam as others see it: the ball over the fists, thrown from the top of the leap. */
	private static Shot slam(float x, float y, float z, float ax, float ay, float az, float fov, int until) {
		return new Shot() {
			final Dummy d = dummy(0, 0, 0, 0, 0);

			{
				d.play("fire/fire_slam", 0);
				see(x, y, z, ax, ay, az, fov).when(0, until, until > 30 ? 2 : 1);
			}

			@Override
			void tick(int t) {
				if (t == 6) stage.play(new Puffs.Gather(Ink.FIRE, 0.7f)).at(0, 2.5, 0);
				if (t == 17) {
					stage.play(new Boom(Ink.FIRE, 3.6f, 0, 1, 0, true)).at(0, 0.05, 3);
					stage.play(new Crown(Ink.FIRE, 3.6f)).at(0, 0.0, 3);
					stage.play(new Scorch(3.2f, 0, 1, 0, false)).at(0, 0.0, 3);
				}
			}

			@Override
			void draw(Paint p, float t) {
				Vector3f o = Main.ORIGIN;
				if (t >= 6 && t < 14) {
					Vector3f a = d.hand(true).add(d.hand(false)).mul(0.5f), b = d.shoulder(true).add(d.shoulder(false)).mul(-0.5f).add(a);
					a.add(b.mul(0.52f / b.length()));
					Puffs.held(p, a.x - o.x, a.y - o.y, a.z - o.z, 0.7f, Rand.clamp01((t - 5) / 9f), Ink.FIRE, 5);
				} else if (t >= 14 && t < 17) {
					float k = 1.2f * (t - 14);
					Vector3f v = new Vector3f(0, -2.5f, 2.8f).normalize();
					com.avatarbending.client.look.fire.Comet.draw(p, v.x * k - o.x, 2.5f + v.y * k - o.y, 0.2f + v.z * k - o.z, v.x, v.y, v.z, 0.84f * Rand.out(0.5f + (t - 14) * 0.25f, 2f), Rand.clamp01((t - 14) / 3f), k, Ink.FIRE, 5, t - 14);
				}
			}
		};
	}

	/** The bow in an archer's hands as others see it: formed, drawn, let go, a new arrow kneaded and nocked, put away. */
	private static Shot bowHeld(float x, float y, float z) {
		return new Shot() {
			final Dummy d = dummy(0, 0, 0, 0, 0);

			{
				d.play("fire/fire_bow_form", 0).play("fire/fire_bow_hold", 16).play("fire/fire_bow_draw", 24).play("fire/fire_bow_release", 44)
						.play("fire/fire_bow_reload", 57).play("fire/fire_bow_nock", 113).play("fire/fire_bow_hold", 121).play("fire/fire_bow_off", 128);
				see(x, y, z, 0, 1.25f, 0.1f, 50).when(0, 138, 6);
			}

			@Override
			void draw(Paint p, float t) {
				Vector3f o = Main.ORIGIN;
				if (t > 129) return;
				float pull = t >= 24 && t < 45 ? Rand.smooth(24, 32, t) : 0f, grow = Rand.back(Rand.clamp01(t / 12f));
				Matrix4f frame = new Matrix4f().translation(-o.x, -o.y, -o.z).mul(d.part[3]).translate(1 / 16f, 10 / 16f, 0).rotateX((float) Math.toRadians(-90)).rotateZ((float) Math.toRadians(-10));
				Vector3f fist = new Matrix4f().translation(-o.x, -o.y, -o.z).mul(d.part[2]).transformPosition(new Vector3f(-1 / 16f, 10 / 16f, 0));
				Vector3f hand = new Matrix4f(frame).invert().transformPosition(fist);
				Vector3f nock = new Vector3f(0f, 0f, Bow.TIP_Z).lerp(new Vector3f(hand.x, hand.y, Math.min(hand.z, Bow.TIP_Z)), pull);
				Vector3f from = new Vector3f(nock).add(0.03f, 0f, 0f), dir = new Vector3f(0.035f, 0.03f, 0.05f).sub(nock).normalize();
				Paint.Move m = p.move(frame);
				Bow.draw(p, grow, pull, nock, t, Ink.FIRE, 5);
				if (t > 12 && t < 45 || t > 119) Bow.arrow(p, from, dir, Rand.clamp01((t - 12) / 5f), Rand.clamp01((t - 32) / 12f), t, Ink.FIRE, 9);
				m.back();
				if (t >= 69 && t < 119) {
					Matrix4f palm = new Matrix4f().translation(-o.x, -o.y, -o.z).mul(d.part[2]).translate(-1 / 16f, 11 / 16f, 0).rotate(new org.joml.Quaternionf().rotationTo(0f, 0f, 1f, 0f, 1f, 0f));
					float g = Rand.clamp01((t - 69) / 40f);
					Paint.Move k = p.move(palm);
					Bow.arrow(p, new Vector3f(0f, 0f, -Bow.ARROW * 0.5f * g), new Vector3f(0, 0, 1), g, 0f, t, Ink.FIRE, 13);
					k.back();
				}
			}
		};
	}

	/**
	 * Only the body's motion: {@code body/air.gust} or a chain {@code body/water.tide_shield_start>water.tide_shield_loop}, seen
	 * from the front right ({@code side/...}: right from the side, {@code back/...}: over the left shoulder). {@code up/...} and
	 * {@code down/...} show it from the side with the bender looking up or down, {@code turn/...} with the head turned aside.
	 */
	private static Shot body(String name) {
		String[] ids = name.substring(name.indexOf('/') + 1).split(">");
		int skin = ids[0].startsWith("water") ? 1 : ids[0].startsWith("earth") ? 2 : ids[0].startsWith("air") ? 3 : 0;
		return new Shot() {
			{
				Dummy d = dummy(0, 0, 0, 0, skin);
				float at = 0;
				for (int i = 0; i < ids.length; i++) {
					String id = ids[i].replace('.', '/');
					float end = at + d.length(id);
					d.play(id, at, i < ids.length - 1 ? end : Float.MAX_VALUE);
					at = end;
				}
				if (name.startsWith("up/")) d.headPitch = -50;
				if (name.startsWith("down/")) d.headPitch = 50;
				if (name.startsWith("turn/")) d.headYaw = 35;
				if (name.startsWith("side/") || name.startsWith("up/") || name.startsWith("down/")) see(-3.6f, 1.2f, 0.35f, 0, 1.0f, 0.35f, 46);
				else if (name.startsWith("back/")) see(1.9f, 2.2f, -2.9f, 0, 1.0f, 0.4f, 50);
				else see(-2.3f, 1.55f, 3.0f, 0, 1.0f, 0.25f, 50);
				when(0, at + 2, Math.max(1, (float) Math.ceil(at / 20f)));
			}

			@Override
			void draw(Paint p, float t) {
			}
		};
	}

	/** Ember Skin: a firebender standing in fire that cannot hold on to them. */
	private static Shot skin(boolean self) {
		return new Shot() {
			{
				Dummy d = dummy(0, 0, 0, 0, 0);
				d.hidden = own = self;
				if (self) see(0, 1.62f, 0, 0, 1.62f, 3, 70);
				else see(1.9f, 1.7f, 2.7f, 0, 1.0f, 0, 50);
				when(0, 45, 3);
			}

			private float heat(float t) {
				return Rand.smooth(0f, 6f, t) * (1f - Rand.smooth(34f, 44f, t));
			}

			@Override
			void tick(int t) {
				Skin.tick(stage, 0, 0, 0, 1.8f, heat(t), Ink.FIRE);
			}

			@Override
			void draw(Paint p, float t) {
				Skin.draw(p, new Vector3f(0, 0, 0).sub(Main.ORIGIN), 1.8f, heat(t), self ? new Vector3f(aim).sub(cam) : null, Ink.FIRE, 5);
			}
		};
	}

	static Shot make(String name) {
		if (name.matches("(body|side|back|up|down|turn)/.*")) return body(name);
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
			case "fire/skin" -> skin(false);
			case "fire/skin_self" -> skin(true);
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
			case "fire/bow_held" -> bowHeld(3.0f, 1.9f, 3.0f);
			case "fire/bow_held_side" -> bowHeld(4.2f, 1.7f, 0.3f);
			case "fire/bow_held_back" -> bowHeld(1.6f, 2.3f, -3.6f);
			case "fire/bow_self" -> bow();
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
			case "fire/daggers_self" -> daggers(0).when(2, 28, 2);
			case "fire/daggers_self_1" -> daggers(1).when(30, 41, 1);
			case "fire/daggers_self_2" -> daggers(2).when(30, 41, 1);
			case "fire/daggers_self_3" -> daggers(3).when(30, 41, 1);
			case "fire/daggers_self_4" -> daggers(4).when(30, 45, 1);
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
			case "fire/slam" -> slam(8.5f, 5f, -6.5f, 0, 1.8f, 2.4f, 60, 46);
			case "fire/slam_near" -> slam(4.6f, 2.4f, 2.6f, 0, 1.3f, 0.8f, 55, 24);
			case "fire/slam_self" -> new Shot() {
				final Dummy d = dummy(0, 0, 0, 0, 0);

				{
					d.play("fire/fire_slam", 0);
					d.hidden = own = true;
					see(0, 1.62f, 0, 0, 1.0f, 10, 70).when(2, 46, 3);
				}

				@Override
				void tick(int t) {
					if (t == 16) {
						stage.play(new Boom(Ink.FIRE, 3.6f, 0, 1, 0, true)).at(0, 0.05, 3);
						stage.play(new Crown(Ink.FIRE, 3.6f)).at(0, 0.0, 3);
						stage.play(new Scorch(3.2f, 0, 1, 0, false)).at(0, 0.0, 3);
					}
				}

				@Override
				void draw(Paint p, float t) {
					Vector3f o = Main.ORIGIN, r = d.hand(true), l = d.hand(false);
					float in = Rand.clamp01(t / 9f);
					if (t < 14) Puffs.held(p, (r.x + l.x) * 0.5f - o.x, (r.y + l.y) * 0.5f + 0.30f - o.y, (r.z + l.z) * 0.5f + 0.15f - o.z, 0.30f, in, Ink.FIRE, 5);
				}
			};
			case "fire/fireball_self" -> new Shot() {
				final Dummy d = dummy(0, 0, 0, 0, 0);
				final Vector3f from = new Vector3f();

				{
					d.play("fire/fireball_r", 0);
					d.hidden = own = true;
					see(0, 1.62f, 0, 0, 1.62f, 10, 70).when(1, 12, 1);
				}

				@Override
				void draw(Paint p, float t) {
					float rel = 5f;
					if (t <= rel) return;
					Vector3f o = Main.ORIGIN;
					// let go by the server 0.8 blocks ahead of the eye; the fist is a little nearer and lower
					float gone = (t - rel) * 1.7f;
					from.set(0.02f, -0.12f, -0.15f);
					Comet.thrown(p, -0.32f - o.x, 1.37f - o.y, 0.8f + gone - o.z, from, 0, 0, 1.7f, 0.35f, Ink.FIRE, 7, t - rel);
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
		// the fire leaves the fists on the animation's release
		int out = kind == Torrent.Kind.STREAM ? 4 : 10;
		return new Shot() {
			{
				dummy(0, 0, 0, 0, 0).play(start, 0).play(loop, out + 2);
				when(out, out + 22, 2);
				if (self) {
					own = true;
					dummies.get(0).hidden = true;
					see(0, 1.62f, 0, 0, 1.62f, 10, 70);
				}
			}

			@Override
			void tick(int t) {
				if (t > out + 4) Torrent.tick(stage, 0, 1.62, 0, new Vector3f(0, 0, 1), range, radius, kind, ink, self, t);
			}

			@Override
			void draw(Paint p, float t) {
				if (t < out) return;
				Vector3f o = Main.ORIGIN;
				Dummy d = dummies.get(0);
				Vector3f r = d.hand(true), l = d.hand(false);
				Torrent.draw(p, r.sub(o), l.sub(o), new Vector3f(0, 1.62f, 0).sub(o), new Vector3f(0, 0, 1), range, radius, Math.min(1f, (t - out) / 5f), kind, ink, self, 3);
			}
		};
	}
}
