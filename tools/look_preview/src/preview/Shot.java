package preview;

import java.util.ArrayList;
import java.util.List;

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

	Dummy dummy(float x, float y, float z, float yaw, int skin) {
		Dummy d = new Dummy(x, y, z, yaw, skin);
		dummies.add(d);
		return d;
	}

	void box(float x, float y, float z, float s, int material) {
		boxes.add(new Matrix4f().translate(x, y, z).scale(s));
		skins.add(material);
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
		return y > -1 ? 0 : Double.NaN;
	}

	@Override
	public boolean solid(double x, double y, double z) {
		return y < 0;
	}

	@Override
	public float light(double x, double y, double z) {
		return 0.35f + 0.65f * day;
	}
}
