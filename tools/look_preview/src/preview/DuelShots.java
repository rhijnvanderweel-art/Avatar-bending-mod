package preview;

import org.joml.Vector3f;

import com.avatarbending.client.look.Duel;
import com.avatarbending.client.look.Duel.Kind;
import com.avatarbending.client.look.Paint;

/** Two beams meeting, by name: {@code clash/<a>_<b>}, and with {@code _win} its end. */
final class DuelShots {
	static Shot make(String name) {
		String[] w = name.substring(6).split("_");
		Kind a = kind(w[0]), b = kind(w[1]);
		boolean win = w.length > 2 && w[2].equals("win"), near = w.length > 2 && w[2].equals("near"), lean = w.length > 2 && w[2].equals("lean");
		return new Shot() {
			float hit = -1f;

			{
				dummy(-8, 0, 0, -90, skin(a)).play("common/clash_hold", 0);
				dummy(8, 0, 0, 90, skin(b)).play("common/clash_hold", 0);
				if (near) see(0.5f, 2.6f, -5f, 0, 1.6f, 0, 60);
				else see(0, 4.4f, -12f, 0, 1.4f, 0, 70);
				when(win ? 0 : 20, win ? 22 : 31, win ? 2 : 1);
			}

			float shown(float t) {
				return lean ? 0.5f : 0.12f * (float) Math.sin(t * 0.1f);
			}

			@Override
			void tick(int t) {
				Vector3f axis = new Vector3f(1, 0, 0);
				if (win) {
					if (t == 2) {
						stage.play(Duel.burst(a, 3.4f, 0.6f, 0.8f, 0)).at(7.2, 1.2, 0);
					}
					return;
				}
				double x = shown(t) * 7.2;
				Duel.tick(stage, x, 1.37, 0, axis, a, b, 1.3f);
				if (t % 9 == 0) {
					hit = t;
				}
				if (t - hit == 6) Duel.pushed(stage, x, 1.37, 0, a, 1.3f);
			}

			@Override
			void draw(Paint p, float t) {
				Vector3f o = Main.ORIGIN;
				float y = 1.37f - o.y;
				Vector3f ha = new Vector3f(-7.2f - o.x, y, -o.z), hb = new Vector3f(7.2f - o.x, y, -o.z);
				if (win) {
					float reach = 1f - (float) Math.pow(1f - Math.min(1f, t / 5f), 2), fade = t < 9 ? 1f : Math.max(0f, 1f - (t - 9) / 12f);
					if (t < 3) Duel.beam(p, hb, new Vector3f(hb).lerp(new Vector3f(-o.x, y, -o.z), 1f - t / 3f), b, 0.4f, 0.9f, 1f - t / 3f, false, new float[0], 9);
					Vector3f head = new Vector3f(-o.x + (7.2f + 12f) * reach, y, -o.z);
					Duel.beam(p, ha, head, a, 1.1f * (0.3f + 0.7f * fade), 0f, fade, true, new float[] {(t * 0.2f) % 1f, (t * 0.2f + 0.5f) % 1f}, 5);
					return;
				}
				float s = shown(t), x = s * 7.2f;
				Vector3f at = new Vector3f(x - o.x, y, -o.z);
				float f = (t - hit) / 6f;
				float[] push = f >= 0 && f <= 1 ? new float[] {f} : new float[0];
				Duel.beam(p, ha, at, a, 0.62f * (0.8f + 0.5f * s), 0f, 1f, false, push, 5);
				Duel.beam(p, hb, at, b, 0.62f * (0.8f - 0.5f * s), 0.9f * Math.max(0, s), 1f, false, new float[0], 9);
				Duel.meet(p, at, new Vector3f(1, 0, 0), a, b, 1.3f, Math.max(0f, 1f - (t - hit >= 6 ? t - hit - 6 : t - hit + 3) / 8f), 3);
				Duel.ring(p, at, new Vector3f(1, 0, 0), a, 1.3f, t - hit >= 6 ? t - hit - 6 : t - hit + 3, 3);
			}
		};
	}

	private static Kind kind(String name) {
		return switch (name) {
			case "air" -> Kind.AIR;
			case "water" -> Kind.WATER;
			case "blue" -> Kind.BLUE_FIRE;
			default -> Kind.FIRE;
		};
	}

	private static int skin(Kind k) {
		return k == Kind.AIR ? 3 : k == Kind.WATER ? 1 : 0;
	}
}
