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
 * Koh coming for someone who walks into his lair (decisions 128, 129). One visitor at a time:
 * <ol>
 * <li><b>Approach.</b> He stalks them: always somewhere they can see him, on the floor, a wall or the ceiling
 * ({@link KohCrawler#spotInView}), each time a little closer; out of their sight he is simply somewhere else.</li>
 * <li><b>Talk.</b> A few blocks off, in their sight wherever the cave lets him (when they lose sight of him he is in it
 * again a moment later), he speaks in the chat now and then. While he talks they must show him nothing. Showing
 * emotion is: breaking into a sprint without walking first, stopping dead out of a sprint (slowing to a walk first is
 * fine), jerking the view round, not pressing in time a key that he flashes on their screen (or pressing the wrong
 * one), and striking at him. Again and again he scares them, six ways: his face suddenly right in front of theirs, a
 * leap at them that stops a hand from their face, a drop from the ceiling face to face, the dark flickering with him
 * closer at every flicker, a whisper right behind them, and a burst of keys one after another. The windows to press
 * the keys in shrink as the talk goes on. Right-clicked, he answers a question ({@link KohTalk}); the rules rest while
 * the question is asked.</li>
 * <li>Whoever shows emotion is jumpscared (his face fills their screen with a scream, a different way each time) and
 * loses their face ({@link FaceTheft}). Whoever lasts through all his lines unmoved is let go, and he leaves them be a
 * while.</li>
 * </ol>
 * Creative players are not spared (round 21: the owner tests in creative). The keys go to the client as
 * {@link Payloads.KohCue} and come back as {@link Payloads.KohAnswer}; the server keeps the deadlines, so a late answer is
 * still a miss.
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
	/** The scares (decision 129). */
	static final int FACE = 0, RUSH = 1, BURST = 2, DROP = 3, FLICKER = 4, BEHIND = 5;
	private static final int SCARES = 6;
	// a scare in progress
	private int scare = -1, scareTicks, burstLeft, lastScare = -1;
	private float scareYaw;
	// how long the one he talks to has not seen him
	private int unseen;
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
		return p.isAlive() && !p.isSpectator() && Math.abs(p.getY() - h.y) < 32 && p.position().distanceToSqr(h) < r * r;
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
		// between visitors he roams his cave: over the floor, up the walls, across the ceiling, never far from his tree
		if (ticks % 80 == 0 && koh.home() != null && !koh.moving()) {
			Vec3 h = Vec3.atBottomCenterOf(koh.home());
			double a = koh.getRandom().nextDouble() * Math.PI * 2, r = 6 + koh.getRandom().nextDouble() * 18;
			KohCrawler.Spot s = koh.crawler().spotNear(level, h.add(Math.cos(a) * r, koh.getRandom().nextDouble() * 14, Math.sin(a) * r), 5);
			if (s != null) koh.moveTo(s.pos(), 0.6);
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
		koh.faceTowards(p.getEyePosition(), 8f);
		if (d <= c.d("talkDistance") + 2.5) {
			startTalk(level, p);
			return;
		}
		if (ticks > c.i("approachGiveUpTicks")) {
			release(level);
			return;
		}
		// he stalks them: in their sight, each time a little closer; out of it, he is simply somewhere else
		boolean seen = KohCrawler.seenBy(level, koh, p, 45);
		unseen = seen ? 0 : unseen + 1;
		if (ticks % 30 == 0 || unseen == c.i("relocateUnseenTicks")) {
			double far = Math.max(c.d("talkDistance") + 2, Math.min(c.d("stalkMax"), d - 3));
			KohCrawler.Spot s = koh.crawler().spotInView(level, p, Math.max(c.d("talkDistance") + 1, far - 6), far, 34);
			if (s != null) {
				if (!seen) koh.crawler().place(s);
				else koh.moveTo(s.pos(), c.d("approachSpeed"));
			}
		}
		if (ticks % 50 == 0) BendingSounds.play(koh, "koh.skitter");
	}

	private void startTalk(ServerLevel level, ServerPlayer p) {
		ConfigTree.Section c = cfg();
		phase = Phase.TALK;
		ticks = 0;
		lines = 0;
		unseen = 0;
		koh.stopMoving();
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
		// he keeps himself in their sight, a few blocks off, on whatever surface lets him (unless a scare has him elsewhere)
		if (scare < 0 || scare == BURST) {
			koh.faceTowards(p.getEyePosition(), 8f);
			boolean seen = KohCrawler.seenBy(level, koh, p, 40);
			unseen = seen ? 0 : unseen + 1;
			if (unseen == c.i("relocateUnseenTicks")) {
				// they lost sight of him: when they look again, he is there
				KohCrawler.Spot s = koh.crawler().spotInView(level, p, c.d("inViewMin"), c.d("inViewMax"), 30);
				if (s != null) koh.crawler().place(s);
			} else if (seen && ticks % 60 == 0) {
				// he shifts about in front of them, never quite still
				KohCrawler.Spot s = koh.crawler().spotInView(level, p, c.d("inViewMin"), c.d("inViewMax"), 30);
				if (s != null && s.pos().distanceTo(koh.position()) < 8) koh.moveTo(s.pos(), 0.5);
			}
		}
		// decision 131: someone in creative only talks with him: no keys to press, no scares, no watching for emotion, so
		// nothing to fail (they can still ask him their questions)
		boolean test = !p.isCreative();
		if (ticks >= nextLine && !paused) {
			sayLine(p);
			if (lines >= c.i("talkLines")) {
				// they showed him nothing all the while
				KohTalk.sayTo(p, koh, "unmoved");
				if (test) Achievements.fire(p, Achievements.KOH_UNMOVED);
				release(level);
				return;
			}
		}
		if (!test) return;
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
			do {
				scare = koh.getRandom().nextInt(SCARES);
			} while (scare == lastScare);
			lastScare = scare;
			scareTicks = 0;
			startScare(level, p, c);
			return;
		}
		scareTicks++;
		switch (scare) {
			case FACE -> {
				koh.faceTowards(p.getEyePosition(), 30f);
				if (scareTicks > c.i("faceToFaceTicks")) endScare(c);
			}
			case RUSH -> {
				koh.faceTowards(p.getEyePosition(), 40f);
				if (!koh.crawler().leaping() && scareTicks > 3 && koh.anim() != Koh.LOOM) {
					koh.setAnim(Koh.LOOM);
					BendingSounds.play(p, "koh.sting_close", 1f);
				}
				if (scareTicks > c.i("rushTicks")) endScare(c);
			}
			case DROP -> {
				// he hangs over them a moment, then drops, face to face
				if (scareTicks == c.i("dropWaitTicks")) {
					Vec3 eye = p.getEyePosition();
					Vec3 flat = flat(p.getLookAngle());
					KohCrawler.Spot s = koh.crawler().spotNear(level, eye.add(flat.scale(c.d("faceToFaceDistance"))).add(0, -Koh.CRAWL_HEIGHT * 0.6, 0), 3);
					if (s != null) koh.crawler().leap(s, 4);
					BendingSounds.play(koh, "koh.drop");
				}
				if (scareTicks == c.i("dropWaitTicks") + 4) {
					koh.faceTowards(p.getEyePosition(), 180f);
					koh.setAnim(Koh.LOOM);
					ServerNet.send(p, new Payloads.KohCue("scare", 0, 0, 24));
					BendingSounds.play(p, "koh.sting", 1f);
				}
				if (scareTicks > c.i("dropWaitTicks") + c.i("faceToFaceTicks")) endScare(c);
			}
			case FLICKER -> {
				// the dark flickers; each time it does he is closer
				int every = c.i("flickerEveryTicks");
				if (scareTicks % every == 0 && scareTicks / every <= c.i("flickers")) {
					int left = c.i("flickers") - scareTicks / every;
					Vec3 flat = flat(p.getLookAngle());
					koh.blinkTo(level, p.position().add(flat.scale(c.d("faceToFaceDistance") + left * 2.2)), false);
					koh.faceTowards(p.getEyePosition(), 180f);
					if (left == 0) {
						koh.setAnim(Koh.LOOM);
						BendingSounds.play(p, "koh.sting", 1f);
					}
				}
				if (scareTicks > every * (c.i("flickers") + 1) + 20) endScare(c);
			}
			case BEHIND -> {
				// he waits at their back; if they turn round, he is in their face
				float turned = Math.abs(Mth.wrapDegrees(p.getYRot() - scareYaw));
				if (turned > 110f && koh.anim() != Koh.LOOM) {
					Vec3 flat = flat(p.getLookAngle());
					koh.blinkTo(level, p.position().add(flat.scale(c.d("faceToFaceDistance"))), false);
					koh.faceTowards(p.getEyePosition(), 180f);
					koh.setAnim(Koh.LOOM);
					ServerNet.send(p, new Payloads.KohCue("scare", 0, 0, 30));
					BendingSounds.play(p, "koh.sting", 1f);
					scareTicks = Math.max(scareTicks, c.i("behindTicks") - c.i("faceToFaceTicks"));
				}
				if (scareTicks > c.i("behindTicks")) endScare(c);
			}
			default -> {
				if (burstLeft <= 0 && promptKey < 0) endScare(c);
			}
		}
	}

	private static Vec3 flat(Vec3 look) {
		Vec3 f = new Vec3(look.x, 0, look.z);
		return f.lengthSqr() < 1e-4 ? new Vec3(0, 0, 1) : f.normalize();
	}

	private void startScare(ServerLevel level, ServerPlayer p, ConfigTree.Section c) {
		Vec3 flat = flat(p.getLookAngle());
		switch (scare) {
			case FACE -> {
				// his face, suddenly right in front of theirs
				koh.blinkTo(level, p.position().add(flat.scale(c.d("faceToFaceDistance"))));
				koh.faceTowards(p.getEyePosition(), 180f);
				koh.setAnim(Koh.LOOM);
				ServerNet.send(p, new Payloads.KohCue("scare", 0, 0, 30));
				BendingSounds.play(p, "koh.sting", 1f);
			}
			case RUSH -> {
				// a leap from where he is to a hand from their face
				KohCrawler.Spot s = koh.crawler().spotNear(level, p.position().add(flat.scale(c.d("rushStop"))), 3);
				if (s == null) {
					endScare(c);
					return;
				}
				koh.crawler().leap(s, c.i("rushLeapTicks"));
				BendingSounds.play(koh, "koh.rush");
			}
			case DROP -> {
				// up on the ceiling over them, out of sight for now
				KohCrawler.Spot s = koh.crawler().spotNear(level, p.getEyePosition().add(flat.scale(2.5)).add(0, 4, 0), 4);
				if (s == null || s.normal() != net.minecraft.core.Direction.DOWN) {
					scare = FACE;
					startScare(level, p, c);
					return;
				}
				koh.crawler().place(s);
				BendingSounds.play(p, "koh.creak", 0.9f);
			}
			case FLICKER -> ServerNet.send(p, new Payloads.KohCue("flicker", 0, c.i("flickers"), c.i("flickerEveryTicks")));
			case BEHIND -> {
				scareYaw = p.getYRot();
				if (!koh.blinkTo(level, p.position().subtract(flat.scale(2.6)), false)) {
					scare = FACE;
					startScare(level, p, c);
					return;
				}
				koh.faceTowards(p.getEyePosition(), 180f);
				BendingSounds.play(level, koh.head(), "koh.whisper_behind", 1f);
			}
			default -> {
				burstLeft = c.i("burstKeys");
				nextPrompt = ticks;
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
		return scare == BURST ? Math.min(w, c.i("burstWindow")) : w;
	}

	private void promptTick(ServerLevel level, ServerPlayer p, ConfigTree.Section c) {
		if (promptKey >= 0) {
			if (ticks > promptDeadline + c.i("answerSlackTicks")) emotion(level, p, "key");
			return;
		}
		if (paused || ticks < nextPrompt || (scare >= 0 && scare != BURST)) return;
		promptKey = koh.getRandom().nextInt(KEYS);
		promptId++;
		int w = window(c);
		promptDeadline = ticks + w;
		ServerNet.send(p, new Payloads.KohCue("prompt", promptId, promptKey, w));
		BendingSounds.play(p, "koh.prompt", 0.9f);
		if (scare == BURST) burstLeft--;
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
		nextPrompt = ticks + (scare == BURST && burstLeft > 0 ? c.i("burstGapTicks")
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
		koh.faceTowards(p.getEyePosition(), 180f);
		koh.setAnim(Koh.LUNGE);
		// the id carries how it comes at them (decision 129): a lunge, a strobe, a slide from the side, a rise from below
		ServerNet.send(p, new Payloads.KohCue("jumpscare", koh.getRandom().nextInt(4), koh.face(), cfg().i("jumpscareTicks")));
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
		koh.stopMoving();
	}
}
