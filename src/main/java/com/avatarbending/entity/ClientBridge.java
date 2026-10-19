package com.avatarbending.entity;

/**
 * Lets common code (effect entities) hand their client-side visuals to client-only code without referencing client
 * classes. The client entrypoint installs the real implementation; on a dedicated server it stays a no-op.
 */
public interface ClientBridge {
	ClientBridge NONE = new ClientBridge() {
	};

	/** Client tick of an effect entity: particles, loop sounds. */
	default void effectTick(BendingEffectEntity entity) {
	}

	final class Holder {
		static ClientBridge instance = NONE;

		private Holder() {
		}
	}

	static ClientBridge get() {
		return Holder.instance;
	}

	static void install(ClientBridge bridge) {
		Holder.instance = bridge;
	}
}
