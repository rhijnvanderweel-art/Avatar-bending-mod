package com.avatarbending.client.look.earth;

/**
 * The real blocks a wall, pillar or bridge is made of, as its look asks for them (decision 139): the look is a shell round
 * them that shoots up ahead of them, stands as long as they stand and breaks where they go.
 */
public interface Cells {
	/** True while a real block stands this many blocks east, above and south of the look's own block. */
	boolean stands(int dx, int dy, int dz);
}
