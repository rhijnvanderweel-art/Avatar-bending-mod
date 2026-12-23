package preview;

import java.io.BufferedOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import com.avatarbending.client.look.Ink;
import com.avatarbending.client.look.Layer;
import com.avatarbending.client.look.Mesh;
import com.avatarbending.client.look.Paint;

/** Runs the looks without the game and writes what they drew for render.py: {@code Main <out dir> <shot> ...}. */
public final class Main {
	public static void main(String[] args) throws IOException {
		Path out = Path.of(args[0]);
		Files.createDirectories(out);
		ByteBuffer ink = ByteBuffer.allocate(Ink.picture().length * 4).order(ByteOrder.LITTLE_ENDIAN);
		for (int c : Ink.picture()) ink.putInt(c);
		Files.write(out.resolve("inks.bin"), ink.array());
		for (int i = 1; i < args.length; i++) {
			// "@night" after a shot's name shows it at midnight
			boolean night = args[i].endsWith("@night");
			Shot s = Shots.make(night ? args[i].substring(0, args[i].length() - 6) : args[i]);
			if (night) s.day = 0f;
			if (s.own && !s.dummies.isEmpty()) s.dummies.get(0).own = true;
			long begin = System.nanoTime();
			int quads = 0;
			try (Out o = new Out(out.resolve(args[i].replace('/', '_') + ".look"))) {
				Paint p = new Paint(), held = new Paint();
				int ticked = -1, frames = 0;
				for (float t = s.from; t <= s.to + 1e-3f; t += s.step) frames++;
				o.i(frames);
				for (int k = 0; k < frames; k++) {
					float t = s.from + s.step * k;
					while (ticked < (int) Math.floor(t)) {
						ticked++;
						for (Dummy d : s.dummies) d.pose(ticked);
						s.tick(ticked);
						s.stage.tick();
					}
					for (Dummy d : s.dummies) d.pose(t);
					s.boxes.clear();
					s.skins.clear();
					s.blocks();
					p.begin(0, 0, 0, t, s.light(0, 0, 0));
					// like the game: everything is drawn relative to the eye
					ORIGIN.set(s.cam);
					s.draw(p, t);
					s.stage.draw(p, p, t - ticked, s.cam.x, s.cam.y, s.cam.z);
					held.begin(0, 0, 0, t, s.light(0, 0, 0));
					held.held = true;
					if (s.own) s.held(held, t);
					quads = Math.max(quads, frame(o, s, p, held, t));
				}
			}
			System.out.printf("%-28s most corners in a frame: %6d   %.2f s%n", args[i], quads, (System.nanoTime() - begin) / 1e9);
		}
	}

	/** The eye's place: looks draw relative to it. */
	static final Vector3f ORIGIN = new Vector3f();

	private static int frame(Out o, Shot s, Paint p, Paint held, float t) throws IOException {
		o.f(t);
		o.v(s.cam);
		o.v(s.aim);
		o.f(s.fov);
		o.f(s.day);
		List<Dummy> shown = s.dummies.stream().filter(d -> !d.hidden).toList();
		o.i(shown.size());
		for (Dummy d : shown) {
			o.i(d.skin);
			for (Matrix4f m : d.part) o.m(m);
		}
		o.i(s.boxes.size());
		for (int i = 0; i < s.boxes.size(); i++) {
			o.i(s.skins.get(i));
			o.m(s.boxes.get(i));
		}
		int all = meshes(o, p);
		Dummy me = s.own && !s.dummies.isEmpty() ? s.dummies.get(0) : null;
		o.i(me == null ? 0 : 1);
		if (me != null) {
			o.i(me.skin);
			for (Matrix4f m : me.flesh) o.m(m);
			all += meshes(o, held);
		}
		return all;
	}

	private static int meshes(Out o, Paint p) throws IOException {
		int all = 0;
		for (Layer l : Layer.values()) {
			Mesh m = p.mesh(l);
			o.i(m.count());
			all += m.count();
			o.floats(m.floats(), m.count() * Mesh.FLOATS);
			o.ints(m.ints(), m.count() * Mesh.INTS);
		}
		return all;
	}

	private static final class Out implements AutoCloseable {
		private final BufferedOutputStream out;
		private final ByteBuffer one = ByteBuffer.allocate(64).order(ByteOrder.LITTLE_ENDIAN);

		Out(Path p) throws IOException {
			out = new BufferedOutputStream(Files.newOutputStream(p), 1 << 16);
		}

		void i(int v) throws IOException {
			one.clear();
			out.write(one.putInt(v).array(), 0, 4);
		}

		void f(float v) throws IOException {
			i(Float.floatToRawIntBits(v));
		}

		void v(Vector3f v) throws IOException {
			f(v.x);
			f(v.y);
			f(v.z);
		}

		void m(Matrix4f m) throws IOException {
			for (float v : m.get(new float[16])) f(v);
		}

		void floats(float[] f, int n) throws IOException {
			ByteBuffer b = ByteBuffer.allocate(n * 4).order(ByteOrder.LITTLE_ENDIAN);
			b.asFloatBuffer().put(f, 0, n);
			out.write(b.array());
		}

		void ints(int[] f, int n) throws IOException {
			ByteBuffer b = ByteBuffer.allocate(n * 4).order(ByteOrder.LITTLE_ENDIAN);
			b.asIntBuffer().put(f, 0, n);
			out.write(b.array());
		}

		@Override
		public void close() throws IOException {
			out.close();
		}
	}
}
