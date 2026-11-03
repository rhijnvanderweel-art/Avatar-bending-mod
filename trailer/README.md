# Avatar Bending: the trailer (Blender)

A 71-second cinematic trailer for the mod, made entirely in Blender from scripts. Everything in it is built from this
repository:

- **Characters**: the five Blockbench models in `trailer/models/` (Aang, Katara, Toph, Zuko, Azula), re-rigged on a
  clean armature each (`root → hips → body → head / arms`, `hips → legs`) so they move like Minecraft players: rigid
  limbs, smooth easing.
- **Blocks**: original 16×16 pixel textures in the Minecraft style (`trailer/textures/`, drawn by
  `blender/tex.py`): grass, dirt, the path, stone, cobblestone, oak and birch, leaves, flowers, water, ice.
- **Bending effects**: the mod's own effect textures and particle sprites (fire, water, ice, wind, rock, dust,
  lightning, the Avatar State eye glow), shaped like the mod draws them: box models in the Minecraft style.
- **Sound**: an original score, sound effects and forest ambience, all synthesized (`audio/`).

## Open it

Open `out/avatar_bending_trailer.blend` in **Blender 5.2** or newer. Press play: the cameras switch by themselves (one
camera per shot, bound to the timeline markers), and the music and sound effects are in the Video Sequencer.

The finished video is `out/avatar_bending_trailer.mp4` (rendered here at 1280×720 with low settings, because this
machine had no graphics card).

## Render it in full quality

The file is set up for EEVEE at 1920×1080, 24 fps, frames 1–1704. On a computer with a graphics card:

1. *Output Properties*: pick a folder, and *File Format* **FFmpeg Video** (container MPEG-4, codec H.264, audio AAC)
   to get one video with sound. Or keep PNG frames and add the sound afterwards.
2. *Render Properties → Sampling → Render*: 32 or 64 samples looks best (the preview used 6).
3. *Render → Render Animation* (Ctrl+F12).

Things you can tweak:

- **Look**: the compositor (*Compositing* workspace) has the bloom, the tint per mood, saturation, vignette and the
  fades. The haze that makes the light shafts is the `Haze` cube (its volume density). The sun is `Sun`.
- **Far forest**: far away, the world is drawn with simple stand-ins (`Far LOD` collection) to keep it light. Each
  shot switches the full-detail chunks on near its camera (keyframed *Disable in Renders*).
- **Slow motion**: the `Story Clock` empty's X position is the story time in seconds; effects follow it.

## Build it again from the scripts

The scene is generated; the scripts are the source:

```
python3.13 -m venv venv && venv/bin/pip install bpy==5.2.3 numpy scipy pillow
venv/bin/python trailer/blender/build_trailer.py          # → out/avatar_bending_trailer.blend (about 2 minutes)
venv/bin/python trailer/audio/make_audio.py               # → audio/*.wav and out/trailer_mix.wav (needs out/cues.json)
venv/bin/python trailer/blender/build_trailer.py          # again, so the sound strips go into the .blend
venv/bin/python trailer/blender/render_frames.py out/avatar_bending_trailer.blend out/frames 1 1704 \
       --res 1280x720 --samples 6 --fast                 # the cheap settings used without a graphics card
ffmpeg -framerate 24 -i out/frames/%05d.png -i out/trailer_mix.wav -c:v libx264 -crf 17 -pix_fmt yuv420p \
       -c:a aac -b:a 192k -shortest out/avatar_bending_trailer.mp4
```

| Script | What it makes |
|---|---|
| `blender/tex.py` | the block textures |
| `blender/world.py`, `worldbuild.py` | the voxel world (path, forest, clearing, pond, ridge), meshed with corner shading, waving leaves and grass, far stand-ins |
| `blender/chars.py` | the five characters from the glTF models |
| `blender/anim.py` | keyframing, the story clock and slow motion, Minecraft-style motion helpers |
| `blender/story.py` | the choreography, beat by beat |
| `blender/vfx.py`, `particles.py`, `story_fx.py`, `text3d.py` | the bending effects, particles and the titles |
| `blender/shots.py` | the 32 camera shots and the colour grade |
| `blender/look.py` | sky, sun, haze, materials, render settings, compositor |
| `audio/` | the synthesizer, sound effects, score and mix |

## The story

1. **Forest** (0–13 s): a quiet path seen from a tree, the title on the path; Toph surfs past on her Earth Wave and
   smashes through it, then rides through the forest, eager.
2. **Sparring** (13–46 s): Zuko's fireball knocks her off; her boulder nearly takes his head off; Katara's water whip
   combo against Zuko's flame guard; Toph's Dust Veil and the quiet from high above; Aang blasts the dust away; fire
   against air (deflections, the air jump over Zuko); ice spikes against a stone wall, a boulder, a dodge and a deep
   freeze; Zuko's burning 180° sweep kick takes Aang down.
3. **Friends** (46–51.6 s): everybody up again, happy.
4. **Tension** (51.6–71 s): Toph feels something, silence; she points: Azula on the ridge, lightning on her fingers,
   *"First Minecraft ATLA mod featuring sub-bending"* behind her. The others charge, slow motion, and Aang, meditating,
   opens his eyes: glowing, tattoos glowing. The Avatar State.
