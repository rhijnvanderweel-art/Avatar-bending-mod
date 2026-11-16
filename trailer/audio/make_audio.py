"""Builds the trailer's sound from trailer/out/cues.json: music, sound effects and ambience stems, plus the final mix.

python trailer/audio/make_audio.py  →  trailer/audio/{music,sfx,ambience}.wav and trailer/out/trailer_mix.wav
"""
from __future__ import annotations

import json
import sys
from pathlib import Path

import numpy as np

HERE = Path(__file__).resolve().parent
sys.path.insert(0, str(HERE))

import music  # noqa: E402
import sfx as X  # noqa: E402
from synth import (SR, bp, env_points, hp, lp, n, norm, osc, pan, pink, place, resample_speed, reverb, soft_clip,  # noqa: E402
                   stereo, t_axis, white, write_wav)

OUT = HERE.parent / "out"
TOTAL = 71.0


def birds(dur, density, seed=1):
    rng = np.random.default_rng(seed)
    out = np.zeros((n(dur), 2))
    t = rng.uniform(0, 1.0)
    while t < dur - 1.0:
        kind = rng.integers(0, 3)
        p = rng.uniform(-0.9, 0.9)
        g = rng.uniform(0.05, 0.16)
        if kind == 0:      # a quick trill
            for k in range(int(rng.integers(3, 8))):
                f = rng.uniform(3200, 4800)
                c = osc(0.05, f, f * rng.uniform(1.1, 1.4)) * np.hanning(n(0.05))
                place(out, pan(c * g, p), t + k * 0.065)
        elif kind == 1:    # a two-note whistle
            f = rng.uniform(2200, 3200)
            for k, r_ in enumerate((1.0, rng.uniform(0.75, 0.9))):
                c = osc(0.18, f * r_, f * r_ * 1.03) * np.hanning(n(0.18))
                place(out, pan(c * g, p), t + k * 0.22)
        else:              # chirp
            f = rng.uniform(2800, 5200)
            c = osc(0.09, f * 1.3, f) * np.hanning(n(0.09))
            place(out, pan(c * g, p), t)
        t += rng.exponential(1.0 / density)
    return reverb(out, 1.8, 0.35, 6000)


def wind(dur, level=1.0, seed=2, bright=1.0):
    rng = np.random.default_rng(seed)
    t = t_axis(dur)
    mod = 0.6 + 0.4 * np.sin(2 * np.pi * 0.11 * t + 1) * np.sin(2 * np.pi * 0.07 * t)
    base = lp(pink(dur, rng), 500 * bright) * mod
    leaves = lp(hp(pink(dur, rng), 2500), 7000) * (0.5 + 0.5 * np.sin(2 * np.pi * 0.23 * t + 2)) * 0.2 * bright
    return stereo(norm(base + leaves) * level, 0.8)


def ambience(cues):
    A = np.zeros((n(TOTAL), 2))
    R = lambda k: cues[k]["real"]
    stop = R("toph_stop")
    forest = wind(14.0, 0.45, 3) + birds(14.0, 2.4, 4) * 1.2
    forest[n(12.5):] *= np.linspace(1, 0.4, len(forest) - n(12.5))[:, None]
    place(A, forest, 0.0)
    clearing = wind(stop - 13.4, 0.3, 5, 0.8) + birds(stop - 13.4, 0.9, 6)
    clearing[:n(0.6)] *= np.linspace(0, 1, n(0.6))[:, None]
    # muffled inside the dust
    d0, d1 = R("toph_dust") - 13.4, R("aang_blast") - 13.4
    seg = clearing[n(d0):n(d1)]
    clearing[n(d0):n(d1)] = np.stack([lp(seg[:, c], 400) for c in range(2)], 1) * 0.8
    clearing[-n(0.15):] *= np.linspace(1, 0, n(0.15))[:, None]
    place(A, clearing, 13.4)
    # after the hush: only a low wind, and it fades under the awakening
    tense = wind(TOTAL - stop, 0.22, 7, 0.5)
    te = R("eyes_open")
    k0 = n(60.2 - stop)
    tense[k0:] = np.stack([lp(tense[k0:, c], 250) for c in range(2)], 1)
    tense[:n(1.5)] *= np.linspace(0, 1, n(1.5))[:, None]
    place(A, tense, stop + 0.2)
    A[n(te + 2.2):] *= 0.0
    return A


def effects(cues):
    S = np.zeros((n(TOTAL), 2))
    R = lambda k: cues[k]["real"]

    def put(x, at, g=1.0, p=None):
        if p is not None and x.ndim == 2:
            m = x.mean(1)
            x = pan(m, p)
        place(S, x, at, g)

    # --- forest / ride
    tp = R("toph_pass")
    rum = X.earth_rumble(TOTAL, 5)
    ride_env = np.interp(t_axis(TOTAL), [0, R("toph_rumble"), tp - 0.2, tp + 0.4, tp + 1.8, 7.25, 7.3, 13.4, 14.25, 14.4],
                         [0, 0, 0.7, 1.0, 0.45, 0.45, 0.9, 0.8, 0.9, 0.0])
    S += rum * ride_env[:, None] * 0.55
    put(X.boulder_flyby(9), tp - 0.4, 0.9)
    put(X.whoosh(1.0, 120, 900, 1.0, 0.45, 11), tp - 0.45, 0.6)
    put(X.block_break(55), R("title_smash"), 0.85)
    put(X.whoosh(0.6, 400, 2500, 1.4, 0.3, 12), R("title_smash") - 0.05, 0.4)
    for c in [s["t0"] for s in cues["_shots"]][1:]:
        if c in (7.25, 9.6, 11.9, 35.3, 13.4):
            put(X.cut_whoosh(int(c * 10)), c - 0.2, 0.35)
    # --- clearing fight
    fl = cues["_fireballs"]
    put(X.fire_launch(20, 1.0), R("zuko_fireball1") - 0.03, 0.85)
    put(X.fire_travel(R("toph_hit") - R("zuko_fireball1"), 21), R("zuko_fireball1"), 0.35)
    put(X.fire_explode(22), R("toph_hit"), 0.95)
    put(X.body_hit(50), R("toph_hit"), 0.7)
    put(X.crash(10), R("toph_hit") + 0.03, 0.5)
    put(X.body_fall(51), R("toph_land"), 0.7)
    put(X.jump_hop(54), R("toph_kipup") + 0.1, 0.8)
    put(X.stomp(6), R("toph_stomp1"), 0.8)
    put(X.boulder_rise(7), R("toph_stomp1") + 0.05, 0.75)
    put(X.boulder_throw(8), R("boulder1_throw") - 0.05, 0.7)
    put(X.boulder_flyby(19), R("boulder1_miss") - 0.4, 1.0)
    put(X.crash(13), R("boulder1_crash"), 0.75)
    put(X.footsteps(20.2 - 19.9, 6.5, 70, 0.3), 19.9)
    for i, tl in enumerate(cues["_whip"]):
        put(X.water_swish(30 + i), tl - 0.12, 0.6)
    put(X.splash(31, 1.0), R("whip_splash"), 0.85)
    for i, tl in enumerate(cues["_whip"][1:]):
        th = tl + 0.22
        put(X.splash(40 + i, 0.6), th, 0.55)
        put(X.flame_guard(24 + i), th - 0.06, 0.7)
        put(X.steam(32 + i), th + 0.02, 0.5)
    put(X.footsteps(24.3 - 23.6, 8.0, 80, 0.35), 23.6)
    put(X.stomp(60), R("toph_dust") - 0.02, 0.85)
    put(X.dust_veil(12), R("toph_dust"), 0.9)
    # --- air & fire
    put(X.air_blast(41), R("aang_blast") - 0.03, 1.0)
    for i, (tf, ta) in enumerate(zip(fl["launch"][1:], fl["hit"][1:])):
        put(X.fire_launch(60 + i, 0.8), tf - 0.03, 0.7, p=0.3)
        put(X.gust(70 + i, 0.45), ta - 0.12, 0.65, p=-0.3)
        put(X.fire_puff(80 + i), ta, 0.6)
    put(X.air_jump(42), R("aang_jump"), 0.85)
    put(X.jump_hop(90), R("aang_land"), 0.8)
    put(X.gust(91, 0.4), R("aang_land") - 0.05, 0.35)
    # --- water vs earth
    put(X.ice_form(33, 1.0), R("ice_form"), 0.6)
    put(X.wall_rise(11), R("wall_up"), 0.85)
    for i, ts in enumerate(cues["_spikes"]):
        put(X.ice_fire(34 + i), ts - 0.05, 0.55, p=-0.2 + 0.15 * i)
        put(X.ice_shatter(35 + i), ts + 0.18, 0.6, p=0.2)
    put(X.wall_rise(14, 0.5), R("wall_down"), 0.55)
    put(X.stomp(15), R("toph_stomp2") - 0.05, 0.7)
    put(X.boulder_rise(16), R("toph_stomp2"), 0.6)
    put(X.boulder_throw(17), R("boulder2_throw") - 0.05, 0.7)
    put(X.whoosh(0.5, 300, 1600, 1.2, 0.4, 18), R("katara_dive"), 0.45)
    put(X.boulder_flyby(29), R("boulder2_throw") + 0.05, 0.7)
    put(X.body_fall(52), R("katara_dive") + 0.42, 0.55)
    put(X.crash(23), R("boulder2_crash"), 0.7)
    put(X.water_swish(26), R("freeze_whip") - 0.08, 0.55)
    put(X.freeze(36), R("freeze_ice"), 0.8)
    for t in (42.15, 42.35, 42.55):
        put(X.ice_form(int(t * 100), 0.3), t, 0.25)
    # --- the sweep kick
    put(X.wind_spin(43), 43.3, 0.35)
    put(X.crescent_kick(25), R("zuko_kick") - 0.25, 0.85)
    put(X.body_fall(53), R("aang_fall"), 0.85)
    put(X.ice_shatter(37), R("thaw"), 0.7)
    put(X.splash(38, 0.4), R("thaw") + 0.03, 0.4)
    put(X.whoosh(0.4, 400, 1200, 1.2, 0.5, 19), R("help_up"), 0.3)
    put(X.fist_bump(56), R("toph_punch_shoulder"), 0.7)
    put(X.footsteps(1.7, 3.2, 100, 0.22), 47.3)
    for t in (49.3, 49.5, 49.6, 49.9, 51.05):
        put(X.jump_hop(int(t * 10)), t, 0.5)
        put(X.jump_hop(int(t * 10) + 1), t + 0.42, 0.6)
    put(X.wind_spin(44), R("aang_spin"), 0.6)
    put(X.fist_bump(57), R("fist_bump"), 0.8)
    for i in range(4):
        put(X.clap(110 + i), 50.3 + 0.2 * i + 0.1, 0.4)
    # --- tension
    for i in range(3):
        put(X.seismic_pulse(13 + i), R("seismic") + 0.35 * i, 0.7 - 0.15 * i)
    put(X.whoosh(0.5, 300, 1000, 1.0, 0.5, 20), R("toph_point") - 0.15, 0.25)
    lz = X.lightning_crackle(60.2 - 54.0, 60, 1.0)
    lz *= np.interp(t_axis(60.2 - 54.0), [0, 1.5, 1.7, 6.2], [0.06, 0.06, 0.7, 0.8])[:, None]
    put(lz, 54.0, 0.75)
    put(X.footsteps(60.15 - 58.9, 9.0, 120, 0.4), 58.9)
    put(X.footsteps(60.15 - 58.95, 9.4, 130, 0.35), 58.95)
    put(X.slowmo_drop(63), 60.1, 0.9)
    slow_lz = resample_speed(X.lightning_crackle(1.4, 61, 0.8), 0.45)
    slow_lz = np.stack([lp(slow_lz[:, c], 900) for c in range(2)], 1)
    put(slow_lz, 60.3, 0.5)
    te = R("eyes_open")
    put(X.avatar_awaken(65), te - 0.02, 1.0)
    put(X.air_blast(46), te + 0.05, 0.5)
    put(X.final_boom(66), te + 2.2, 0.9)
    return S


def master(*stems):
    mix = sum(stems)
    # gentle glue: soft clip, then normalise to -1 dBFS
    mix = soft_clip(mix * 1.1, 1.2)
    peak = np.max(np.abs(mix))
    return mix * (0.89 / peak)


def main():
    cues = json.loads((OUT / "cues.json").read_text())
    print("ambience...", flush=True)
    amb = ambience(cues)
    print("effects...", flush=True)
    fx = effects(cues)
    print("music...", flush=True)
    mus = music.score(cues, TOTAL)
    mus = reverb(mus, 1.6, 0.22, 7000)
    # levels
    mus *= 0.42 / max(1e-9, np.percentile(np.abs(mus), 99.5))
    fx *= 0.62 / max(1e-9, np.percentile(np.abs(fx), 99.9))
    amb *= 0.09 / max(1e-9, np.percentile(np.abs(amb), 99.5))
    # duck music under the biggest hits
    write_wav(HERE / "music.wav", mus)
    write_wav(HERE / "sfx.wav", fx)
    write_wav(HERE / "ambience.wav", amb)
    import subprocess
    for nm in ("music", "sfx", "ambience"):
        subprocess.run(["ffmpeg", "-y", "-loglevel", "error", "-i", str(HERE / f"{nm}.wav"), "-c:a", "libvorbis", "-q:a", "6",
                        str(HERE / f"{nm}.ogg")], check=True)
    mix = master(mus, fx, amb)
    write_wav(OUT / "trailer_mix.wav", mix)
    print("done", flush=True)


if __name__ == "__main__":
    main()
