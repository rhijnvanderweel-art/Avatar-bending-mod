package com.avatarbending.ability;

/** Input events sent from the client (or produced by NPC AI) while in fighting mode. */
public enum InputAction {
	RIGHT_PRESS, RIGHT_RELEASE, LEFT_PRESS, LEFT_RELEASE, SNEAK, JUMP, DOUBLE_JUMP;

	public static InputAction byId(int id) {
		InputAction[] v = values();
		return id >= 0 && id < v.length ? v[id] : null;
	}
}
