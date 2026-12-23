package preview;

import org.joml.Vector3f;

import com.avatarbending.client.look.Ink;
import com.avatarbending.client.look.Paint;
import com.avatarbending.client.look.Path;
import com.avatarbending.client.look.Rand;
import com.avatarbending.client.look.air.Swish;
import com.avatarbending.client.look.earth.Armor;
import com.avatarbending.client.look.earth.Boulder;
import com.avatarbending.client.look.earth.Chips;
import com.avatarbending.client.look.earth.Fists;
import com.avatarbending.client.look.earth.Grit;
import com.avatarbending.client.look.earth.Hewn;
import com.avatarbending.client.look.earth.Lift;
import com.avatarbending.client.look.earth.Pillar;
import com.avatarbending.client.look.earth.Soil;
import com.avatarbending.client.look.earth.Upheaval;
import com.avatarbending.client.look.earth.Veil;
import com.avatarbending.client.look.earth.Wall;
import com.avatarbending.client.look.earth.Wave;

/** The earth moves the preview can show, by name. */
final class EarthShots {
	/** Boulder Throw: raised, held a while, then thrown. */
	private static Shot boulder(boolean self) {
		return new Shot() {
			static final int RELEASE = 8, UP = 8, THROW = 30;
			/** Half its size, and how far before its bender it comes up. */
			static final float H = 0.8f, Z = 1.4f;
			private float near = -1f, nearBefore, low, lowBefore;

			{
				Dummy d = dummy(0, 0, 0, 0, 2).play("earth/boulder_raise", 0).play("earth/boulder_hold", 14).play("earth/boulder_throw", THROW);
				d.hidden = own = self;
				if (self) see(0, 1.62f, 0, 0, 1.62f, 10, 70);
				when(RELEASE, THROW + 13, 3);
			}

			@Override
			void tick(int t) {
				if (t == RELEASE) stage.play(new Upheaval(2.4f, 1f, Fake.MEADOW, 40)).at(0, 0, Z);
				if (t >= RELEASE && self) duck(y(t), t < THROW, t < RELEASE + UP ? 0.9f : 0.42f);
				if (t > RELEASE + UP && t < THROW) Boulder.tick(stage, 0, 1.6 - low, Z, 0, 0, 0, H * Boulder.seen(near), Fake.MEADOW, false);
				if (t > THROW) Boulder.tick(stage, 0, 1.6 - low, Z + (t - THROW) * 1.5, 0, 0, 1.5, H * Boulder.seen(near), Fake.MEADOW, true);
			}

			private float y(float t) {
				float grow = Rand.clamp01((t - RELEASE) / UP);
				return Rand.lerp(-H, 1.6f, 1f - (1f - grow) * (1f - grow)) + (grow < 1f ? 0f : 0.08f * (float) Math.sin(t * 0.15f));
			}

			/** As {@code EarthLooks} does it in the game. */
			private void duck(float y, boolean waits, float ease) {
				float n = waits ? Boulder.near((float) Math.hypot(Z, y - 1.62f)) : 0f, l = waits ? n * Boulder.duck(0, y - 1.62f, Z, H * Boulder.seen(n), 0, 0, 1, y) : 0f;
				if (near < 0f) {
					near = n;
					low = l;
				}
				nearBefore = near;
				lowBefore = low;
				near += (n - near) * ease;
				low += (l - low) * ease;
			}

			@Override
			void draw(Paint p, float t) {
				if (t < RELEASE) return;
				Vector3f o = Main.ORIGIN;
				float grow = Rand.clamp01((t - RELEASE) / UP), part = t - (float) Math.floor(t), y = y(t) - Rand.lerp(lowBefore, low, part), h = H * Boulder.seen(Rand.lerp(nearBefore, Math.max(0f, near), part));
				if (t < THROW) Boulder.held(p, -o.x, y - o.y, Z - o.z, h, Fake.MEADOW, grow, t, 9);
				else Boulder.thrown(p, -o.x, y - o.y, Z + (t - THROW) * 1.5f - o.z, 0, 0, 1.5f, h, Fake.MEADOW, (t - THROW) * 1.5f, 9);
			}
		};
	}

	/** Stone Wall: up, standing, then crumbling (or pushed off). */
	private static Shot wall(boolean self, boolean push) {
		return new Shot() {
			static final int RELEASE = 6, END = 30, HIGH = 4, Z = 2;
			final Wall.Column[] columns = new Wall.Column[5];
			int at = Z;

			{
				Dummy d = dummy(0.5f, 0, 0, 0, 2).play("earth/stone_wall_start", 0, RELEASE + 1).play("earth/stone_wall_loop", RELEASE + 1, END).play(push ? "earth/boulder_throw" : "earth/stone_wall_end", END);
				d.hidden = own = self;
				if (self) see(0.5f, 1.62f, 0, 0.5f, 1.62f, 10, 70);
				when(RELEASE, END + 11, 3);
			}

			@Override
			void tick(int t) {
				if (t == RELEASE) {
					stage.play(new Wall.Sweep(0, 1, 5)).at(0.5, 0, Z + 0.5);
					for (int i = 0; i < 5; i++) {
						int x = i - 2;
						columns[i] = stage.play(new Wall.Column(HIGH, Math.abs(i - 2), Fake.MEADOW, (dx, dy, dz) -> stands(x + dx, dy, Z + dz), 5 + i * 20));
						columns[i].at(x + 0.5, 0, Z + 0.5);
					}
				}
				if (t >= RELEASE && t < RELEASE + HIGH) for (int x = -2; x <= 2; x++) block(x, t - RELEASE, Z, 1);
				if (push && t >= END && t <= END + 8) {
					if (t == END) for (Wall.Column c : columns) c.push(0, 1);
					for (int x = -2; x <= 2; x++) for (int y = 0; y < HIGH; y++) {
						unblock(x, y, at);
						if (t < END + 8) block(x, y, at + 1, 1);
					}
					at++;
				} else if (!push && t >= END && t < END + HIGH) for (int x = -2; x <= 2; x++) unblock(x, HIGH - 1 - (t - END), Z);
			}

			@Override
			void draw(Paint p, float t) {
			}
		};
	}

	/** Rising Pillar straight up under the bender. */
	private static Shot pillar(boolean self) {
		return new Shot() {
			static final int RELEASE = 6, HIGH = 16;
			final Dummy d = dummy(0, 0, 0, 0, 2).play("earth/rising_pillar_start", 0, RELEASE + 1).play("earth/rising_pillar_loop", RELEASE + 1, RELEASE + HIGH).play("earth/rising_pillar_end", RELEASE + HIGH);

			{
				d.hidden = own = self;
				see(7f, 6f, -8.5f, 0, 6f, 0, 65);
				when(RELEASE, RELEASE + HIGH + 28, 4);
			}

			@Override
			void tick(int t) {
				if (t == RELEASE) {
					stage.play(new Upheaval(3.2f, 1.6f, Fake.MEADOW, 44).under(1.2f)).at(0, 0, 0);
					stage.play(new Pillar(new Soil(Fake.ROCK, Fake.ROCK, Fake.ROCK, 0x707070), (dx, dy, dz) -> stands(dx, dy, dz))).at(0, 0, 0);
				}
				if (t >= RELEASE && t < RELEASE + HIGH) for (int k = 0; k < 4; k++) block(-(k & 1), t - RELEASE, -(k >> 1), 2);
				d.pos.y = Math.max(0, Math.min(HIGH, t - RELEASE + 1));
			}

			@Override
			void draw(Paint p, float t) {
				d.pos.y = Math.max(0, Math.min(HIGH, t - RELEASE + 1));
				if (own) {
					cam.set(0, d.pos.y + 1.62f, 0);
					aim.set(0.6f, d.pos.y - 1.2f, 2.2f);
					fov = 70;
				}
			}
		};
	}

	/** Rising Pillar looking ahead: the bridge, {@code turn} radians off the grid. */
	private static Shot bridge(boolean self, float turn) {
		return new Shot() {
			static final float LONG = 14f;
			final float dx = -(float) Math.sin(turn), dz = -(float) Math.cos(turn);
			final java.util.Set<String> used = new java.util.HashSet<>();
			final java.util.List<java.util.List<int[]>> steps = new java.util.ArrayList<>();

			{
				Dummy d = dummy(0, 0, 0, (float) Math.toDegrees(-turn), 2).play("earth/stone_wall_start", 0, 7).play("earth/stone_wall_end", 14);
				d.hidden = own = self;
				if (self) see(0, 1.62f, 0, 0, 0.4f, 6, 70);
				when(4, 37, 3);
			}

			@Override
			void tick(int t) {
				float fx = -dx * LONG, fz = -dz * LONG;
				// as the server does it: four steps of half a block a tick, those that bring no new stone left out
				if (t == 4) for (float s = 0f; s <= LONG + 1f; s += 0.5f) {
					java.util.List<int[]> step = new java.util.ArrayList<>();
					for (int w = -1; w <= 1; w += 2) {
						int[] at = {(int) Math.floor(fx + dx * s - dz * w * 0.5f), (int) Math.floor(fz + dz * s + dx * w * 0.5f)};
						if (used.add(at[0] + " " + at[1])) step.add(at);
					}
					if (!step.isEmpty()) steps.add(step);
				}
				if (t == 4) stage.play(new Pillar.Bridge(dx, dz, LONG, 2f, fx, fz, new Soil(Fake.ROCK, Fake.ROCK, Fake.ROCK, 0x707070), (x, y, z) -> stands((int) Math.floor(fx) + x, y, (int) Math.floor(fz) + z)))
						.at(Math.floor(fx), 0, Math.floor(fz));
				if (t > 4) for (int g = 0; g < 4 && !steps.isEmpty(); g++) for (int[] at : steps.remove(0)) block(at[0], 0, at[1], 2);
			}

			@Override
			void draw(Paint p, float t) {
			}
		};
	}

	/** The suit on every part of a dummy. */
	private static void suit(Paint p, Dummy d, Soil soil, float age, int wear) {
		Vector3f o = Main.ORIGIN;
		for (int i = 0; i < 6; i++) {
			Paint.Move m = p.move(new org.joml.Matrix4f().translation(-o.x, -o.y, -o.z).mul(d.part[i]));
			Armor.draw(p, i, soil, age, wear, 11);
			m.back();
		}
	}

	private static Shot armor(int wear, float yaw) {
		return new Shot() {
			{
				dummy(0, 0, 0, yaw, 2).play("earth/stone_armor_on", 0);
				when(1, 34, 3);
			}

			@Override
			void tick(int t) {
				if (t == 0) stage.play(new Upheaval(1.8f, 0.8f, Fake.MEADOW, 36)).at(0, 0, 0);
			}

			@Override
			void draw(Paint p, float t) {
				suit(p, dummies.get(0), Fake.MEADOW, t, wear);
			}
		};
	}

	private static Shot fists(String move, int start) {
		return new Shot() {
			/** When the blow of this move lands, and the hand it is struck with. */
			final int hit = move.endsWith("combo_1") ? 4 : move.endsWith("combo_2") ? 4 : move.endsWith("combo_3") ? 6 : -1;
			final boolean striking = !move.endsWith("combo_2"), lands = move.endsWith("combo_1");
			final Swish.Trail right = new Swish.Trail(), left = new Swish.Trail();
			final Dummy d = dummy(0, 0, 0, 0, 2).play("earth/stone_fists_on", 0, 12).play("earth/stone_fists_loop", 12).play(move, start);
			float last = start;

			{
				when(1, 34, 3);
			}

			@Override
			void tick(int t) {
				if (hit < 0 || t != start + hit) return;
				d.pose(t);
				Vector3f h = new Vector3f(d.hand(striking));
				d.pose(t - 1f);
				Vector3f way = new Vector3f(h).sub(d.hand(striking)).normalize().add(0f, 0f, 0.5f).normalize();
				stage.play(new Fists.Blow(way.x, way.y, way.z, 1f)).at(h.x + way.x * 0.3, h.y + way.y * 0.3, h.z + way.z * 0.3);
				if (lands) stage.play(new Chips(Fake.MEADOW, 1f, 0f, 0f, 1f)).at(h.x, h.y, h.z + 0.45);
			}

			@Override
			void draw(Paint p, float t) {
				Vector3f o = Main.ORIGIN;
				if (hit >= 0) {
					for (float u = last; u <= t + 1e-3f; u += 0.2f) {
						d.pose(u);
						Vector3f r = new Vector3f(d.hand(true)), l = d.hand(false);
						right.add(r.x, r.y, r.z, u);
						left.add(l.x, l.y, l.z, u);
					}
					last = Math.max(last, t);
					d.pose(t);
					stroke(p, right.line(o.x, o.y, o.z, t), 5);
					stroke(p, left.line(o.x, o.y, o.z, t), 6);
				}
				float since = t - start - hit, hot = hit < 0 ? 0f : since < 0f ? Rand.smooth(-3f, 0f, since) : 1f - Rand.smooth(1f, 7f, since);
				for (int i = 2; i < 4 && !own; i++) {
					Paint.Move m = p.move(new org.joml.Matrix4f().translation(-o.x, -o.y, -o.z).mul(d.part[i]));
					Fists.draw(p, i == 2, Fake.MEADOW, t, move.endsWith("block") ? Rand.clamp01((t - start) / 4f) : 0f, (i == 2) == striking ? hot : 0f, t, 5 + i, false);
					m.back();
				}
			}

			@Override
			void held(Paint p, float t) {
				float since = t - start - hit, hot = hit < 0 ? 0f : since < 0f ? Rand.smooth(-3f, 0f, since) : 1f - Rand.smooth(1f, 7f, since);
				for (int i = 0; i < 2; i++) {
					Paint.Move m = p.move(d.arm[i]);
					Fists.draw(p, i == 0, Fake.MEADOW, t, move.endsWith("block") ? Rand.clamp01((t - start) / 4f) : 0f, (i == 0) == striking ? hot : 0f, t, 7 + i, true);
					m.back();
				}
			}

			private void stroke(Paint p, Path line, int seed) {
				if (line != null) Grit.leaf(p, line, 0.17f, Rand.smooth(0.45f, 1.3f, line.length()), seed);
			}
		};
	}

	/** A shot seen through its bender's own eyes. */
	private static Shot self(Shot s) {
		s.dummies.get(0).hidden = s.own = true;
		s.dummies.get(0).hold = com.avatarbending.client.look.OwnArm.Hold.STONES;
		return s.see(0, 1.62f, 0, 0, 1.62f, 10, 70);
	}

	/** The stones of a suit coming off: let go, or broken. */
	private static Shot shed(boolean broken) {
		return new Shot() {
			{
				dummy(0, 0, 0, 0, 2);
				see(1.9f, 1.9f, 3.1f, 0, 0.8f, 0, 50).when(0, 22, 2);
			}

			@Override
			void tick(int t) {
				if (t == 0) stage.play(new Chips.Shed(Fake.MEADOW, 0.36f, 1.8f, 26, broken ? 1f : 0.35f)).at(0, 0.05, 0);
			}

			@Override
			void draw(Paint p, float t) {
			}
		};
	}

	/** Earth Wave: raised, ridden ahead over a step in the ground, then left. */
	private static Shot wave(boolean self, int still) {
		return new Shot() {
			static final int OFF = 44;
			final Wave wave = new Wave((x, y, z) -> z > 9 ? Fake.DESERT : Fake.MEADOW);
			final Dummy d = dummy(0, 0, 0, 0, 2).play("earth/earth_wave_start", 0, 8).play("earth/earth_wave_loop", 8, OFF).play("earth/earth_wave_end", OFF);

			{
				d.hidden = own = wave.own = self;
				when(1, 57, 4);
				for (int x = -5; x <= 5; x++) for (int z = 5; z < 8; z++) block(x, 0, z, 0);
			}

			float way(float t) {
				float m = Math.max(0, Math.min(t, OFF) - still);
				return m < 8 ? m * m * 0.45f / 16f : (m - 4) * 0.45f;
			}

			float ground(float t) {
				float z = way(t);
				return Rand.smooth(3.6f, 4.8f, z) * (1f - Rand.smooth(7.6f, 8.8f, z));
			}

			@Override
			void tick(int t) {
				if (t == 0) {
					stage.play(wave).at(0, 0, 0);
					stage.play(new Upheaval(2.8f, 0.9f, Fake.MEADOW, 36)).at(0, 0, 0);
				}
				if (t < OFF) wave.steer(0.3, ground(t), way(t), 0, 1, (way(t) - way(t - 1)) / 0.45f, 1.4f);
			}

			@Override
			void draw(Paint p, float t) {
				// as the game does it: between where it was and where it is
				float a = (float) Math.floor(t), y = Rand.lerp(ground(a - 1), ground(a), t - a), z = Rand.lerp(way(a - 1), way(a), t - a);
				d.pos.set(0.3f, t < OFF ? y + 1.4f : 0.1f, z);
				if (own) {
					cam.set(0.3f, d.pos.y + 1.62f, z);
					aim.set(0.3f, d.pos.y + 0.9f, z + 4f);
					fov = 70;
				} else {
					cam.set(5.4f, 3.2f, z - 3.4f);
					aim.set(0, 1.2f, z + 0.8f);
				}
			}
		};
	}

	/** Earth Lift: the ring grows, a bowl of ground (or a tree) comes up, hangs, falls and lands ahead. */
	private static Shot lift(boolean self, boolean tree, float r) {
		return new Shot() {
			static final int RIP = 30, DROP = 64, LAND = 72;
			static final float Z = 7f, HANG = 3.6f;
			final Lift.Mark mark = new Lift.Mark(Fake.MEADOW);
			final java.util.List<int[]> blocks = new java.util.ArrayList<>();
			final Lift.Mass mass;

			{
				Dummy d = dummy(0, 0, 0, 0, 2).play("earth/earth_lift_gather", 0, RIP).play("earth/earth_lift_rip", RIP, RIP + 10).play("earth/earth_lift_hold", RIP + 10, DROP).play("earth/earth_lift_drop", DROP);
				d.hidden = own = self;
				if (self) see(0, 1.62f, 0, 0, 1.9f, 6, 70);
				when(2, 92, 6);
				if (tree) {
					for (int y = 0; y < 5; y++) blocks.add(new int[] {0, y, 0, 4});
					for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) for (int y = 3; y < 7; y++) {
						if (Math.abs(x) + Math.abs(z) > (y > 4 ? 2 : 3) || x == 0 && z == 0 && y < 5) continue;
						blocks.add(new int[] {x, y, z, 5});
					}
				} else {
					int n = (int) Math.ceil(r);
					for (int x = -n; x <= n; x++) for (int z = -n; z <= n; z++) {
						double q = Math.sqrt(x * x + z * z);
						if (q > r) continue;
						int deep = 1 + (int) Math.round((r - q) * 0.6);
						for (int y = 0; y < deep; y++) blocks.add(new int[] {x, -y, z, y == 0 ? 0 : y < 3 ? 1 : 2});
					}
				}
				mass = new Lift.Mass(blocks, r, Fake::face, Fake.MEADOW, tree, 7);
			}

			float up(float t) {
				float base = tree ? 0.5f : -0.5f;
				if (t < DROP) return Rand.lerp(base, HANG, Rand.smooth(RIP, RIP + 14, t)) + (t > RIP + 14 ? 0.06f * (float) Math.sin(t * 0.18f) : 0f);
				float f = t - DROP;
				return Math.max(tree ? 0.5f : 1f, HANG - 0.05f * f * f);
			}

			@Override
			void tick(int t) {
				if (t == 0) stage.play(mark).at(0, 0, Z);
				if (t < RIP && t % 4 == 0) mark.again(0, 0, Z, tree ? 1.2f : 1.5f + (r - 1.5f) * t / 30f);
				if (t == RIP) {
					mark.done();
					stage.play(new Lift.Rip(tree ? 1.4f : r, Fake.MEADOW)).at(0, 0, Z);
				}
				if (t > RIP + 4 && t < DROP) mass.tick(stage, 0, up(t), Z);
				if (t == LAND) stage.play(new Lift.Crash(tree ? 2f : r, Fake.MEADOW)).at(0, 0, Z);
			}

			@Override
			void draw(Paint p, float t) {
				if (t < RIP || t >= LAND) return;
				Vector3f o = Main.ORIGIN;
				mass.draw(p, -o.x, up(t) - o.y, Z - o.z, t < RIP + 14 ? 3 : t < DROP ? 1 : 2, Rand.smooth(RIP + 2, RIP + 20, t), Math.max(0f, (t - DROP) * 0.10f), t);
			}
		};
	}

	/** Dust Veil: the stamp, the cloud, and how it ends. */
	private static Shot veil(boolean self) {
		return new Shot() {
			static final int ON = 9, OFF = 70;
			static final float R = 14f, H = 9f;

			{
				Dummy d = dummy(0, 0, 0, 0, 2).play("earth/dust_veil_on", 0);
				d.hidden = own = self;
				if (self) see(0, 1.62f, 0, 0, 1.9f, 6, 70);
				else see(16f, 9f, -19f, 0, 3f, 0, 60);
				when(ON, 89, 5);
			}

			@Override
			void tick(int t) {
				if (t == ON) stage.play(new Veil.Stamp(R, Fake.MEADOW)).at(0, 0, 0);
			}

			@Override
			void draw(Paint p, float t) {
				if (t < ON) return;
				Vector3f o = Main.ORIGIN;
				float apart = Rand.clamp01((t - OFF) / 24f), full = Rand.smooth(0f, 14f, t - ON) * (1f - apart);
				com.avatarbending.client.look.Haze.draw(p, -o.x, -o.y, -o.z, R, H, t - ON, full, apart, Ink.HAZE, Veil.hue(0x977051), own, 5);
				Veil.swirls(p, -o.x, -o.y, -o.z, R, H, t - ON, full, own, 5);
			}
		};
	}

	static Shot make(String name) {
		return switch (name) {
			case "earth/veil" -> veil(false);
			case "earth/veil_self" -> veil(true);
			case "earth/lift" -> lift(false, false, 3f).see(7.5f, 3.2f, -1.5f, 0, 2.0f, 5.5f, 62);
			case "earth/lift_big" -> lift(false, false, 5f).see(10f, 5.2f, -4f, 0, 2.0f, 5.5f, 62);
			case "earth/lift_tree" -> lift(false, true, 5f).see(8f, 4.2f, -2f, 0, 3.4f, 5.5f, 62);
			case "earth/lift_self" -> lift(true, false, 3f);
			case "earth/wave" -> wave(false, 10);
			case "earth/wave_self" -> wave(true, 10);
			case "earth/wave_front" -> new Shot() {
				final Shot in = wave(false, 10);

				{
					dummies.addAll(in.dummies);
					blocksOf(in);
					when(18, 40, 2);
				}

				@Override
				void tick(int t) {
					in.tick(t);
					in.stage.tick();
				}

				@Override
				void draw(Paint p, float t) {
					in.draw(p, t);
					in.stage.draw(p, p, t - (float) Math.floor(t), Main.ORIGIN.x, Main.ORIGIN.y, Main.ORIGIN.z);
					cam.set(-3.6f, 2.4f, in.dummies.get(0).pos.z + 6.5f);
					aim.set(0, 1.4f, in.dummies.get(0).pos.z + 0.6f);
				}
			};
			// the stone itself: cubes of every ground, cracks at every heat, a pillar, loose pieces
			case "earth/stones" -> new Shot() {
				{
					see(0.6f, 3.2f, -5.2f, 0, 1.0f, 0, 55).when(0, 12, 4);
				}

				@Override
				void tick(int t) {
					if (t == 0) for (int i = 0; i < 40; i++) {
						Soil s = Fake.MEADOW;
						stage.rubble.add(s.piece(i / 40f), 0, 0.6, -1.4, Math.cos(i * 2.4) * 0.12, 0.2 + 0.005 * i, Math.sin(i * 2.4) * 0.12, 0.09f + 0.002f * i, 40);
					}
				}

				@Override
				void draw(Paint p, float t) {
					Vector3f o = Main.ORIGIN;
					Hewn h = new Hewn();
					Soil[] soils = {Fake.MEADOW, Fake.MOUNTAIN, Fake.DESERT, Fake.WINTER};
					for (int i = 0; i < 4; i++) {
						Paint.Move m = p.move(new org.joml.Matrix4f().translation(3f - i * 2f - o.x, 1.0f - o.y, 0.8f - o.z).rotateY(0.5f + i * 0.3f));
						h.cube(0.8f, 0.08f, soils[i].top(), soils[i].body(), 7 + i * 40, 0.05f).draw(p, Ink.JADE, i, 1f, 1f);
						m.back();
					}
					for (int i = 0; i < 4; i++) {
						Paint.Move m = p.move(new org.joml.Matrix4f().translation(2.2f - i * 1.2f - o.x, 0.3f - o.y, -1.6f - o.z).rotateY(0.3f * i));
						h.cube(0.2f, 0.035f, soils[i].top(), soils[i].body(), 3 + i * 40, 0.01f).draw(p, Ink.GOLD, i, 1f, 1f);
						m.back();
					}
					// a pillar with its cap
					Paint.Move m = p.move(-3.6f - o.x, -o.y, 2.4f - o.z);
					h.start(5, 0.02f).level(0f, 0.5f, 0.5f, 0.06f, Fake.EARTH).level(2.6f, 0.5f, 0.5f, 0.06f, Fake.MEADOW.top()).level(2.7f, 0.56f, 0.56f, 0.06f, Fake.MEADOW.top())
							.level(3.0f, 0.56f, 0.56f, 0.06f, Fake.MEADOW.top()).level(3.06f, 0.50f, 0.50f, 0.06f, Fake.MEADOW.top()).draw(p, Ink.JADE, 0, 1f, 1f);
					m.back();
				}
			};
			case "earth/wall" -> wall(false, false).see(3.6f, 2.6f, -3.2f, 0, 1.4f, 2.4f, 60);
			case "earth/wall_front" -> wall(false, false).see(-3.4f, 2.2f, 8.4f, 0, 1.6f, 2.4f, 60);
			case "earth/wall_self" -> wall(true, false);
			case "earth/wall_push" -> wall(false, true).see(5.6f, 3.4f, -1.2f, 0, 1.4f, 5f, 65).when(24, 46, 2);
			case "earth/wall_push_self" -> wall(true, true).when(24, 46, 2);
			case "earth/pillar" -> pillar(false);
			case "earth/pillar_self" -> pillar(true);
			case "earth/bridge" -> bridge(false, 0f).see(5.5f, 4.2f, -2.5f, 0, -0.2f, 6f, 65);
			case "earth/bridge_turned" -> bridge(false, 0.6f).see(5.5f, 4.2f, -2.5f, 0, -0.2f, 6f, 65);
			case "earth/bridge_self" -> bridge(true, 0f);
			case "earth/armor" -> armor(1, 0).see(1.6f, 1.7f, 3.4f, 0, 1.0f, 0, 45);
			case "earth/armor_back" -> armor(1, 160).see(1.6f, 1.7f, 3.4f, 0, 1.0f, 0, 45);
			case "earth/armor_worn" -> new Shot() {
				{
					see(0, 1.9f, 5.2f, 0, 1.0f, 0, 45).when(0, 6, 2);
					for (int i = 0; i < 4; i++) dummy(2.1f - 1.4f * i, 0, 0, i == 3 ? -140 : 15 - 10 * i, 2);
				}

				@Override
				void draw(Paint p, float t) {
					for (int i = 0; i < 4; i++) suit(p, dummies.get(i), i % 3 == 0 ? Fake.MEADOW : i == 1 ? Fake.DESERT : Fake.MOUNTAIN, 100f, i == 3 ? 1 : i + 1);
				}
			};
			case "earth/fists" -> fists("earth/stone_fists_loop", 0).see(1.4f, 1.7f, 2.9f, 0, 1.0f, 0.2f, 45);
			case "earth/fists_front" -> fists("earth/stone_fists_loop", 0).see(0.5f, 1.8f, 3.2f, 0, 1.15f, 0.2f, 40).when(20, 31, 1);
			case "earth/fists_1" -> fists("earth/stone_fists_combo_1", 30).see(2.2f, 1.8f, 2.4f, 0, 1.1f, 0.5f, 50).when(30, 41, 1);
			case "earth/fists_2" -> fists("earth/stone_fists_combo_2", 30).see(2.2f, 1.8f, 2.4f, 0, 1.1f, 0.5f, 50).when(30, 41, 1);
			case "earth/fists_3" -> fists("earth/stone_fists_combo_3", 30).see(2.2f, 1.8f, 2.4f, 0, 1.1f, 0.5f, 50).when(30, 41, 1);
			case "earth/fists_self" -> self(fists("earth/stone_fists_loop", 0)).when(2, 28, 2);
			case "earth/fists_self_1" -> self(fists("earth/stone_fists_combo_1", 30)).when(30, 41, 1);
			case "earth/fists_self_2" -> self(fists("earth/stone_fists_combo_2", 30)).when(30, 41, 1);
			case "earth/fists_self_3" -> self(fists("earth/stone_fists_combo_3", 30)).when(30, 41, 1);
			case "earth/fists_self_block" -> self(fists("earth/stone_fists_block", 30)).when(30, 41, 1);
			case "earth/shed" -> shed(false);
			case "earth/shed_broken" -> shed(true);
			case "earth/fists_block" -> fists("earth/stone_fists_block", 30).see(1.4f, 1.7f, 2.9f, 0, 1.0f, 0.2f, 45).when(30, 41, 1);
			case "earth/boulder" -> boulder(false).see(4.6f, 2.4f, -1.2f, 0, 1.4f, 2.4f, 60);
			case "earth/boulder_back" -> boulder(false).see(1.4f, 2.4f, -3.4f, -0.1f, 1.6f, 4f, 60);
			case "earth/boulder_self" -> boulder(true);
			case "earth/shatter" -> new Shot() {
				{
					see(3.6f, 2.6f, -3.4f, 0, 0.8f, 0.6f, 60).when(0, 33, 3);
				}

				@Override
				void tick(int t) {
					if (t == 0) stage.play(new Boulder.Shatter(0.8f, Fake.MEADOW)).at(0, 0.8, 0.8);
				}

				@Override
				void draw(Paint p, float t) {
				}
			};
			default -> throw new IllegalArgumentException(name);
		};
	}
}
