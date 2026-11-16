package com.avatarbending.spirit.koh;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.advancement.Achievements;
import com.avatarbending.config.ConfigTree;
import com.avatarbending.net.Payloads;
import com.avatarbending.net.ServerNet;
import com.avatarbending.sound.BendingSounds;

/**
 * Koh coming for someone who walks into his lair (decision 128). One visitor at a time:
 * <ol>
 * <li><b>Approach.</b> He notices them and crawls closer, not straight at them but round about.</li>
 * <li><b>Talk.</b> He stops a few blocks off, circles them and speaks in the chat now and then. While he talks they
 * must show him nothing. Showing emotion is: breaking into a sprint without walking first, stopping dead out of a
 * sprint (slowing to a walk first is fine), jerking the view round, not pressing in time a key that he flashes on
 * their screen (or pressing the wrong one), and striking at him. Every so often he scares them: his face suddenly
 * right in front of theirs, a rush at them that stops just short, or a burst of keys one after another; the windows
 * to press them in shrink as the talk goes on. Right-clicked, he answers a question ({@link KohTalk}); the rules
 * rest while the question is asked.</li>
 * <li>Whoever shows emotion is jumpscared (his face fills their screen with a scream) and loses their face
 * ({@link FaceTheft}). Whoever lasts through all his lines unmoved is let go, and he leaves them be a while.</li>
 * </ol>
 * The keys go to the client as {@link Payloads.KohCue} and come back as {@link Payloads.KohAnswer}; the server keeps
 * the deadlines, so a late answer is still a miss.
 */
public final class KohEncounter {
	private enum Phase {
		NONE, APPROACH, TALK
	}

	/** The keys he may flash (indices into the client's own list: Y, U, I, O, H, J, N, M, Z, V). */
	public static final int KEYS = 10;

	private final Koh koh;
	private Phase phase = Phase.NONE;
	private UUID target;
	private int ticks, lines, nextLine, nextPrompt, nextScare, graceUntil, lastLine = -1;
	private boolean paused;
	// a scare in progress: 0 face to face, 1 rush, 2 a burst of keys
	private int scare = -1, scareTicks, burstLeft;
	// the key on their screen
	private int promptId, promptKey = -1, promptDeadline;
	// how they move
	private Vec3 lastPos;
	private float lastYaw, lastPitch;
	private double speed;
	private int movingTicks, lastSprintFast = -100;
	private boolean wasSprinting;
	private final float[] turns = new float[5];
	private final Map<UUID, Long> leaveBe = new HashMap<>();

	KohEncounter(Koh koh) {
		this.koh = koh;
	}

	private static ConfigTree.Section cfg() {
		return Koh.cfg().sub("encounter");
	}

	public boolean talkingTo(ServerPlayer p) {
		return phase == Phase.TALK && p.getUUID().equals(target);
	}

	/** The question screen is open (true) or closed again (false): the rules rest meanwhile. */
	void pause(boolean on) {
		paused = on;
		if (!on) graceUntil = ticks + cfg().i("graceAfterQuestionTicks");
	}

	private ServerPlayer target(ServerLevel level) {
		return target == null ? null : level.getPlayerByUUID(target) instanceof ServerPlayer p ? p : null;
	}

	private boolean inLair(ServerPlayer p) {
		if (koh.home() == null) return false;
		double r = cfg().d("lairRadius");
		Vec3 h = Vec3.atBottomCenterOf(koh.home());
		return p.isAlive() && !p.isSpectator() && !p.isCreative() && Math.abs(p.getY() - h.y) < 32 && p.position().distanceToSqr(h) < r * r;
	}

	void tick(ServerLevel level) {
		ticks++;
		ServerPlayer p = target(level);
		if (phase != Phase.NONE && (p == null || !inLair(p) || FaceTheft.faceless(p))) {
			if (p != null && phase == Phase.TALK && !FaceTheft.faceless(p)) KohTalk.sayTo(p, koh, "fled");
			release(level);
			return;
		}
		switch (phase) {
			case NONE -> pick(level);
			case APPROACH -> approach(level, p);
			case TALK -> talk(level, p);
		}
	}

	/** Someone new in the lair, who he has not let go lately. */
	private void pick(ServerLevel level) {
		if (ticks % 10 != 0) return;
		// back to his tree between visitors (a new path only now and then, never every tick)
		if (ticks % 40 == 0 && koh.home() != null && koh.getNavigation().isDone()
				&& koh.position().distanceToSqr(Vec3.atBottomCenterOf(koh.home())) > 9) {
			koh.moveTo(Vec3.atBottomCenterOf(koh.home()), 0.6);
		}
		long now = level.getGameTime();
		ServerPlayer best = null;
		for (ServerPlayer p : level.players()) {
			if (!inLair(p) || FaceTheft.faceless(p) || leaveBe.getOrDefault(p.getUUID(), 0L) > now) continue;
			if (best == null || p.distanceToSqr(koh) < best.distanceToSqr(koh)) best = p;
		}
		if (best == null) return;
		target = best.getUUID();
		phase = Phase.APPROACH;
		ticks = 0;
		BendingSounds.play(best, "koh.notice", 1f);
		Achievements.fire(best, Achievements.KOH_MET);
	}

	private void approach(ServerLevel level, ServerPlayer p) {
		ConfigTree.Section c = cfg();
		double d = koh.distanceTo(p);
		koh.faceTowards(p.position(), 6f);
		if (d <= c.d("talkDistance") + 1.5) {
			startTalk(level, p);
			return;
		}
		if (ticks > c.i("approachGiveUpTicks")) {
			release(level);
			return;
		}
		// round about, never straight at them
		if (ticks % 20 == 0) {
			Vec3 to = p.position().subtract(koh.position());
			Vec3 side = new Vec3(-to.z, 0, to.x).normalize().scale(Math.min(8, d * 0.4) * (ticks / 20 % 2 == 0 ? 1 : -1));
			koh.moveTo(p.position().add(side), c.d("approachSpeed"));
		}
		if (ticks % 60 == 0) BendingSounds.play(koh, "koh.skitter");
	}

	private void startTalk(ServerLevel level, ServerPlayer p) {
		ConfigTree.Section c = cfg();
		phase = Phase.TALK;
		ticks = 0;
		lines = 0;
		koh.getNavigation().stop();
		graceUntil = c.i("graceTicks");
		nextLine = 0;
		nextPrompt = c.i("firstPromptTicks");
		nextScare = c.i("firstScareTicks");
		lastPos = p.position();
		lastYaw = p.getYRot();
		lastPitch = p.getXRot();
		movingTicks = 0;
		wasSprinting = p.isSprinting();
		lastSprintFast = -100;
		java.util.Arrays.fill(turns, 0f);
		ServerNet.send(p, new Payloads.KohCue("talk", 0, 1, 0));
	}

	private void talk(ServerLevel level, ServerPlayer p) {
		ConfigTree.Section c = cfg();
		// he circles slowly, facing them, a few blocks off (unless a scare has him elsewhere)
		if (scare < 0 || scare == 2) {
			koh.faceTowards(p.position(), 8f);
			if (ticks % 40 == 0) {
				Vec3 from = p.position();
				Vec3 off = koh.position().subtract(from);
				double ang = Math.atan2(off.z, off.x) + 0.5;
				double r = c.d("talkDistance");
				koh.moveTo(from.add(Math.cos(ang) * r, 0, Math.sin(ang) * r), 0.45);
			}
		}
		if (ticks >= nextLine && !paused) {
			sayLine(p);
			if (lines >= c.i("talkLines")) {
				// they showed him nothing all the while
				KohTalk.sayTo(p, koh, "unmoved");
				Achievements.fire(p, Achievements.KOH_UNMOVED);
				release(level);
				return;
			}
		}
		scareTick(level, p, c);
		promptTick(level, p, c);
		if (phase == Phase.TALK && !paused) watch(level, p, c);
	}

	private void sayLine(ServerPlayer p) {
		ConfigTree.Section c = cfg();
		String key;
		if (lines == 0) key = "greet";
		else if (lines == 3) key = "hint_ask";
		else {
			int n;
			do {
				n = 1 + koh.getRandom().nextInt(c.i("lineCount"));
			} while (n == lastLine);
			lastLine = n;
			key = "talk_" + n;
		}
		KohTalk.sayTo(p, koh, key);
		lines++;
		nextLine = ticks + c.i("lineEveryTicks") + koh.getRandom().nextInt(c.i("lineJitterTicks"));
	}

	// ------------------------------------------------------------------ scares

	private void scareTick(ServerLevel level, ServerPlayer p, ConfigTree.Section c) {
		if (scare < 0) {
			if (paused || ticks < nextScare || promptKey >= 0) return;
			scare = koh.getRandom().nextInt(3);
			scareTicks = 0;
			if (scare == 0) {
				// his face, suddenly right in front of theirs
				Vec3 look = p.getLookAngle();
				Vec3 flat = new Vec3(look.x, 0, look.z).normalize();
				Vec3 at = p.position().add(flat.scale(c.d("faceToFaceDistance"))).subtract(flat.scale(Koh.cfg().d("headForward")));
				koh.blinkTo(level, at);
				koh.faceTowards(p.position(), 180f);
				koh.setAnim(Koh.LOOM);
				ServerNet.send(p, new Payloads.KohCue("scare", 0, 0, 30));
				BendingSounds.play(p, "koh.sting", 1f);
			} else if (scare == 1) {
				BendingSounds.play(koh, "koh.rush");
			} else {
				burstLeft = c.i("burstKeys");
				nextPrompt = ticks;
			}
			return;
		}
		scareTicks++;
		switch (scare) {
			case 0 -> {
				if (scareTicks > c.i("faceToFaceTicks")) endScare(c);
			}
			case 1 -> {
				double d = koh.distanceTo(p);
				koh.faceTowards(p.position(), 30f);
				if (d > c.d("rushStop")) koh.moveTo(p.position(), c.d("rushSpeed"));
				else koh.getNavigation().stop();
				if (scareTicks > c.i("rushTicks")) endScare(c);
			}
			default -> {
				if (burstLeft <= 0 && promptKey < 0) endScare(c);
			}
		}
	}

	private void endScare(ConfigTree.Section c) {
		if (koh.anim() == Koh.LOOM) koh.setAnim(Koh.IDLE);
		scare = -1;
		nextScare = ticks + c.i("scareEveryTicks") + koh.getRandom().nextInt(c.i("scareJitterTicks"));
	}

	// ------------------------------------------------------------------ the keys

	private int window(ConfigTree.Section c) {
		// the windows shrink as the talk goes on, and in a burst they are short
		double f = Mth.clamp(lines / (double) Math.max(1, c.i("talkLines")), 0, 1);
		int w = (int) Mth.lerp(f, c.d("promptWindowStart"), c.d("promptWindowEnd"));
		return scare == 2 ? Math.min(w, c.i("burstWindow")) : w;
	}

	private void promptTick(ServerLevel level, ServerPlayer p, ConfigTree.Section c) {
		if (promptKey >= 0) {
			if (ticks > promptDeadline + c.i("answerSlackTicks")) emotion(level, p, "key");
			return;
		}
		if (paused || ticks < nextPrompt || (scare >= 0 && scare != 2)) return;
		promptKey = koh.getRandom().nextInt(KEYS);
		promptId++;
		int w = window(c);
		promptDeadline = ticks + w;
		ServerNet.send(p, new Payloads.KohCue("prompt", promptId, promptKey, w));
		BendingSounds.play(p, "koh.prompt", 0.9f);
		if (scare == 2) burstLeft--;
	}

	/** The client's answer to a key: pressed in time (hit) or not. */
	void answer(ServerLevel level, ServerPlayer p, int id, boolean hit) {
		if (!talkingTo(p) || id != promptId || promptKey < 0) return;
		ConfigTree.Section c = cfg();
		if (!hit || ticks > promptDeadline + c.i("answerSlackTicks")) {
			emotion(level, p, "key");
			return;
		}
		promptKey = -1;
		nextPrompt = ticks + (scare == 2 && burstLeft > 0 ? c.i("burstGapTicks")
				: c.i("promptEveryTicks") + koh.getRandom().nextInt(c.i("promptJitterTicks")));
	}

	// ------------------------------------------------------------------ the rules

	private void watch(ServerLevel level, ServerPlayer p, ConfigTree.Section c) {
		Vec3 pos = p.position();
		double moved = lastPos == null ? 0 : Math.hypot(pos.x - lastPos.x, pos.z - lastPos.z);
		lastPos = pos;
		speed = speed * 0.5 + moved * 0.5;
		if (speed > c.d("movingSpeed")) movingTicks++;
		else movingTicks = 0;
		if (speed > c.d("sprintSpeed")) lastSprintFast = ticks;
		float turn = Math.abs(Mth.wrapDegrees(p.getYRot() - lastYaw)) + Math.abs(p.getXRot() - lastPitch);
		lastYaw = p.getYRot();
		lastPitch = p.getXRot();
		turns[ticks % turns.length] = turn;
		boolean sprinting = p.isSprinting();
		boolean startSprint = sprinting && !wasSprinting;
		wasSprinting = sprinting;
		if (ticks < graceUntil) return;
		if (startSprint && movingTicks < c.i("walkBeforeSprintTicks")) {
			emotion(level, p, "sprint");
		} else if (speed < c.d("stopSpeed") && ticks - lastSprintFast <= c.i("stopWindowTicks")) {
			emotion(level, p, "stop");
		} else if (turn > c.f("suddenTurnPerTick")) {
			emotion(level, p, "look");
		} else {
			float sum = 0f;
			for (float t : turns) sum += t;
			if (sum > c.f("suddenTurnPerFive")) emotion(level, p, "look");
		}
	}

	/** They showed him emotion: the jumpscare, and their face is his. */
	void emotion(ServerLevel level, ServerPlayer p, String why) {
		if (!talkingTo(p)) return;
		Vec3 look = p.getLookAngle();
		Vec3 flat = new Vec3(look.x, 0, look.z).normalize();
		koh.blinkTo(level, p.position().add(flat.scale(1.6)).subtract(flat.scale(Koh.cfg().d("headForward"))));
		koh.faceTowards(p.position(), 180f);
		koh.setAnim(Koh.LUNGE);
		ServerNet.send(p, new Payloads.KohCue("jumpscare", 0, koh.face(), cfg().i("jumpscareTicks")));
		BendingSounds.play(koh, "koh.scream");
		KohTalk.sayTo(p, koh, "caught_" + why);
		FaceTheft.take(p);
		leaveBe.put(p.getUUID(), level.getGameTime() + cfg().i("leaveBeTicks"));
		release(level);
	}

	/** He lets his visitor go (or loses them). */
	void release(ServerLevel level) {
		if (koh.anim() == Koh.LOOM) koh.setAnim(Koh.IDLE);
		ServerPlayer p = target(level);
		if (p != null) {
			ServerNet.send(p, new Payloads.KohCue("talk", 0, 0, 0));
			if (promptKey >= 0) ServerNet.send(p, new Payloads.KohCue("prompt_clear", promptId, 0, 0));
			if (!FaceTheft.faceless(p)) leaveBe.put(p.getUUID(), level.getGameTime() + cfg().i("leaveBeTicks"));
		}
		phase = Phase.NONE;
		target = null;
		promptKey = -1;
		scare = -1;
		paused = false;
		koh.getNavigation().stop();
	}
}
