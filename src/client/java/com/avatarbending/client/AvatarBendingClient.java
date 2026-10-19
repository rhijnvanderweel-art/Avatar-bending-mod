package com.avatarbending.client;

import net.fabricmc.api.ClientModInitializer;

import com.avatarbending.AvatarBending;

public class AvatarBendingClient implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		AvatarBending.LOGGER.info("Avatar Bending client initializing");
	}
}
