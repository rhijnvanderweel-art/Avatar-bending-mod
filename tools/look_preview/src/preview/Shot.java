package preview;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import com.avatarbending.client.look.Ground;
import com.avatarbending.client.look.Paint;
import com.avatarbending.client.look.Stage;

/**
 * One previewed move: it sets up players and blocks, is ticked twenty times a second and draws itself like the game's
 * renderers would. Subclasses live in {@link Shots}.
 */
abstract class Shot implements Ground {
	final Stage stage = new Stage(this);
	final List<Dummy> dummies = new ArrayList<>();
	final List<Matrix4f> boxes = new ArrayList<>();
	final List<Integer> skins = new ArrayList<>();
	final Vector3f cam = new Vector3f(4.5f, 2.6f, -3.5f), aim = new Vector3f(0, 1.2f, 3);
	float fov = 60, day = 1f;
	/** Ticks shown: from, to, step. */
	float from = 0, to = 20, step = 2;
	/** True when seen through the first dummy's own eyes. */
	boolean own;

	/** A tick of the world, before the frame's drawing. */
	void tick(int t) {
	}

	/** Draws what is not on the stage, {@code t} ticks in. */
	abstract void draw(Paint p, float t);

	/** Through its own eyes: what the bender's own arms carry, in the view's space (x right, y up, looking down -z). */
	void held(Paint p, float t) {
	}

	Dummy dummy(float x, float y, float z, float yaw, int skin) {
		Dummy d = new Dummy(x, y, z, yaw, skin);
		dummies.add(d);
		return d;
	}

	void box(float x, float y, float z, float s, int material) {
		boxes.add(new Matrix4f().translate(x, y, z).scale(s));
		skins.add(material);
	}

	private final Map<Long, Integer> blocks = new HashMap<>();

	private static long key(int x, int y, int z) {
		return (x + 1000L) * 4_000_000L + (y + 1000L) * 2000L + z + 1000L;
	}

	/** A block of the world that stays where it is: the looks find it as ground. Materials as in render.py. */
	void block(int x, int y, int z, int material) {
		blocks.put(key(x, y, z), material);
	}

	/** Takes a block of the world away again. */
	void unblock(int x, int y, int z) {
		blocks.remove(key(x, y, z));
	}

	boolean stands(int x, int y, int z) {
		return y < 0 || blocks.containsKey(key(x, y, z));
	}

	/** The same blocks as another shot has. */
	void blocksOf(Shot s) {
		blocks.putAll(s.blocks);
	}

	/** Puts the blocks among this frame's boxes. */
	void blocks() {
		for (Map.Entry<Long, Integer> b : blocks.entrySet()) {
			long k = b.getKey();
			box((int) (k / 4_000_000L) - 1000 + 0.5f, (int) (k % 4_000_000L / 2000L) - 1000 + 0.5f, (int) (k % 2000L) - 1000 + 0.5f, 1f, b.getValue());
		}
	}

	void box(Matrix4f m, int material) {
		boxes.add(m);
		skins.add(material);
	}

	Shot see(float cx, float cy, float cz, float ax, float ay, float az, float fov) {
		cam.set(cx, cy, cz);
		aim.set(ax, ay, az);
		this.fov = fov;
		return this;
	}

	Shot when(float from, float to, float step) {
		this.from = from;
		this.to = to;
		this.step = step;
		return this;
	}

	@Override
	public double floor(double x, double y, double z) {
		int bx = (int) Math.floor(x), bz = (int) Math.floor(z);
		for (int by = (int) Math.floor(y); by >= 0; by--) {
			if (blocks.containsKey(key(bx, by, bz))) return by + 1;
		}
		return y > -1 ? 0 : Double.NaN;
	}

	@Override
	public boolean solid(double x, double y, double z) {
		return y < 0 || blocks.containsKey(key((int) Math.floor(x), (int) Math.floor(y), (int) Math.floor(z)));
	}

	@Override
	public float light(double x, double y, double z) {
		return 0.35f + 0.65f * day;
	}
}
