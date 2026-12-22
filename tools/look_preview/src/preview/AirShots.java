package preview;

import org.joml.Vector3f;

import com.avatarbending.client.look.Haze;
import com.avatarbending.client.look.Ink;
import com.avatarbending.client.look.Paint;
import com.avatarbending.client.look.Path;
import com.avatarbending.client.look.Rand;
import com.avatarbending.client.look.air.Blade;
import com.avatarbending.client.look.air.Breeze;
import com.avatarbending.client.look.air.Funnel;
import com.avatarbending.client.look.air.Gust;
import com.avatarbending.client.look.air.Scooter;
import com.avatarbending.client.look.air.Sphere;
import com.avatarbending.client.look.air.Stomp;
import com.avatarbending.client.look.air.Swish;
import com.avatarbending.client.look.air.Tempest;
import com.avatarbending.client.look.air.Vortex;

/** The air moves the preview can show, by name. */
final class AirShots {
	private static final int DUST = 0x9C8D78;

	static Shot make(String name) {
		return switch (name) {
			// the strokes themselves, side by side
			case "air/strokes" -> new Shot() {
				{
					see(0, 1.7f, -4.4f, 0, 1.3f, 0, 55).when(0, 15, 5);
				}

				@Override
				void draw(Paint p, float t) {
					Vector3f o = Main.ORIGIN;
					Path l = new Path();
					for (int k = 0; k < 3; k++) {
						l.clear();
						for (int i = 0; i <= 14; i++) {
							float f = i / 14f;
							l.add(2.8f - 1.5f * f - o.x, 1.9f - 0.45f * k + 0.05f * (float) Math.sin(f * 5f + k) - o.y, -o.z);
						}
						Breeze.curl(l, -1, 0, 0, 0, 1, 0, 0.20f, 1.3f, 24);
						l.done();
						Breeze.stroke(p, l, 0.085f, 1f - 0.3f * k, 1f, 0, 3 + k);
					}
					Breeze.ring(p, 0f - o.x, 1.5f - o.y, -o.z, 0, 0, 1, 0.55f, 0.60f, t * 0.2f, 5.4f, 0.11f, 0.8f, 0.5f, 1f, 0, 5);
					Breeze.ring(p, 0f - o.x, 1.5f - o.y, -o.z, 0.3f, 0.95f, 0.1f, 0.85f, 0.95f, -t * 0.2f, 4.6f, 0.07f, 0.5f, 0.5f, 1f, 1, 6);
					Breeze.star(p, -1.6f - o.x, 2.1f - o.y, -o.z, 0.35f, 0f);
					Breeze.dash(p, -1.4f - o.x, 1.6f - o.y, -o.z, 1, 0, 0, 0.03f, 0.9f, 1f, 1);
					Breeze.dash(p, -1.2f - o.x, 1.5f - o.y, -o.z, 1, 0, 0, 0.02f, 0.6f, 1f, 2);
					for (int k = 0; k < 3; k++) {
						l.clear();
						Breeze.around(l, -2.0f - o.x, 0.6f - o.y, -o.z, 0, 1, 0, 0.6f, 0.75f, 0.1f * k, 0.1f * k + 0.1f, t * 0.3f + k * 2.1f, 1.8f, 16);
						l.done();
						Breeze.stroke(p, l, 0.09f, f -> Breeze.leaf(f, 0.09f), 0.8f, 0.5f, 1f, k, 11 + k);
					}
				}
			};
			case "air/gust" -> gust(false).see(3.8f, 2.1f, 1.6f, 0, 1.3f, 2.8f, 60);
			case "air/gust_back" -> gust(false).see(1.6f, 2.4f, -2.6f, -0.2f, 1.3f, 4f, 60);
			case "air/gust_self" -> gust(true);
			case "air/burst" -> new Shot() {
				{
					see(2.8f, 2.2f, -2.4f, 0, 0.9f, 1.2f, 60).when(0, 14, 1);
				}

				@Override
				void tick(int t) {
					if (t == 0) stage.play(new Gust.Burst(1.3f, 0, 0, 1, DUST)).at(0, 1.1, 1.2);
				}

				@Override
				void draw(Paint p, float t) {
				}
			};
			case "air/burst_wall" -> new Shot() {
				{
					see(2.8f, 2.2f, -2.4f, 0, 0.9f, 1.2f, 60).when(0, 14, 1);
				}

				@Override
				void tick(int t) {
					if (t == 0) stage.play(new Gust.Burst(1.3f, 0, 1, 0, DUST)).at(0, 0.02, 1.2);
				}

				@Override
				void draw(Paint p, float t) {
				}
			};
			case "air/fade" -> new Shot() {
				{
					see(2.8f, 2.2f, -1.4f, 0, 0.9f, 1.2f, 60).when(0, 14, 2);
				}

				@Override
				void tick(int t) {
					if (t == 0) stage.play(new Gust.Fade(1.6f, 0, 0, 1)).at(0, 1.3, 0.6);
				}

				@Override
				void draw(Paint p, float t) {
				}
			};
			case "air/blade" -> blade(false, 1.8f, 2.4f, 0f, Blade.GALE).see(4.6f, 2.6f, 1.6f, 0, 1.2f, 3.8f, 60);
			case "air/blade_back" -> blade(false, 1.8f, 2.4f, 0f, Blade.GALE).see(1.6f, 2.6f, -2.6f, -0.2f, 1.3f, 5f, 60);
			case "air/blade_self" -> blade(true, 1.8f, 2.4f, 0f, Blade.GALE);
			case "air/blade_small" -> blade(false, 0.6f, 1.2f, 0f, Blade.GALE).see(3.6f, 2.2f, 0.8f, 0, 1.2f, 2.6f, 60);
			case "air/staff" -> blade(false, 1.2f, 2.0f, 12f, Blade.STAFF).see(4.0f, 2.4f, 1.0f, 0, 1.2f, 3.4f, 60);
			case "air/slices" -> new Shot() {
				{
					see(3.6f, 2.0f, -0.6f, 0, 1.4f, 1.6f, 62).when(2, 5, 1);
				}

				@Override
				void draw(Paint p, float t) {
					Vector3f o = Main.ORIGIN;
					for (int k = 0; k < 4; k++) Blade.draw(p, -1.5f + k * 1.0f - o.x, 1.5f - o.y, 2.0f - o.z, 0, 0, 1, (float) Math.toRadians(45 * k), 0.8f, Blade.SLICE, 4f, t + 4, 3 + k);
				}
			};
			case "air/blade_charge" -> charge(false).see(2.6f, 2.0f, 3.2f, 0, 1.0f, 0, 55);
			case "air/blade_charge_self" -> charge(true);
			case "air/vortex" -> vortex(false, 9f).see(7.0f, 3.2f, 3.2f, 0, 1.3f, 4.4f, 62);
			case "air/vortex_back" -> vortex(false, 9f).see(1.9f, 2.6f, -2.8f, -0.2f, 1.3f, 5f, 60);
			case "air/vortex_self" -> vortex(true, 12f);
			case "air/scooter" -> scooter(false).see(3.0f, 1.8f, 1.6f, 0, 1.0f, -0.4f, 60);
			case "air/scooter_back" -> scooter(false).see(1.2f, 2.0f, -3.4f, 0, 0.9f, 0, 58);
			case "air/scooter_front" -> scooter(false).see(0.8f, 0.9f, 2.6f, 0, 0.8f, 0, 58);
			case "air/scooter_self" -> scooter(true);
			case "air/unwind" -> new Shot() {
				{
					see(2.6f, 1.8f, 2.4f, 0, 0.6f, 0, 55).when(0, 11, 1);
				}

				@Override
				void tick(int t) {
					if (t == 0) stage.play(new Scooter.Unwind(0.5f)).at(0, 0.45, 0);
				}

				@Override
				void draw(Paint p, float t) {
				}
			};
			case "air/sphere" -> sphere(false).see(3.4f, 2.3f, 3.2f, 0, 0.95f, 0, 58);
			case "air/sphere_self" -> sphere(true);
			case "air/sphere_hit" -> sphereAct(false);
			case "air/sphere_pop" -> sphereAct(true);
			case "air/stomp_charge" -> new Shot() {
				final Dummy d;

				{
					d = dummy(0, 0, 0, 0, 3).play("air/stomp_burst_charge", 0);
					see(2.8f, 2.0f, 3.0f, 0, 0.8f, 0, 55).when(2, 46, 4);
				}

				@Override
				void draw(Paint p, float t) {
					Vector3f o = Main.ORIGIN;
					Stomp.charge(p, new Vector3f(-o.x, -o.y, -o.z), new Vector3f(-0.12f - o.x, 0.58f - o.y, 0.66f - o.z), Rand.clamp01(t / 40f), Rand.clamp01(t / 5f), false, 5);
				}
			};
			case "air/stomp" -> stomp(8f, false).see(7.5f, 5.0f, 7.5f, 0, 0.6f, 0, 62).when(3, 14, 1);
			case "air/stomp_dust" -> stomp(8f, false).see(13f, 6.0f, 13f, 0, 1.6f, 0, 60).when(12, 100, 8);
			case "air/stomp_self" -> stomp(8f, true).when(3, 47, 4);
			case "air/cracks" -> stomp(8f, false).see(3.5f, 5.5f, 5.5f, 0.6f, 0, 0.8f, 62).when(8, 68, 20);
			case "air/twister" -> twister().see(8.5f, 3.4f, 8.5f, 0, 3.4f, 0, 62).when(4, 26, 2);
			case "air/twister_near" -> twister().see(3.6f, 1.7f, 3.6f, 0, 1.9f, 0, 70).when(20, 25, 1);
			case "air/twister_end" -> twister().see(8.5f, 3.4f, 8.5f, 0, 3.4f, 0, 62).when(28, 40, 2);
			case "air/twister_low" -> twister().see(4.6f, 1.2f, -6.5f, 0, 3.6f, 0, 66).when(20, 25, 1);
			case "air/tempest" -> tempest(false).see(5.0f, 1.2f, 5.0f, 0, 3.8f, 0, 60);
			case "air/tempest_under" -> tempest(false).see(1.4f, 0.4f, 1.8f, 0, 4.0f, 0, 80);
			case "air/tempest_level" -> tempest(false).see(4.4f, 4.6f, 4.4f, 0, 3.7f, 0, 60);
			case "air/tempest_self" -> tempest(true);
			case "air/launch" -> new Shot() {
				{
					see(7.5f, 3.0f, 7.5f, 0, 3.6f, 0, 66).when(1, 21, 2);
				}

				@Override
				void tick(int t) {
					if (t == 0) stage.play(new Tempest.Launch(14f, DUST)).at(0, 0, 0);
				}

				@Override
				void draw(Paint p, float t) {
				}
			};
			case "air/swish_slash" -> swish("air/gale_slash_release", 13).see(2.4f, 2.0f, 3.0f, 0, 1.1f, 0, 55);
			case "air/swish_twister" -> swish("air/twister", 18).see(2.4f, 2.0f, 3.0f, 0, 1.3f, 0, 55);
			case "air/swish_gust" -> swish("air/gust", 13).see(2.6f, 1.9f, 1.6f, 0, 1.1f, 0.3f, 55);
			case "air/swish_sphere" -> swish("air/wind_sphere_start", 12).see(2.4f, 2.0f, 3.0f, 0, 1.3f, 0, 55);
			case "air/landing" -> new Shot() {
				{
					dummy(0, 0, 0, 20, 3);
					see(2.4f, 1.6f, 2.8f, 0, 0.5f, 0, 50).when(0, 11, 1);
				}

				@Override
				void tick(int t) {
					if (t == 0) stage.play(new Swish.Landing(DUST)).at(0, 0, 0);
				}

				@Override
				void draw(Paint p, float t) {
				}
			};
			default -> throw new IllegalArgumentException("no such shot: " + name);
		};
	}

	/** Gust: thrown at 5 ticks, 1.6 blocks a tick. */
	private static Shot gust(boolean self) {
		return new Shot() {
			{
				Dummy d = dummy(0, 0, 0, 0, 3).play("air/gust", 0);
				d.hidden = self;
				own = self;
				if (self) see(0, 1.62f, 0, 0, 1.62f, 10, 70);
				when(4, 15, 1);
			}

			@Override
			void tick(int t) {
				if (t == 5) stage.play(new Gust.Loose(0, 0, 1, 0.8f)).at(0, 1.37, 0.7);
				if (t > 5) Gust.tick(stage, 0, 1.37, 0.7 + (t - 5) * 1.6, 0, 0, 1.6, 0.9f, DUST);
			}

			@Override
			void draw(Paint p, float t) {
				if (t < 5) return;
				Vector3f o = Main.ORIGIN;
				float flown = (t - 5) * 1.6f;
				Gust.draw(p, -o.x, 1.37f - o.y, 0.7f + flown - o.z, 0, 0, 1, 0.9f, flown, t - 5, 7);
			}
		};
	}

	private static Shot blade(boolean self, float hw, float speed, float roll, int kind) {
		return new Shot() {
			{
				Dummy d = dummy(0, 0, 0, 0, 3).play(kind == Blade.STAFF ? "air/staff_slash_r" : "air/gale_slash_release", 0);
				d.hidden = self;
				own = self;
				if (self) see(0, 1.62f, 0, 0, 1.62f, 10, 70);
				when(2, 9, 1);
			}

			@Override
			void tick(int t) {
				if (t > 3) Blade.tick(stage, 0, 1.37, 0.8 + (t - 3) * speed, 0, 0, speed, hw, DUST);
			}

			@Override
			void draw(Paint p, float t) {
				if (t < 3) return;
				Vector3f o = Main.ORIGIN;
				float flown = (t - 3) * speed;
				Blade.draw(p, -o.x, 1.37f - o.y, 0.8f + flown - o.z, 0, 0, 1, (float) Math.toRadians(roll), hw, kind, flown, t - 3, 7);
			}
		};
	}

	private static Shot charge(boolean self) {
		return new Shot() {
			final Dummy d;

			{
				d = dummy(0, 0, 0, 0, 3).play("air/gale_slash_charge", 0);
				d.hidden = self;
				own = self;
				if (self) see(0, 1.62f, 0, 0, 1.62f, 10, 70);
				when(0, 44, 4);
			}

			@Override
			void draw(Paint p, float t) {
				Vector3f o = Main.ORIGIN, h = self ? new Vector3f(-0.40f, -0.42f, 0.95f) : d.hand(true).sub(o);
				Blade.charge(p, new Vector3f(-o.x, -o.y, -o.z), 1.8f, h, Rand.clamp01(t / 40f), Rand.clamp01(t / 5f), self, 5);
			}
		};
	}

	private static Shot vortex(boolean self, float reach) {
		return new Shot() {
			final Dummy d, caught;

			{
				d = dummy(0, 0, 0, 0, 3).play("air/vortex_beam_loop", -40);
				d.hidden = self;
				own = self;
				caught = dummy(0, 0.15f, 2.7f, 180, 2);
				caught.hidden = self;
				if (self) see(0, 1.62f, 0, 0, 1.62f, 10, 70);
				when(0, 22, 2);
			}

			@Override
			void tick(int t) {
				Vortex.tick(stage, 0, 1.4, reach, 0, 0, 1, 0.9f);
			}

			@Override
			void draw(Paint p, float t) {
				Vector3f o = Main.ORIGIN;
				Vector3f r = self ? new Vector3f(-0.34f, 1.24f, 0.62f).sub(o) : d.hand(true).sub(o), l = self ? new Vector3f(0.34f, 1.24f, 0.62f).sub(o) : d.hand(false).sub(o);
				float grow = Rand.clamp01(t / 8f);
				Vortex.draw(p, r, l, new Vector3f(-o.x, 1.45f - o.y, reach - o.z), 0.9f, grow, self, 5);
				if (!self) Vortex.caught(p, -o.x, 0.15f - o.y, 2.7f - o.z, 0.55f, 1.8f, grow, 9);
			}
		};
	}

	private static Shot scooter(boolean self) {
		return new Shot() {
			{
				Dummy d = dummy(0, 0.84f, 0, 0, 3).play("air/air_scooter_loop", 0);
				d.hidden = self;
				own = self;
				if (self) see(0, 2.46f, 0, 0, 2.2f, 10, 70);
				when(0, 11, 1);
			}

			@Override
			void tick(int t) {
				Scooter.tick(stage, 0, 0, 0, 0, 0.6f, true, DUST);
			}

			@Override
			void draw(Paint p, float t) {
				Vector3f o = Main.ORIGIN;
				Scooter.draw(p, -o.x, 0.42f - o.y, -o.z, 0, 1, 0.42f, t * 0.7f, 1f, Rand.clamp01((t + 1) / 6f), self, 5);
			}
		};
	}

	private static Shot sphere(boolean self) {
		return new Shot() {
			{
				Dummy d = dummy(0, 0, 0, 20, 3);
				d.hidden = self;
				own = self;
				if (self) see(0, 1.62f, 0, 0, 1.62f, 10, 70);
				when(0, 22, 2);
			}

			@Override
			void tick(int t) {
				Sphere.tick(stage, 0, 0.9, 0, 1.7f, self);
			}

			@Override
			void draw(Paint p, float t) {
				Vector3f o = Main.ORIGIN;
				Sphere.draw(p, -o.x, 0.9f - o.y, -o.z, 1.7f, Rand.clamp01((t + 1) / 10f), self, 5);
			}
		};
	}

	private static Shot sphereAct(boolean pop) {
		return new Shot() {
			{
				dummy(0, 0, 0, 20, 3);
				see(3.8f, 2.6f, 3.6f, 0, 0.95f, 0, 60).when(0, pop ? 15 : 9, 1);
			}

			@Override
			void tick(int t) {
				if (t == 0) stage.play(pop ? new Sphere.Pop(1.7f, DUST) : new Sphere.Hit(1.7f)).at(0, 0.9, 0);
			}

			@Override
			void draw(Paint p, float t) {
				Vector3f o = Main.ORIGIN;
				if (!pop) Sphere.draw(p, -o.x, 0.9f - o.y, -o.z, 1.7f, 1f, false, 5);
			}
		};
	}

	/** The stamp on uneven ground; the dust bursts out 10 ticks after it and stands for 70. */
	private static Shot stomp(float r, boolean self) {
		return new Shot() {
			{
				Dummy d = dummy(0, 0, 0, 0, 3).play("air/stomp_burst_release", 0);
				d.hidden = self;
				own = self;
				if (self) see(0, 1.62f, 0, 0, 1.2f, 10, 70);
				for (int i = 0; i < 5; i++) {
					for (int k = 0; k < 4; k++) block(3 + i, 0, 1 + k, 0);
				}
				block(5, 1, 2, 0);
				block(5, 1, 3, 0);
				block(-5, 0, 2, 2);
				block(-4, 0, 3, 2);
				block(-5, 0, 3, 2);
				block(-5, 1, 3, 2);
				block(-3, 0, -5, 3);
				block(-2, 0, -5, 3);
			}

			@Override
			void tick(int t) {
				if (t == 3) stage.play(new Stomp.Crash(r, 10, 105, DUST)).at(0, 0, 0);
			}

			@Override
			void draw(Paint p, float t) {
				Vector3f o = Main.ORIGIN;
				float age = t - 13;
				if (age <= 0) return;
				float apart = Rand.clamp01((age - 70) / 20f), full = Rand.clamp01(age / 8f) * (1 - apart);
				Haze.draw(p, -o.x, -o.y, -o.z, r, 5f, t, full, apart, Ink.CLOUD, 0xFFFFFF, self, 5);
			}
		};
	}

	private static Shot twister() {
		return new Shot() {
			@Override
			void tick(int t) {
				Funnel.tick(stage, 0, 0, 0, 7f, DUST);
			}

			@Override
			void draw(Paint p, float t) {
				Vector3f o = Main.ORIGIN;
				Funnel.draw(p, -o.x, -o.y, -o.z, 7f, Rand.clamp01(t / 12f), Rand.clamp01((t - 30f) / 10f), 5);
			}
		};
	}

	private static Shot tempest(boolean self) {
		return new Shot() {
			{
				Dummy d = dummy(0, 3, 0, 40, 3).play("air/sky_tempest_loop", 0);
				d.hidden = self;
				own = self;
				if (self) see(0, 4.62f, 0, 0, 1.2f, 3.4f, 70);
				when(0, 33, 3);
			}

			@Override
			void tick(int t) {
				Tempest.tick(stage, 0, 3, 0);
			}

			@Override
			void draw(Paint p, float t) {
				Vector3f o = Main.ORIGIN;
				boolean leaving = t > 24;
				Tempest.draw(p, -o.x, 3f - o.y, -o.z, 1.8f, leaving ? Rand.clamp01(1 - (t - 24) / 10f) : Rand.clamp01(t / 8f), leaving, self, 5);
			}
		};
	}

	/** The strokes both hands leave through a whole animation. */
	private static Shot swish(String anim, int length) {
		return new Shot() {
			final Dummy d = dummy(0, 0, 0, 0, 3).play(anim, 0);
			final Swish.Trail right = new Swish.Trail(), left = new Swish.Trail();
			float last;

			{
				when(0, length, 1);
			}

			@Override
			void draw(Paint p, float t) {
				// the game draws many frames a tick: note the fists as often
				for (float u = last; u <= t + 1e-3f; u += 0.2f) {
					d.pose(u);
					Vector3f r = d.hand(true), l = d.hand(false);
					right.add(r.x, r.y, r.z, u);
					left.add(l.x, l.y, l.z, u);
				}
				last = t;
				d.pose(t);
				Vector3f o = Main.ORIGIN;
				right.draw(p, o.x, o.y, o.z, t, 1f, 0.11f, 3);
				left.draw(p, o.x, o.y, o.z, t, 1f, 0.11f, 4);
			}
		};
	}
}
