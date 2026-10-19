# In-game testing checklist

One section per phase. Each has what to check alone, a **2 players** part (LAN or a local dedicated server) and, once there are animations, an **Animation review** part.

How to get a test build: open the repository's **Actions** tab on GitHub, open the latest green "build" run for the branch, download the `avatarbending-jar` artifact, and put the jar (not the `-sources` one) in your `mods` folder next to Fabric API `0.164.0+26.3` for Minecraft 26.3 with Fabric Loader 0.19.5 or newer.

## Phase 1 — setup

Nothing gameplay-related yet. Optional smoke test:

- [ ] The game starts with the mod installed; the mod list shows "Avatar Bending" with its icon.
- [ ] The log contains `Avatar Bending initializing` (and `Avatar Bending client initializing` on the client).

**2 players**

- [ ] A second player with the same mods can join a LAN world (or a dedicated server with the mod) without errors.
