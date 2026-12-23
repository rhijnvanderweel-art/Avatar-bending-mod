package preview;

import org.joml.Vector3f;

import com.avatarbending.client.look.Ink;
import com.avatarbending.client.look.Paint;
import com.avatarbending.client.look.Path;
import com.avatarbending.client.look.Rand;
import com.avatarbending.client.look.water.Barrage;
import com.avatarbending.client.look.water.Cannon;
import com.avatarbending.client.look.water.Drops;
import com.avatarbending.client.look.water.Flow;
import com.avatarbending.client.look.water.Freeze;
import com.avatarbending.client.look.water.Ice;
import com.avatarbending.client.look.water.Icefall;
import com.avatarbending.client.look.water.Shield;
import com.avatarbending.client.look.water.Splash;
import com.avatarbending.client.look.water.Spout;
import com.avatarbending.client.look.water.Tentacle;
import com.avatarbending.client.look.water.Wave;
import com.avatarbending.client.look.water.Whip;

/** The water moves the preview can show, by name. */
final class WaterShots {
	static Shot make(String name) {
		return switch (name) {
			// the strokes themselves, side by side
			case "water/strokes" -> new Shot() {
				{
					see(0, 1.7f, -4.4f, 0, 1.3f, 0, 55).when(0, 15, 5);
				}

				@Override
				void draw(Paint p, float t) {
					Vector3f o = Main.ORIGIN;
					Path l = new Path();
					l.clear();
					for (int i = 0; i <= 30; i++) {
						float f = i / 30f;
						l.add(-2.6f + 1.5f * f - o.x, 1.7f + 0.35f * (float) Math.sin(f * 6f + t * 0.1f) - o.y, -o.z);
					}
					l.done();
					Flow.strand(p, l, 0.12f, f -> Flow.taper(f, 0.05f, 0.12f, 0.02f), 0.2f, 0.6f, 1f, Ink.WATER, 3);
					l.clear();
					for (int i = 0; i <= 30; i++) {
						float f = i / 30f;
						l.add(-2.6f + 1.5f * f - o.x, 1.0f + 0.25f * (float) Math.sin(f * 6f + t * 0.1f) - o.y, -o.z);
					}
					l.done();
					Flow.body(p, l, 16, 0.24f, (f, a) -> 0.24f * (float) Math.sqrt(Math.sin(f * Math.PI)), 0.2f, 0.6f, 1f, 0, Ink.WATER, 3);
					Flow.ball(p, 0f - o.x, 1.5f - o.y, -o.z, 0.55f, 0.1f, 0.4f, 1f, 0, Ink.WATER, 5);
					Flow.ball(p, 1.3f - o.x, 1.5f - o.y, -o.z, 0.55f, 0.35f, 0.4f, 1f, 1, Ink.MOON_WATER, 5);
					Flow.crown(p, 0f - o.x, 0.02f - o.y, 0.4f - o.z, 0, 1, 0, 0.4f, 0.6f, 0.25f, 1f, Ink.WATER, 3);
					Flow.swirl(p, 2.2f - o.x, 0.02f - o.y, 0.4f - o.z, 0.9f, 0f, 0.5f, 1f, 0, Ink.WATER, 3);
					Flow.star(p, 2.2f - o.x, 1.9f - o.y, -o.z, 0.4f, 0, Ink.MOON_WATER);
					l.line(-0.6f - o.x, 0.6f - o.y, -0.5f - o.z, 0.6f - o.x, 0.6f - o.y, -0.5f - o.z, 14);
					Flow.froth(p, l, 14, 0.16f, (f, a) -> 0.16f * (float) Math.sqrt(Math.sin(f * Math.PI)), 0.4f, 1f, Ink.WATER, 3);
				}
			};
			case "water/splash" -> new Shot() {
				{
					see(2.8f, 2.2f, -2.4f, 0, 0.6f, 1.2f, 60).when(0, 22, 2);
				}

				@Override
				void tick(int t) {
					if (t == 0) stage.play(new Splash(Ink.WATER, 1f, 0, 1, 0, true, true)).at(0, 0.02, 1.2);
				}

				@Override
				void draw(Paint p, float t) {
				}
			};
			case "water/whip" -> whip(false, Ink.WATER, 0, 33, 3);
			case "water/lash" -> whip(false, Ink.WATER, 40, 55, 1).see(5.4f, 2.6f, 0.6f, 0, 1.3f, 3.0f, 60);
			case "water/lash_self" -> whip(true, Ink.WATER, 40, 55, 1);
			case "water/whip_self" -> whip(true, Ink.WATER, 0, 33, 3);
			case "water/tentacles" -> tentacles(false, 1, 0, 30, 3);
			case "water/slap" -> tentacles(false, 1, 40, 52, 1).see(-7.5f, 4.2f, -3.5f, 0, 1.6f, 4.5f, 60);
			case "water/slam" -> tentacles(false, 3, 40, 55, 1).see(-7.5f, 4.2f, -3.5f, 0, 1.6f, 4.5f, 60);
			case "water/spin" -> tentacles(false, 4, 40, 57, 1).see(-8.5f, 7.0f, -7.5f, 0, 1.0f, 0.5f, 62);
			case "water/tentacles_self" -> tentacles(true, 1, 6, 30, 3);
			case "water/slap_self" -> tentacles(true, 1, 40, 52, 1);
			case "water/shield" -> shield(false, false, 0).see(2.6f, 2.1f, 4.6f, 0, 1.3f, 0.9f, 55);
			case "water/shield_side" -> shield(false, false, 1).see(-3.6f, 2.0f, -1.6f, 0, 1.3f, 1.0f, 55);
			case "water/shield_self" -> shield(true, false, 0);
			case "water/shield_moon" -> shield(false, true, 0).see(3.2f, 2.3f, 5.6f, 0, 1.4f, 0.9f, 60);
			case "water/shield_moon_self" -> shield(true, true, 0);
			case "water/crystals" -> new Shot() {
				{
					see(0, 1.5f, -3.8f, 0, 1.1f, 0, 55).when(0, 12, 3);
				}

				@Override
				void draw(Paint p, float t) {
					Vector3f o = Main.ORIGIN;
					Ice.lance(p, 1.6f - o.x, 1.7f - o.y, -o.z, 0.94f, 0.0f, 0.34f, 1f, 1f, 1f, Ink.ICE, 3);
					Ice.lance(p, 1.4f - o.x, 1.1f - o.y, -o.z, 0.94f, 0.0f, 0.34f, 1.9f, 1f, 1f, Ink.MOON_ICE, 4);
					Ice.crystal(p, -0.2f - o.x, 0 - o.y, -o.z, 0.1f, 1.8f, 0f, 0.32f, 6, 1f, 1f, Ink.ICE, 5, 0.7f, 0.3f);
					Ice.clear(p, -1.4f - o.x, 0 - o.y, -o.z, 0f, 2.2f, 0f, 0.6f, 7, 1f, 0, Ink.ICE, 6, 0.8f, 0.4f);
					Ice.crystal(p, -1.4f - o.x, 0 - o.y, -0.7f - o.z, 0.2f, 0.7f, -0.2f, 0.16f, 5, 1f, 1f, Ink.ICE, 7, 0.7f, 0.3f);
					Ice.flake(p, -2.8f - o.x, 1.5f - o.y, -o.z, 0, 0, -1, 0.9f, Rand.clamp01(t / 9f), 1f, 0f, Ink.ICE);
					Ice.flake(p, 0.6f - o.x, 0f - o.y, -1.1f - o.z, 0, 1, 0, 0.9f, 1f, 1f, 0f, Ink.MOON_ICE);
				}
			};
			case "water/spike" -> new Shot() {
				{
					see(4.2f, 2.0f, 1.0f, 0, 1.2f, 3.2f, 60).when(0, 14, 1);
				}

				@Override
				void tick(int t) {
					if (t == 0) stage.play(new Ice.Loose(false, 0, 0, 1, 1f)).at(0, 1.6, -1.2);
					if (t == 3) stage.play(new Ice.Break(false, 1f, 0, 0, -1, false)).at(0, 1.45, 6.2);
					if (t == 4) stage.play(new Ice.Break(false, 1f, 0, 1, 0, true)).at(-1.6, 0.0, 4.2);
				}

				@Override
				void draw(Paint p, float t) {
					Vector3f o = Main.ORIGIN;
					if (t < 3) {
						Ice.lance(p, 0 - o.x, 1.6f - 0.05f * t - o.y, -1.2f + 2.6f * t - o.z, 0, 0, 1, 1f, 1f, 1f, Ink.ICE, 3);
						Ice.wake(p, 0 - o.x, 1.6f - 0.05f * t - o.y, -1.2f + 2.6f * t - o.z, 0, 0, 1, 1f, Math.min(3f, 2.6f * t), Ink.WATER, 3);
					}
				}
			};
			case "water/wave" -> wave(4.5f, 2.2f, false).see(-5.5f, 3.0f, 3.5f, 0, 1.0f, 2.5f, 60);
			case "water/wave_front" -> wave(4.5f, 2.2f, false).see(3.5f, 2.2f, 9.5f, 0, 1.0f, 2.5f, 60);
			case "water/wave_back" -> wave(5.4f, 2.4f, false).see(-3.2f, 4.6f, -6.0f, 0.3f, 1.0f, 1.5f, 55);
			case "water/wave_moon" -> wave(12f, 5.5f, true).see(-15f, 7.0f, 10f, 0, 2.5f, 2.5f, 60);
			case "water/wave_self" -> ridden(4.5f, 2.2f, false, 0f);
			case "water/wave_moon_self" -> ridden(12f, 5.5f, true, 0f);
			case "water/wave_behind" -> ridden(5.4f, 2.4f, false, 4f);
			case "water/wave_moon_behind" -> ridden(12f, 5.5f, true, 4f);
			case "water/wave_charge" -> charge(false, false).see(3.4f, 2.2f, 3.4f, 0, 1.0f, -0.6f, 58);
			case "water/wave_charge_side" -> charge(false, false).see(-5.2f, 1.9f, 0.6f, 0, 1.0f, -0.6f, 58);
			case "water/wave_charge_moon" -> charge(true, false).see(4.6f, 2.6f, 5.0f, 0, 1.3f, -0.8f, 60);
			case "water/wave_charge_self" -> charge(false, true);
			case "water/wet" -> new Shot() {
				{
					see(4.5f, 3.6f, -3.5f, 0, 0, 1.5f, 60).when(0, 32, 4);
				}

				@Override
				void tick(int t) {
					if (t % 3 == 0 && t < 13) stage.play(new Wave.Wet(Ink.WATER, 0, 1, 5f)).at(0, 0, t * 0.6 - 2);
				}

				@Override
				void draw(Paint p, float t) {
				}
			};
			case "water/cannon_charge" -> cannon(false, false).when(0, 40, 4).see(1.9f, 1.9f, 2.4f, 0, 1.2f, 0.6f, 50);
			case "water/cannon" -> cannon(false, false).when(42, 58, 2).see(-6f, 3.2f, 1.5f, 0, 1.3f, 5.0f, 60);
			case "water/cannon_moon" -> cannon(false, true).when(42, 58, 2).see(-7f, 3.6f, 1.5f, 0, 1.3f, 6.0f, 62);
			case "water/cannon_self" -> cannon(true, false).when(20, 58, 3);
			case "water/cannon_moon_self" -> cannon(true, true).when(20, 58, 3);
			case "water/spout" -> spout(false).see(4.6f, 4.2f, 5.6f, 0, 3.2f, 0f, 60);
			case "water/spout_moon" -> spout(true).see(4.6f, 4.2f, 5.6f, 0, 3.2f, 0f, 60);
			case "water/freeze" -> freeze(false).see(-3.4f, 2.2f, 1.2f, 0, 1.0f, 4.2f, 60);
			case "water/freeze_close" -> freeze(false).when(8, 40, 4).see(-1.6f, 1.9f, 2.9f, 0, 1.0f, 5.4f, 60);
			case "water/freeze_moon" -> freeze(true).see(-4.4f, 3.4f, -0.6f, 0, 1.3f, 5.0f, 62);
			case "water/freeze_over" -> new Shot() {
				{
					dummy(0, 0, -4.5f, 0, 1).play("water/deep_freeze", 0);
					see(3.5f, 5.5f, -8.5f, 0, 0, 1.5f, 62).when(8, 41, 3);
				}

				@Override
				void tick(int t) {
					if (t == 8) stage.play(new Freeze.Over(false, 7f)).at(0, 0.02, 3);
				}

				@Override
				void draw(Paint p, float t) {
				}
			};
			case "water/icefall" -> icefall(false).see(-7.5f, 3.6f, 2.0f, 0, 3.2f, 5.0f, 70);
			case "water/icefall_ground" -> icefall(false).when(26, 48, 2).see(-4.5f, 2.6f, 1.6f, 0, 1.0f, 5.0f, 66);
			case "water/icefall_moon" -> icefall(true).see(-7.5f, 3.6f, 2.0f, 0, 3.2f, 5.0f, 70);
			case "water/barrage" -> barrage(false, false).see(2.6f, 2.0f, 3.4f, 0, 1.3f, 0.4f, 60);
			case "water/barrage_back" -> barrage(false, false).see(1.4f, 2.4f, -3.6f, 0, 1.2f, 1.0f, 60);
			case "water/barrage_moon" -> barrage(true, false).see(2.8f, 2.1f, 3.9f, 0, 1.3f, 0.4f, 62);
			case "water/barrage_self" -> barrage(false, true);
			case "water/barrage_moon_self" -> barrage(true, true);
			case "water/draw" -> new Shot() {
				{
					see(3.6f, 2.4f, -1.0f, 0, 0.9f, 1.6f, 60).when(0, 14, 1);
				}

				@Override
				void tick(int t) {
					if (t == 0) stage.play(new Drops.Draw(Ink.WATER, 0, 1.3f, -3.4f)).at(0, 0.05, 3.6);
				}

				@Override
				void draw(Paint p, float t) {
				}
			};
			default -> throw new IllegalArgumentException("no shot " + name);
		};
	}

	private static Shot tentacles(boolean self, int combo, float first, float last, float each) {
		return new Shot() {
			{
				dummy(0, 0, 0, 0, 1).play("water/water_whip_on", 0, 12).play("water/tentacle_loop", 12, 40).play("water/tentacle_combo_" + combo, 40);
				see(3.8f, 2.4f, 4.4f, 0, 1.7f, 0f, 55).when(first, last, each);
				if (self) {
					own = true;
					dummies.get(0).hidden = true;
					see(0, 1.62f, 0, 0, 1.62f, 10, 70);
				}
			}

			private final float hit = combo == 4 ? 8 : combo == 3 ? 7 : 5;

			@Override
			void tick(int t) {
				if (t != 40 + hit) return;
				if (combo == 4) {
					for (int i = 0; i < 6; i++) stage.play(new Splash(Ink.MOON_WATER, 1.1f, (float) Math.cos(i), 0.6f, (float) Math.sin(i), true, false)).at(Math.cos(i * 1.047) * 6, 0.05, Math.sin(i * 1.047) * 6);
				} else stage.play(new Splash(Ink.MOON_WATER, combo == 3 ? 3f : 2f, 0, 1, 0, true, true)).at(0, 0.02, 9);
			}

			@Override
			void draw(Paint p, float t) {
				Vector3f o = Main.ORIGIN;
				Dummy d = dummies.get(0);
				for (int k = 1; k >= -1; k -= 2) {
					Vector3f h = d.hand(k > 0);
					h.sub(o);
					Vector3f shoulder = self ? new Vector3f(-0.55f * k, 0.95f, 0.1f).sub(o) : d.part[k > 0 ? 2 : 3].transformPosition(new Vector3f(0, 0, 0)).sub(o);
					float grow = Rand.smooth(2, 12, t);
					Whip.sleeve(p, shoulder, h, self ? 0.10f : 0.17f, 2.5f, grow, Ink.MOON_WATER, 3);
					Tentacle.draw(p, h, new Vector3f(0, 0, 1), k, self ? 0.45f : 1f, grow, t >= 40 ? combo - 1 : -1, t - 40, hit, new Vector3f(0, 0.1f, 9f).sub(o), new Vector3f(0, 1, 0).sub(o), 7f, Ink.MOON_WATER, 3);
				}
			}
		};
	}

	private static Shot shield(boolean self, boolean moon, int first) {
		return new Shot() {
			{
				dummy(0, 0, 0, 0, 1).play("water/tide_shield_start", 0, 8).play("water/tide_shield_loop", 8);
				when(4, 34, 2);
				if (self) {
					own = true;
					dummies.get(0).hidden = true;
					see(0, 1.62f, 0, 0, 1.62f, 10, 70);
				}
			}

			private final Ink ink = moon ? Ink.MOON_WATER : Ink.WATER;
			private final float r = moon ? 2.4f : 1.6f;

			@Override
			void tick(int t) {
				if (t == 16) stage.play(new Shield.Hit(ink, 0, 0, 1, r, true)).at(0, 1.3, 1.4);
				if (t == 28) stage.play(new Shield.Gone(moon, 0, 0, 1, r, first == 1)).at(0, 1.3, 1.4);
			}

			@Override
			void draw(Paint p, float t) {
				Vector3f o = Main.ORIGIN;
				if (t < 28) Shield.draw(p, new Vector3f(0, 1.32f, 1.4f).sub(o), new Vector3f(0, 0, 1), r, Rand.clamp01((t - 6) / 5f), t < 16 ? 0 : t < 22 ? 1 : 2, moon, self, ink, 5);
			}
		};
	}

	private static Shot whip(boolean self, Ink ink, float first, float last, float each) {
		return new Shot() {
			{
				dummy(0, 0, 0, 0, 1).play("water/water_whip_on", 0, 12).play("water/water_whip_loop", 12).play("water/water_whip_strike_r", 40);
				see(2.6f, 2.0f, 2.6f, 0, 1.25f, 0.2f, 55).when(first, last, each);
				if (self) {
					own = true;
					dummies.get(0).hidden = true;
					see(0, 1.62f, 0, 0, 1.62f, 10, 70);
				}
			}

			@Override
			void tick(int t) {
				if (t == 45) stage.play(new Splash(ink, 0.8f, 0, 0, -1, false, true)).at(0, 1.6, 7);
			}

			@Override
			void draw(Paint p, float t) {
				Vector3f o = Main.ORIGIN;
				Dummy d = dummies.get(0);
				Vector3f r = d.hand(true);
				r.sub(o);
				Vector3f shoulder = self ? new Vector3f(-0.55f, 0.95f, 0.1f).sub(o) : d.part[2].transformPosition(new Vector3f(0, 0, 0)).sub(o);
				float grow = Rand.smooth(2, 12, t), away = 0;
				Whip.sleeve(p, shoulder, r, self ? 0.10f : 0.17f, 2.5f, grow, ink, 3);
				if (t >= 40) away = Whip.lash(p, r, new Vector3f(0, 1.62f, 7f).sub(o), t - 40, 5, 1, self ? 0.8f : 1f, ink, 3);
				if (away <= 0f) Whip.rest(p, r, new Vector3f(-1, 0, 0), new Vector3f(0, 0, 1), self ? 0.45f : 1f, grow, ink, 3);
			}
		};
	}

	private static Shot wave(float width, float height, boolean moon) {
		return new Shot() {
			{
				dummy(0, height * 0.85f, 0, 0, 1).play("water/crashing_wave_release", 0, 9).play("water/crashing_wave_ride", 9);
				when(0, 33, 3);
			}

			private final Ink ink = moon ? Ink.MOON_WATER : Ink.WATER;
			private float at;

			@Override
			void tick(int t) {
				if (t < 20) {
					Wave.spray(stage, 0, 0, t * 0.12, 0, 1, width, height, 0.12f, ink);
					dummies.get(0).pos.z = t * 0.12f;
				}
				if (t == 20) stage.play(new Wave.Crash(ink, 0, 1, width)).at(0, 0, 20 * 0.12 + height * 0.5);
			}

			@Override
			void draw(Paint p, float t) {
				Vector3f o = Main.ORIGIN;
				float z = Math.min(t, 20) * 0.12f, fall = Rand.smooth(20, 32, t), grow = Rand.smooth(0, 5, t);
				if (moon) Wave.draw(p, -o.x, -o.y, z - height * 0.95f - o.z, 0, 1, width * 0.86f, height * 0.72f * (1 - fall) * grow, 1f, 1f - fall, ink, 9);
				Wave.draw(p, -o.x, -o.y, z + fall * height * 0.8f - o.z, 0, 1, width, height * (1 - 0.92f * fall) * grow, Math.min(1.25f, grow + fall * 0.5f), 1f - fall * 0.9f, ink, 5);
			}
		};
	}

	/** The wave through its rider's own eyes, or from {@code behind} blocks behind them. */
	private static Shot ridden(float width, float height, boolean moon, float behind) {
		return new Shot() {
			{
				Dummy d = dummy(0, height * 0.85f, 0, 0, 1).play("water/crashing_wave_release", 0, 9).play("water/crashing_wave_ride", 9);
				d.hidden = own = behind == 0f;
				when(2, 41, 3);
			}

			private final Ink ink = moon ? Ink.MOON_WATER : Ink.WATER;

			private float z(float t) {
				return Math.min(t, 30) * 0.6f - 6f;
			}

			@Override
			void tick(int t) {
				if (t < 30) {
					Wave.spray(stage, 0, 0, z(t), 0, 1, width, height, 0.6f, ink);
					Wave.past(stage, 0, height * 0.85 + 1.62, z(t), 0, 1, 0.6f, ink);
				}
				if (t == 30) stage.play(new Wave.Crash(ink, 0, 1, width)).at(0, 0, z(t) + height * 0.5);
			}

			@Override
			void draw(Paint p, float t) {
				float z = z(t), fall = Rand.smooth(30, 42, t), grow = Rand.smooth(0, 5, t);
				dummies.get(0).pos.z = z;
				cam.set(0, height * 0.85f + 1.62f, z - behind);
				aim.set(0, height * 0.85f + 1.62f, z + 10);
				Vector3f o = Main.ORIGIN.set(cam);
				if (behind > 0f) {
					if (moon) Wave.draw(p, -o.x, -o.y, z - height * 0.95f - o.z, 0, 1, width * 0.86f, height * 0.72f * (1 - fall) * grow, 1f, 1f - fall, ink, 9);
					Wave.draw(p, -o.x, -o.y, z + fall * height * 0.8f - o.z, 0, 1, width, height * (1 - 0.92f * fall) * grow, Math.min(1.25f, grow + fall * 0.5f), 1f - fall * 0.9f, ink, 5);
				} else Wave.ride(p, -o.x, -o.y, z + fall * height * 0.8f - o.z, 0, 1, width, height, Math.min(1.25f, grow + fall * 0.5f), grow * (1 - 0.92f * fall), 1f - fall * 0.9f, ink, 5);
			}
		};
	}

	private static Shot charge(boolean moon, boolean self) {
		return new Shot() {
			{
				dummy(0, 0, 0, 0, 1).play("water/crashing_wave_charge", 0);
				when(4, moon ? 90 : 48, moon ? 8 : 4);
				if (self) {
					own = true;
					dummies.get(0).hidden = true;
					see(0, 1.62f, 0, 0, 1.62f, 10, 70);
				}
			}

			private final Ink ink = moon ? Ink.MOON_WATER : Ink.WATER;

			@Override
			void tick(int t) {
				if (t % 4 == 0) Drops.gather(stage, 0, 0, 0, 1.3f, 3, ink);
			}

			@Override
			void draw(Paint p, float t) {
				Vector3f o = Main.ORIGIN;
				Dummy d = dummies.get(0);
				Vector3f r = d.hand(true), l = d.hand(false);
				Wave.charge(p, new Vector3f(0, 0, 0).sub(o), 0, 1, r.sub(o), l.sub(o), Rand.clamp01(t / (moon ? 80f : 40f)), Rand.clamp01(t / 6f), moon && t >= 80, moon, self, ink, 5);
			}
		};
	}

	private static Shot cannon(boolean self, boolean moon) {
		return new Shot() {
			{
				dummy(0, 0, 0, 0, 1).play("water/water_cannon_charge", 0, 40).play("water/water_cannon_release", 40, 46).play("water/water_cannon_fire", 46);
				if (self) {
					own = true;
					dummies.get(0).hidden = true;
					see(0, 1.62f, 0, 0, 1.62f, 10, 70);
				}
			}

			private final Ink ink = moon ? Ink.MOON_WATER : Ink.WATER;

			@Override
			void tick(int t) {
				if (t == 42) stage.play(new Cannon.Fire(ink, 0, 0, 1, 1.4f)).at(0, 1.3, 0.8);
				if (t > 43) Cannon.tick(stage, 0, 1.4, 0.6, new Vector3f(0, 0, 1), 9, moon ? 1.1f : 0.55f, ink);
				if (t > 43 && t % 3 == 0) stage.play(new Splash(ink, moon ? 2f : 1.1f, 0, 0, -1, false, false)).at(0, 1.5, 10);
			}

			@Override
			void draw(Paint p, float t) {
				Vector3f o = Main.ORIGIN;
				Dummy d = dummies.get(0);
				Vector3f r = d.hand(true), l = d.hand(false);
				r.sub(o);
				l.sub(o);
				if (t < 42) Cannon.charge(p, r, l, new Vector3f(0, 0, 1), Rand.clamp01(t / 40f), moon, self, ink, 3);
				else {
					float g = Rand.clamp01((t - 42) / 3f);
					Cannon.jet(p, r, l, new Vector3f(0, 0, 1), new Vector3f(0, 1.62f, 0.8f + 9.2f * g).sub(o), moon ? 1.1f : 0.55f, g, moon, self, ink, 3);
				}
			}
		};
	}

	private static Shot spout(boolean moon) {
		return new Shot() {
			{
				dummy(0, 0, 0, 0, 1).play("water/water_spout_start", 0, 10).play("water/water_spout_loop", 10);
				when(0, 44, 4);
			}

			private final Ink ink = moon ? Ink.MOON_WATER : Ink.WATER;

			private float high(float t) {
				return 5f * Rand.smooth(0, 16, t);
			}

			@Override
			void tick(int t) {
				dummies.get(0).pos.y = high(t);
				Spout.tick(stage, 0, 0, 0, high(t), ink);
			}

			@Override
			void draw(Paint p, float t) {
				Vector3f o = Main.ORIGIN;
				dummies.get(0).pos.y = high(t);
				Spout.draw(p, -o.x, -o.y, -o.z, high(t), 0, 0, moon, ink, 3);
			}
		};
	}

	private static Shot freeze(boolean moon) {
		return new Shot() {
			private final float[][] at = moon ? new float[][] {{0, 5}, {1.5f, 6.1f}, {-1.4f, 6.3f}} : new float[][] {{0, 5}};

			{
				dummy(0, 0, 0, 0, 1).play("water/deep_freeze", 0);
				for (float[] a : at) dummy(a[0], 0, a[1], 180, 4);
				when(0, 44, 4);
			}

			@Override
			void tick(int t) {
				if (t == 1) stage.play(new Freeze.Ray(moon, 0.2f, -0.25f, 4.6f, 8f)).at(-0.2, 1.25, 0.4);
				if (t == 8) for (float[] a : at) stage.play(new Freeze.Bloom(moon, 1.8f)).at(a[0], 0.9, a[1]);
				if (t == 36) for (float[] a : at) stage.play(new Freeze.Shatter(moon, 1.8f)).at(a[0], 0.9, a[1]);
			}

			@Override
			void draw(Paint p, float t) {
				Vector3f o = Main.ORIGIN;
				if (t < 8 || t >= 36) return;
				int i = 0;
				for (float[] a : at) Freeze.cocoon(p, a[0] - o.x, -o.y, a[1] - o.z, 0.6f, 1.8f, t - 8, false, moon, 31 + 7 * i++);
				if (moon) Freeze.cluster(p, 0 - o.x, -o.y, 5.8f - o.z, 2.1f, 1.8f, t - 8, 77);
			}
		};
	}

	private static Shot icefall(boolean moon) {
		return new Shot() {
			private final Path trail = new Path();
			private final float size = moon ? 3.2f : 2.1f;
			private final int count = moon ? 1 : 6;

			{
				dummy(0, 0, 0, 0, 1).play("water/icefall", 0);
				when(4, 48, 4);
			}

			private float[] at(float t) {
				float k = Rand.clamp01(t / 10f), e = k * k * (3 - 2 * k);
				return new float[] {-0.8f + 0.8f * e, 0.2f + 5.8f * (float) Math.sin(k * Math.PI / 2), 1.2f + 3.8f * e};
			}

			@Override
			void tick(int t) {
				if (t == 6) stage.play(new Icefall.Mark(moon, 3.4f, 30f)).at(0, 0.01, 5);
				if (t > 6 && t < 26) {
					float[] a = at(t - 6);
					Icefall.tick(stage, a[0], a[1], a[2], size, moon);
				}
				if (t == 26) stage.play(new Icefall.Burst(moon, size)).at(0, 6, 5);
				for (int i = 0; i < count; i++) {
					if (t == 29 + i) {
						float a = i * 6.28f / count, d = count == 1 ? 0 : 1.6f;
						stage.play(new Ice.Break(moon, moon ? 3.2f : 1f, 0, 1, 0, true)).at(Math.cos(a) * d, 0.02, 5 + Math.sin(a) * d);
					}
				}
			}

			@Override
			void draw(Paint p, float t) {
				Vector3f o = Main.ORIGIN;
				if (t >= 6 && t < 26) {
					float[] a = at(t - 6);
					trail.clear();
					for (int i = 0; i <= 12; i++) {
						float[] b = at((t - 6) * i / 12f);
						trail.add(b[0] - o.x, b[1] - o.y, b[2] - o.z);
					}
					trail.done();
					Icefall.water(p, trail, t < 16 ? 1f : 1f - (t - 16) / 5f, a[0] - o.x, a[1] - o.y, a[2] - o.z, size, Rand.clamp01((t - 5) / 7f), Rand.clamp01((t - 16) / 10f), count, moon ? 3.2f : 1f, moon, 5);
				}
				for (int i = 0; i < count; i++) {
					float fall = t - 26, land = 3f + i;
					if (fall < 0 || fall > land) continue;
					float a = i * 6.28f / count, d = count == 1 ? 0 : 1.6f, y = 6f * (1f - fall / land), s = moon ? 3.2f : 1f;
					float x = (float) Math.cos(a) * d - o.x, z = 5 + (float) Math.sin(a) * d - o.z;
					Ice.lance(p, x, y + 0.6f * s - o.y, z, 0, -1, 0, s, 1f, 1f, Ice.ink(moon), 9 + i);
					Ice.wake(p, x, y + 0.6f * s - o.y, z, 0, -1, 0, s, 2.6f, moon ? Ink.MOON_WATER : Ink.WATER, i);
				}
			}
		};
	}

	private static Shot barrage(boolean moon, boolean self) {
		return new Shot() {
			private final int n = moon ? 3 : 7;
			private final float size = moon ? 1.9f : 1f;

			{
				dummy(0, 0, 0, 0, 1).play("water/frost_barrage_on", 0, 12).play("water/frost_barrage_loop", 12);
				when(0, 33, 3);
				if (self) {
					own = true;
					dummies.get(0).hidden = true;
					see(0, 1.62f, 0, 0, 1.62f, 10, 70);
				}
			}

			@Override
			void draw(Paint p, float t) {
				Vector3f o = Main.ORIGIN, d = new Vector3f(0, 0, 1);
				float g = Rand.clamp01(t / 10f);
				int left = t < 18 ? n : n - 1;
				Barrage.wheel(p, new Vector3f(0, 1.5f, 0).sub(o), d, g, moon, self, 3);
				for (int i = 0; i < left; i++) {
					double a = i * Math.PI * 2 / left + t * 0.035, r = moon ? 1.25 : 0.95, h = 1.8 * (i % 2 == 0 ? 0.62 : 0.88) + Math.sin(t * 0.12 + i) * 0.05;
					Barrage.spike(p, (float) (Math.sin(a) * r) - o.x, (float) h - o.y, (float) (Math.cos(a) * r) - o.z, d, size, Rand.clamp01(g * 1.6f - i * 0.6f / n), i, moon, self, 3);
				}
				if (t >= 18 && t < 26) {
					float z = 0.9f + (t - 18) * 2.6f;
					Ice.lance(p, -o.x, 1.4f - o.y, z - o.z, 0, 0, 1, size, 1f, 1f, Ice.ink(moon), 9);
					Ice.wake(p, -o.x, 1.4f - o.y, z - o.z, 0, 0, 1, size, Math.min(3.4f, z), moon ? Ink.MOON_WATER : Ink.WATER, 9);
				}
			}

			@Override
			void tick(int t) {
				if (t == 18) stage.play(new Ice.Loose(moon, 0, 0, 1, size)).at(0, 1.4, 0.9);
			}
		};
	}
}
