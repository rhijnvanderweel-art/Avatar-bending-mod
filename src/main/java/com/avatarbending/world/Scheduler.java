package com.avatarbending.world;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

import net.minecraft.server.MinecraftServer;

/** Runs small tasks a number of server ticks later (delayed sound layers, release frames, staged effects). */
public final class Scheduler {
	private record Task(long runAt, Runnable action) {
	}

	private static final List<Task> TASKS = new ArrayList<>();
	private static long tick;

	private Scheduler() {
	}

	public static void later(int ticks, Runnable action) {
		if (ticks <= 0) {
			action.run();
			return;
		}
		TASKS.add(new Task(tick + ticks, action));
	}

	/** Called at the end of every server tick. */
	public static void tick(MinecraftServer server) {
		tick++;
		if (TASKS.isEmpty()) return;
		List<Task> due = new ArrayList<>();
		for (Iterator<Task> it = TASKS.iterator(); it.hasNext(); ) {
			Task t = it.next();
			if (t.runAt <= tick) {
				due.add(t);
				it.remove();
			}
		}
		for (Task t : due) t.action.run();
	}

	/** Drops pending tasks (server stopping). */
	public static void clear() {
		TASKS.clear();
	}
}
