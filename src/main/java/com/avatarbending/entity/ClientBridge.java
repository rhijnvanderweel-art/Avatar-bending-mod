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

	/**
	 * Movement keys of the local player if {@code rider} is them (x = strafe left, y = forward, each -1..1), else null.
	 * Water Spout is steered on its rider's own client, like a boat.
	 */
	default net.minecraft.world.phys.Vec2 localMoveInput(net.minecraft.world.entity.Entity rider) {
		return null;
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
