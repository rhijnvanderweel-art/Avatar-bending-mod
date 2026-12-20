package com.avatarbending.client.trials;

import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;

import com.avatarbending.bender.Element;
import com.avatarbending.client.extension.ClientExtension;
import com.avatarbending.client.fx.TrialsClientFx;
import com.avatarbending.client.hud.Feedback;
import com.avatarbending.client.render.TrialOrbRenderer;
import com.avatarbending.client.render.TrialRingRenderer;
import com.avatarbending.client.talk.TalkClient;
import com.avatarbending.trials.TrialsRegistry;

/**
 * The trials of the Avatar's client half (decision 135; an extension since decision 138): the white orb and the air
 * trial's rings drawn, the trials' bursts, the orb's voice and the notice when all four trials make a bender the Avatar.
 */
public final class TrialsClientExtension implements ClientExtension {
	@Override
	public void init() {
		EntityRendererRegistry.register(TrialsRegistry.TRIAL_ORB, TrialOrbRenderer::new);
		EntityRendererRegistry.register(TrialsRegistry.TRIAL_RING, TrialRingRenderer::new);
		TrialsClientFx.register();
		// the orb high and bubbly
		TalkClient.speaker("trial_orb", 1.05f, 0.3f);
		Feedback.noticeStyle("avatar_trials", Element.AVATAR, 0xFFF4DC);
	}
}
