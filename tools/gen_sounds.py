#!/usr/bin/env python3
"""Generates every synthesized placeholder sound (.ogg Vorbis) and records it in tools/manifest_sounds.json.

Run from the repository root:  python3 tools/gen_sounds.py
Sounds that can be built from vanilla sound files are NOT made here; they are defined in sounds.json by
pointing at vanilla .ogg files (see SOUNDS.md). This script only covers what vanilla cannot.
"""
from __future__ import annotations

import json
import sys
import zlib
from pathlib import Path

import numpy as np

sys.path.insert(0, str(Path(__file__).parent))
import synth as s  # noqa: E402

ROOT = Path(__file__).resolve().parent.parent
SOUNDS = ROOT / "src/main/resources/assets/avatarbending/sounds"

REGISTRY: list[tuple[str, str, str, callable]] = []


def sound(name: str, category: str, description: str):
    def deco(fn):
        REGISTRY.append((name, category, description, fn))
        return fn
    return deco


# =================================================================== UI

@sound("ui/click", "UI", "Pixel button click")
def ui_click():
    body = s.osc(0.05, 1900, 900, "square") * s.env_exp(0.05, 0.001, 0.012)
    tick = s.highpass(s.white(0.02), 3000) * s.env_exp(0.02, 0.0005, 0.003)
    return s.fade(s.mix((body, 0.7, 0), (tick, 0.4, 0)))


@sound("ui/hover", "UI", "Soft tick when the mouse moves over a button or tab")
def ui_hover():
    return s.fade(s.osc(0.035, 2600, 2400, "sine") * s.env_exp(0.035, 0.001, 0.008))


@sound("dialogue/blip", "Spirit World dialogue", "One letter appearing in the spirit dialogue box (pitched per speaker in code)")
def dialogue_blip():
    tone = s.osc(0.045, 520, 500, "tri") * s.env_exp(0.045, 0.002, 0.018)
    return s.fade(s.lowpass(tone, 3000))



def bell(dur, f, decay=0.35, partials=((1.0, 1.0), (2.0, 0.5), (2.76, 0.3), (5.4, 0.12))):
    out = np.zeros(int(dur * s.SR))
    for ratio, amp in partials:
        out += amp * s.osc(dur, f * ratio, kind="sine") * s.env_exp(dur, 0.002, decay / ratio ** 0.5)
    return out


def whoosh(dur, f0, f1, q=1.6, peak=0.5):
    return s.sweep_bandpass(s.white(dur), f0, f1, q=q) * s.env_swell(dur, peak, 1.6)


@sound("ui/stance_on", "UI", "Entering fighting mode: rising whoosh with a soft chime")
def ui_stance_on():
    w = whoosh(0.4, 300, 2200, q=1.4, peak=0.65)
    tone = bell(0.6, 660, 0.25) * 0.5 + bell(0.6, 990, 0.2) * 0.3
    return s.fade(s.reverb(s.mix((w, 1.0, 0), (tone, 0.6, 0.18)), wet=0.2, tail=0.3))


@sound("ui/stance_off", "UI", "Leaving fighting mode: falling whoosh")
def ui_stance_off():
    w = whoosh(0.35, 1800, 250, q=1.4, peak=0.35)
    tone = s.osc(0.3, 440, 330, "tri") * s.env_exp(0.3, 0.005, 0.08)
    return s.fade(s.mix((w, 1.0, 0), (s.lowpass(tone, 2000), 0.35, 0.05)))


@sound("ui/slot", "UI", "Switching the selected ability slot")
def ui_slot():
    t = s.osc(0.04, 2200, 1800, "tri") * s.env_exp(0.04, 0.001, 0.01)
    n = s.bandpass(s.white(0.02), 2000, 6000) * s.env_exp(0.02, 0.0005, 0.004)
    return s.fade(s.mix((t, 0.8, 0), (n, 0.3, 0)))


@sound("ui/sub_switch", "UI", "Switching to or from the sub-element hotbar")
def ui_sub_switch():
    a = s.osc(0.06, 900, kind="tri") * s.env_exp(0.06, 0.002, 0.02)
    b = s.osc(0.07, 1350, kind="tri") * s.env_exp(0.07, 0.002, 0.025)
    return s.fade(s.lowpass(s.mix((a, 0.8, 0), (b, 0.8, 0.055)), 5000))


@sound("ui/tab", "UI", "Switching a tab in the skill tree screen")
def ui_tab():
    c = s.osc(0.05, 1400, 1200, "sine") * s.env_exp(0.05, 0.001, 0.015)
    n = s.lowpass(s.white(0.05), 2500) * s.env_exp(0.05, 0.001, 0.01)
    return s.fade(s.mix((c, 0.7, 0), (n, 0.4, 0)))


@sound("ui/screen_open", "UI", "Opening the skill tree or element screen: paper swish and a soft chime")
def ui_screen_open():
    w = whoosh(0.3, 900, 3200, q=2.0, peak=0.6)
    cr = s.highpass(s.crackle(0.3, density=50, decay=0.002), 2000) * 0.25
    ch = bell(0.7, 880, 0.3)
    return s.fade(s.reverb(s.mix((w, 0.9, 0), (cr, 1.0, 0), (ch, 0.35, 0.12)), wet=0.18, tail=0.3))


@sound("ui/screen_close", "UI", "Closing the skill tree or element screen")
def ui_screen_close():
    w = whoosh(0.25, 3000, 800, q=2.0, peak=0.3)
    return s.fade(w)


@sound("ui/element_chosen", "UI", "Element chosen: rising bell arpeggio")
def ui_element_chosen():
    notes = [523.25, 659.25, 783.99, 1046.5]
    parts = [(bell(1.2, f, 0.5), 0.55, k * 0.09) for k, f in enumerate(notes)]
    return s.fade(s.reverb(s.mix(*parts), wet=0.3, tail=0.8))


@sound("ui/unlock", "UI", "Ability unlocked or avatar slot available: sparkle chime")
def ui_unlock():
    notes = [783.99, 987.77, 1174.66, 1567.98]
    parts = [(bell(0.9, f, 0.35), 0.5, k * 0.06) for k, f in enumerate(notes)]
    shimmer = s.highpass(s.white(0.8), 5000) * s.env_swell(0.8, 0.3, 2.0) * 0.15
    return s.fade(s.reverb(s.mix(*parts, (shimmer, 1.0, 0.1)), wet=0.3, tail=0.6))


@sound("ui/keybind_set", "UI", "A key binding was changed")
def ui_keybind_set():
    a = s.osc(0.06, 700, kind="sine") * s.env_exp(0.06, 0.002, 0.025)
    b = s.osc(0.09, 1050, kind="sine") * s.env_exp(0.09, 0.002, 0.04)
    return s.fade(s.mix((a, 0.7, 0), (b, 0.7, 0.06)))


@sound("ui/achievement", "UI", "Bending achievement toast: short three-note fanfare")
def ui_achievement():
    notes = [(587.33, 0.0), (739.99, 0.12), (880.0, 0.24), (1174.66, 0.24)]
    parts = [(bell(1.4, f, 0.6), 0.5, t) for f, t in notes]
    return s.fade(s.reverb(s.mix(*parts), wet=0.35, tail=0.9))


@sound("status/stamina_low", "Status", "Stamina dropped below the low threshold: soft double heartbeat")
def stamina_low():
    beat = s.osc(0.18, 70, 45, "sine") * s.env_exp(0.18, 0.004, 0.05)
    return s.fade(s.mix((beat, 1.0, 0), (beat, 0.7, 0.2)))


@sound("status/stamina_empty", "Status", "Stamina ran out: falling tone and a tired breath")
def stamina_empty():
    tone = s.osc(0.45, 600, 180, "tri") * s.env_exp(0.45, 0.005, 0.18)
    breath = s.bandpass(s.white(0.5), 400, 1800) * s.env_swell(0.5, 0.35, 1.5)
    return s.fade(s.mix((s.lowpass(tone, 3000), 0.6, 0), (breath, 0.5, 0.05)))


@sound("status/cooldown_ready", "Status", "An ability came off cooldown: light ding")
def cooldown_ready():
    return s.fade(bell(0.45, 1320, 0.15))


@sound("status/burnout_start", "Status", "Burn-out begins: deep drone and swelling hiss")
def burnout_start():
    drone = s.osc(1.1, 90, 50, "saw") * s.env_swell(1.1, 0.25, 1.2)
    hiss = s.lowpass(s.white(1.1), 1200) * s.env_swell(1.1, 0.3, 1.5)
    return s.fade(s.mix((s.lowpass(drone, 400), 0.8, 0), (hiss, 0.35, 0)))


@sound("status/burnout_end", "Status", "Burn-out ends: rising airy sparkle")
def burnout_end():
    w = whoosh(0.6, 400, 4000, q=2.5, peak=0.7)
    ch = bell(0.6, 1046.5, 0.25)
    return s.fade(s.reverb(s.mix((w, 0.6, 0), (ch, 0.4, 0.3)), wet=0.25, tail=0.4))


@sound("fail/generic", "Failure", "Ability refused (generic): short dull buzz")
def fail_generic():
    b = s.lowpass(s.osc(0.14, 180, 150, "square"), 1200) * s.env_exp(0.14, 0.003, 0.05)
    return s.fade(b)


@sound("fail/stamina", "Failure", "Not enough stamina: two weak thuds")
def fail_stamina():
    t = s.osc(0.12, 140, 80, "sine") * s.env_exp(0.12, 0.002, 0.04)
    return s.fade(s.mix((t, 0.9, 0), (t, 0.6, 0.11)))


@sound("fail/cooldown", "Failure", "Ability still on cooldown: tick-tock")
def fail_cooldown():
    a = s.bandpass(s.white(0.03), 1500, 4000) * s.env_exp(0.03, 0.0005, 0.006)
    b = s.bandpass(s.white(0.03), 900, 2500) * s.env_exp(0.03, 0.0005, 0.006)
    return s.fade(s.mix((a, 1.0, 0), (b, 1.0, 0.09)))


@sound("fail/no_water", "Failure", "No water source in reach: dry hiss")
def fail_no_water():
    return s.fade(s.sweep_bandpass(s.white(0.3), 3000, 900, q=1.5) * s.env_exp(0.3, 0.01, 0.1))


@sound("fail/burn_out", "Failure", "Tried to bend while burned out: weak sizzle")
def fail_burn_out():
    cr = s.crackle(0.35, density=140, decay=0.002)
    return s.fade(s.highpass(cr, 1500) * s.env_exp(0.35, 0.01, 0.12))


@sound("fail/locked", "Failure", "Ability not unlocked yet: dull lock clunk")
def fail_locked():
    k = s.lowpass(s.white(0.08), 900) * s.env_exp(0.08, 0.001, 0.02)
    t = s.osc(0.1, 220, 160, "tri") * s.env_exp(0.1, 0.002, 0.03)
    return s.fade(s.mix((k, 0.8, 0), (t, 0.6, 0.01)))


# =================================================================== air (phase 4)

def wind_bed(dur, lo, hi, lfo_hz, depth=0.5, kind="pink"):
    """Wind noise whose band moves slowly up and down (LFO), for loops."""
    noise = s.pink(dur) if kind == "pink" else s.brown(dur)
    n = len(noise)
    out = np.zeros(n)
    block = 512
    t_all = np.arange(n) / s.SR
    for i in range(0, n, block):
        t = t_all[i]
        c = (lo + hi) / 2 + (hi - lo) / 2 * np.sin(2 * np.pi * lfo_hz * t)
        seg = s.bandpass(noise[max(0, i - 2048):i + block], max(40, c * 0.6), min(s.SR / 2 - 500, c * 1.6))
        out[i:i + block] = seg[-len(noise[i:i + block]):]
    amp = 1 - depth / 2 + depth / 2 * np.sin(2 * np.pi * lfo_hz * 0.5 * t_all + 1.3)
    return out * amp


@sound("air/gust", "Air", "Gust release: short sharp wind wave")
def air_gust():
    w = whoosh(0.38, 380, 2600, q=1.3, peak=0.35)
    thump = s.lowpass(s.white(0.12), 300) * s.env_exp(0.12, 0.002, 0.04)
    return s.fade(s.mix((w, 1.0, 0), (thump, 0.5, 0.0)))


@sound("air/gust_impact", "Air", "A gust or air blade hits something: soft burst of air")
def air_gust_impact():
    burst = s.lowpass(s.white(0.32), 1600) * s.env_exp(0.32, 0.003, 0.08)
    tail = whoosh(0.3, 1800, 500, q=1.2, peak=0.2)
    return s.fade(s.mix((burst, 0.9, 0), (tail, 0.5, 0.02)))


@sound("air/vortex_loop", "Air", "Vortex Beam loop: swirling suction wind (loops)")
def air_vortex_loop():
    bed = wind_bed(2.4, 500, 1700, 1.25, depth=0.6)
    return s.loopable(s.normalize(bed), 0.25)


@sound("air/scooter_start", "Air", "Air Scooter forms under the feet: rising swirl")
def air_scooter_start():
    return s.fade(whoosh(0.55, 300, 1900, q=1.5, peak=0.7))


@sound("air/scooter_loop", "Air", "Air Scooter loop: fast spinning whirr (loops)")
def air_scooter_loop():
    dur = 1.6
    t = s.t_axis(dur)
    bed = s.bandpass(s.pink(dur), 600, 2400) * (0.65 + 0.35 * np.sin(2 * np.pi * 12.5 * t))
    hum = s.osc(dur, 140, kind="tri") * 0.25 * (0.8 + 0.2 * np.sin(2 * np.pi * 12.5 * t))
    return s.loopable(s.normalize(s.mix((bed, 1.0, 0), (hum, 1.0, 0))), 0.2)


@sound("air/puff_end", "Air", "An air ability ends: falling puff")
def air_puff_end():
    return s.fade(whoosh(0.42, 1600, 260, q=1.4, peak=0.25))


@sound("air/slash_charge", "Air", "Gale Slash / Stomp Burst charging: rising pressure")
def air_slash_charge():
    w = s.sweep_bandpass(s.pink(1.1), 250, 1400, q=2.0) * s.env_swell(1.1, 0.85, 1.4)
    return s.fade(w)


@sound("air/slash", "Air", "Gale Slash release: thin slicing whoosh with a crack")
def air_slash():
    w = whoosh(0.32, 3400, 700, q=3.0, peak=0.2)
    crack = s.highpass(s.white(0.03), 2500) * s.env_exp(0.03, 0.0005, 0.006)
    return s.fade(s.mix((w, 1.0, 0), (crack, 0.45, 0.01)))


@sound("air/stomp", "Air", "Stomp Burst: deep foot thump and blast of air")
def air_stomp():
    thump = s.osc(0.5, 85, 38, "sine") * s.env_exp(0.5, 0.002, 0.12)
    blast = s.lowpass(s.white(0.6), 900) * s.env_exp(0.6, 0.005, 0.14)
    w = whoosh(0.6, 1200, 300, q=1.2, peak=0.15)
    return s.fade(s.mix((thump, 1.0, 0), (blast, 0.6, 0.01), (w, 0.5, 0.03)))


@sound("air/gale_gather", "Air", "Gale Cannon (decision 121): all the air around is dragged into the hands, a rising, rushing roar")
def air_gale_gather():
    dur = 4.6
    rush = s.sweep_bandpass(s.pink(dur), 150, 3200, q=1.4) * s.env_swell(dur, 0.92, 1.3)
    howl = s.osc(dur, 180, 620, "sine") * s.env_swell(dur, 0.9, 2.0) * 0.18
    rumble = s.lowpass(s.brown(dur), 120, order=4) * s.env_swell(dur, 0.8, 1.2) * 0.8
    return s.fade(s.reverb(s.mix((rush, 1.0, 0), (howl, 0.8, 0), (rumble, 0.9, 0)), wet=0.35, tail=0.6))


@sound("air/gale_ready", "Air", "Gale Cannon (decision 121): the gathered air strains to break loose, a whine climbing to the blast")
def air_gale_ready():
    dur = 2.1
    whine = s.osc(dur, 300, 1400, "saw") * s.env_swell(dur, 0.97, 1.6) * 0.12
    press = s.sweep_bandpass(s.white(dur), 400, 6000, q=2.5) * s.env_swell(dur, 0.97, 1.5)
    sub = s.osc(dur, 40, 70, "sine") * s.env_swell(dur, 0.97, 1.2) * 0.8
    return s.fade(s.mix((s.lowpass(whine, 4000), 1.0, 0), (press, 0.8, 0), (sub, 1.0, 0)))


@sound("air/stomp_crack", "Air", "Stomp Burst (decision 121): the ground cracks open with a deep crunch")
def air_stomp_crack():
    crunch = s.bandpass(s.crackle(0.9, 260, 0.005), 200, 3000) * s.env_exp(0.9, 0.003, 0.25)
    boom = s.osc(0.9, 70, 32, "sine") * s.env_exp(0.9, 0.003, 0.3)
    rub = s.lowpass(s.brown(0.9), 300, order=4) * s.env_exp(0.9, 0.01, 0.35)
    return s.fade(s.reverb(s.mix((crunch, 0.9, 0), (boom, 1.0, 0), (rub, 0.7, 0)), wet=0.3, tail=0.6))


@sound("air/stomp_dust", "Air", "Stomp Burst (decision 121): dust hissing and roaring up out of the cracks (loops)")
def air_stomp_dust():
    dur = 2.0
    hiss = s.bandpass(s.white(dur), 1500, 7000) * 0.45
    roar = s.lowpass(s.pink(dur), 600) * 0.7
    grit = s.bandpass(s.crackle(dur, 140, 0.003), 800, 5000) * 0.35
    return s.loopable(s.mix((hiss, 1.0, 0), (roar, 1.0, 0), (grit, 1.0, 0)))


@sound("air/stomp_spray", "Air", "Stomp Burst (decision 122): half a second after the stamp the dust bursts out of the cracks, a pressurised blast")
def air_stomp_spray():
    dur = 1.6
    # the cracks blow: a hard thump, a rushing pressure blast that opens up bright and settles into a roar
    thump = s.osc(dur, 90, 34, "sine") * s.env_exp(dur, 0.002, 0.22)
    blast = s.sweep_bandpass(s.white(dur), 500, 5200, q=1.4) * s.env_exp(dur, 0.01, 0.55)
    roar = s.lowpass(s.pink(dur), 900) * s.env_exp(dur, 0.04, 0.8)
    grit = s.bandpass(s.crackle(dur, 320, 0.004), 900, 6000) * s.env_exp(dur, 0.005, 0.45)
    mix = s.mix((thump, 1.0, 0), (blast, 0.9, 0), (roar, 0.8, 0), (grit, 0.5, 0))
    mix = np.tanh(mix * 1.8) / np.tanh(1.8)
    return s.fade(s.reverb(mix, room=0.55, wet=0.25, tail=0.8))


@sound("air/twister_start", "Air", "Twister forms: swirling rise")
def air_twister_start():
    w = s.sweep_bandpass(s.pink(1.0), 200, 1500, q=1.6) * s.env_swell(1.0, 0.75, 1.3)
    return s.fade(w)


@sound("air/twister_loop", "Air", "Twister loop: roaring tornado (loops, follows the twister)")
def air_twister_loop():
    bed = wind_bed(3.0, 220, 900, 0.8, depth=0.5, kind="brown")
    top = wind_bed(3.0, 900, 2200, 1.7, depth=0.7) * 0.35
    return s.loopable(s.normalize(s.mix((bed, 1.0, 0), (top, 1.0, 0))), 0.3)


@sound("air/sphere_start", "Air", "Wind Sphere forms: airy bubble whoosh with shimmer")
def air_sphere_start():
    w = whoosh(0.6, 400, 2000, q=1.8, peak=0.6)
    shimmer = s.highpass(s.white(0.6), 6000) * s.env_swell(0.6, 0.6, 2.0) * 0.25
    return s.fade(s.mix((w, 1.0, 0), (shimmer, 1.0, 0)))


@sound("air/sphere_loop", "Air", "Wind Sphere loop: soft circling hum (loops)")
def air_sphere_loop():
    bed = wind_bed(2.0, 700, 1500, 2.0, depth=0.4) * 0.6
    hum = s.osc(2.0, 220, kind="sine") * 0.12
    return s.loopable(s.normalize(s.mix((bed, 1.0, 0), (hum, 1.0, 0))), 0.25)


@sound("air/sphere_hit", "Air", "Wind Sphere absorbs a hit: muffled thud with shimmer")
def air_sphere_hit():
    thud = s.lowpass(s.white(0.2), 500) * s.env_exp(0.2, 0.002, 0.05)
    shimmer = s.highpass(s.white(0.3), 5000) * s.env_exp(0.3, 0.005, 0.08) * 0.3
    return s.fade(s.mix((thud, 1.0, 0), (shimmer, 1.0, 0.01)))


@sound("air/sphere_pop", "Air", "Wind Sphere bursts or is dismissed")
def air_sphere_pop():
    pop = s.bandpass(s.white(0.08), 600, 3000) * s.env_exp(0.08, 0.001, 0.015)
    w = whoosh(0.4, 2400, 400, q=1.3, peak=0.1)
    return s.fade(s.mix((pop, 1.0, 0), (w, 0.6, 0.01)))


@sound("air/tempest_launch", "Air", "Sky Tempest launch: big upward whoosh")
def air_tempest_launch():
    w = whoosh(0.95, 200, 2600, q=1.2, peak=0.55)
    low = s.osc(0.5, 70, 120, "sine") * s.env_exp(0.5, 0.01, 0.15)
    return s.fade(s.mix((w, 1.0, 0), (low, 0.6, 0)))


@sound("air/tempest_slice", "Air", "Sky Tempest fires an air slice")
def air_tempest_slice():
    return s.fade(whoosh(0.24, 4200, 1100, q=3.2, peak=0.15))


@sound("air/light_step", "Air", "Light Step softens a landing: soft cushion of air")
def air_light_step():
    return s.fade(s.lowpass(s.white(0.3), 1200) * s.env_swell(0.3, 0.15, 1.5) * 0.8)


# =================================================================== fire and lightning (phase 5)

def flame_bed(dur, lo=120, hi=900, crackles=40.0):
    """Roaring fire: low rumbling noise plus scattered crackles (for loops and bursts)."""
    roar = s.lowpass(s.brown(dur), hi) * 0.8 + s.bandpass(s.pink(dur), lo, hi * 2.2) * 0.35
    crack = s.highpass(s.crackle(dur, crackles, 0.003), 1500) * 0.5
    return s.mix((roar, 1.0, 0), (crack, 1.0, 0))


def zap(dur, density=120.0):
    """Electric crackle: dense sharp clicks with a buzzing band."""
    clicks = s.highpass(s.crackle(dur, density, 0.0015), 2500)
    t = s.t_axis(dur)
    buzz = s.bandpass(s.white(dur), 1800, 6000) * (0.5 + 0.5 * np.sign(np.sin(2 * np.pi * 120 * t))) * 0.35
    return s.mix((clicks, 1.0, 0), (buzz, 1.0, 0))


@sound("fire/fireball", "Fire", "Fireball: a punchy whoomp of flame with crackles")
def fire_fireball():
    whoomp = s.lowpass(s.white(0.45), 900) * s.env_exp(0.45, 0.004, 0.09)
    w = whoosh(0.4, 500, 1800, q=1.2, peak=0.25) * 0.8
    crack = s.highpass(s.crackle(0.4, 50, 0.003), 1800) * s.env_exp(0.4, 0.01, 0.15) * 0.5
    return s.fade(s.mix((whoomp, 1.0, 0), (w, 0.6, 0.0), (crack, 1.0, 0.03)))


@sound("fire/impact", "Fire", "Fire hits: dull thump, burst of crackle and a hiss")
def fire_impact():
    thump = s.lowpass(s.white(0.25), 400) * s.env_exp(0.25, 0.002, 0.05)
    crack = s.highpass(s.crackle(0.5, 80, 0.003), 1500) * s.env_exp(0.5, 0.005, 0.12)
    hiss = s.highpass(s.white(0.5), 3500) * s.env_exp(0.5, 0.01, 0.15) * 0.25
    return s.fade(s.mix((thump, 1.0, 0), (crack, 0.7, 0.01), (hiss, 1.0, 0.02)))


@sound("fire/stream_start", "Fire", "Flame Stream ignition: rising whoosh into a roar")
def fire_stream_start():
    bed = flame_bed(0.7) * s.env_swell(0.7, 0.35, 1.4)
    w = whoosh(0.5, 300, 1400, q=1.2, peak=0.3)
    return s.fade(s.mix((bed, 1.0, 0), (w, 0.5, 0)))


@sound("fire/stream_loop", "Fire", "Flame Stream loop: steady roaring flamethrower (loops)")
def fire_stream_loop():
    dur = 2.0
    t = s.t_axis(dur)
    bed = flame_bed(dur, 150, 1100, 55) * (0.85 + 0.15 * np.sin(2 * np.pi * 3.0 * t))
    return s.loopable(s.normalize(bed), 0.25)


@sound("fire/stream_end", "Fire", "Flames die down: falling whoosh and sputter")
def fire_stream_end():
    w = whoosh(0.5, 1200, 250, q=1.2, peak=0.2)
    sputter = s.highpass(s.crackle(0.5, 25, 0.004), 1200) * s.env_exp(0.5, 0.01, 0.2) * 0.6
    return s.fade(s.mix((w, 1.0, 0), (sputter, 1.0, 0.05)))


@sound("fire/kick", "Fire", "Crescent Kick: heavy swoosh with a trailing arc of flame")
def fire_kick():
    w = whoosh(0.5, 2200, 400, q=1.6, peak=0.25)
    flame = flame_bed(0.5, 200, 1000, 60) * s.env_exp(0.5, 0.02, 0.18) * 0.7
    return s.fade(s.mix((w, 1.0, 0), (flame, 1.0, 0.03)))


@sound("fire/guard", "Fire", "Flame Guard: a sudden flare of flame")
def fire_guard():
    flare = flame_bed(0.55, 200, 1400, 70) * s.env_exp(0.55, 0.005, 0.2)
    w = whoosh(0.3, 400, 2400, q=1.4, peak=0.6) * 0.7
    return s.fade(s.mix((flare, 1.0, 0), (w, 0.7, 0)))


@sound("fire/guard_block", "Fire", "Flame Guard blocks: a fiery deflection burst")
def fire_guard_block():
    burst = s.bandpass(s.white(0.3), 300, 2500) * s.env_exp(0.3, 0.001, 0.05)
    crack = s.highpass(s.crackle(0.45, 120, 0.002), 2000) * s.env_exp(0.45, 0.005, 0.1)
    return s.fade(s.mix((burst, 1.0, 0), (crack, 0.8, 0.01)))


@sound("fire/bow_form", "Fire", "Fire Bow (decision 121): a flame catches in the hand and is pulled out into a bow, a rising roar with a hiss along the limbs")
def fire_bow_form():
    dur = 0.95
    catch = s.lowpass(s.brown(0.3), 260, order=4) * s.env_exp(0.3, 0.002, 0.08)
    roar = flame_bed(dur, 140, 1100, 70) * s.env_swell(dur, 0.55, 1.4)
    hiss = s.sweep_bandpass(s.white(dur), 900, 5200, q=2.6) * s.env_swell(dur, 0.6, 2.0) * 0.5
    snap = s.highpass(s.crackle(0.25, 160, 0.002), 1800) * s.env_exp(0.25, 0.002, 0.07)
    return s.fade(s.reverb(s.mix((catch, 0.9, 0), (roar, 0.8, 0.04), (hiss, 0.7, 0.12), (snap, 0.6, 0.72)), wet=0.18, tail=0.3))


@sound("fire/bow_draw", "Fire", "Fire Bow: the string of fire is drawn back, a tightening hiss that climbs and a low strain under it")
def fire_bow_draw():
    dur = 0.9
    t = s.t_axis(dur)
    hiss = s.sweep_bandpass(s.pink(dur), 500, 2600, q=3.0) * np.minimum(1.0, t / 0.4) * 0.8
    strain = s.lowpass(s.osc(dur, 70, 110, "saw"), 400) * np.minimum(1.0, t / 0.6) * 0.35
    crack = s.highpass(s.crackle(dur, 35, 0.002), 1800) * 0.35
    return s.fade(s.mix((hiss, 1.0, 0), (strain, 1.0, 0), (crack, 1.0, 0)), fout=0.15)


@sound("fire/bow_full", "Fire", "Fire Bow: full draw, the arrow's flame flares and hums at its highest")
def fire_bow_full():
    dur = 0.7
    flare = s.bandpass(s.white(dur), 700, 4200) * s.env_exp(dur, 0.005, 0.18) * 0.6
    hum = s.osc(dur, 220, 236, "tri") * s.env_exp(dur, 0.01, 0.35) * 0.25
    ring = bell(dur, 880, 0.25) * 0.18
    return s.fade(s.reverb(s.mix((flare, 1.0, 0), (hum, 1.0, 0), (ring, 1.0, 0)), wet=0.25, tail=0.3))


@sound("fire/bow_release", "Fire", "Fire Bow: the string snaps and the beam tears away (decision 122: heavier): a sharp crack, a deep body blow with a sub drop, a searing streak and a long booming roar")
def fire_bow_release():
    dur = 1.8
    snap = s.highpass(s.white(0.05), 2200) * s.env_exp(0.05, 0.0005, 0.01) * 1.3
    crack = s.bandpass(s.crackle(0.25, 400, 0.0015), 1500, 9000) * s.env_exp(0.25, 0.001, 0.04)
    body = s.lowpass(s.brown(0.7), 260, order=4) * s.env_exp(0.7, 0.001, 0.12) * 1.6
    sub = s.osc(1.1, 85, 32, "sine") * s.env_exp(1.1, 0.002, 0.35) * 1.2
    streak = s.sweep_bandpass(s.white(0.9), 6500, 450, q=2.0) * s.env_exp(0.9, 0.002, 0.28)
    roar = flame_bed(dur, 160, 2600, 160) * s.env_exp(dur, 0.006, 0.55) * 0.9
    mix = s.mix((snap, 1.0, 0), (crack, 0.8, 0), (body, 1.0, 0), (sub, 1.0, 0), (streak, 0.9, 0.004), (roar, 0.9, 0.01))
    # glued and pushed loud (a soft clip), in a big room
    mix = np.tanh(mix * 2.2) / np.tanh(2.2)
    return s.fade(s.reverb(mix, room=0.6, wet=0.3, tail=0.9))


@sound("fire/bow_hit", "Fire", "Fire Bow: the beam strikes a wall, a hissing splash of fire and a short crackle")
def fire_bow_hit():
    dur = 0.7
    hit = s.lowpass(s.brown(0.3), 300) * s.env_exp(0.3, 0.001, 0.06)
    splash = s.bandpass(s.white(dur), 900, 6000) * s.env_exp(dur, 0.002, 0.12) * 0.6
    crack = s.highpass(s.crackle(dur, 140, 0.002), 1500) * s.env_exp(dur, 0.01, 0.2) * 0.6
    return s.fade(s.mix((hit, 1.0, 0), (splash, 0.9, 0), (crack, 0.8, 0.02)))


@sound("fire/bow_reload", "Fire", "Fire Bow reload: fire gathers in the palm and is kneaded into an arrow, a swelling, crackling breath")
def fire_bow_reload():
    dur = 2.9
    t = s.t_axis(dur)
    bed = flame_bed(dur, 160, 1000, 55) * (0.25 + 0.75 * np.minimum(1.0, t / 2.4))
    breath = s.sweep_bandpass(s.pink(dur), 300, 1600, q=1.5) * s.env_swell(dur, 0.75, 1.3) * 0.5
    swirl = s.bandpass(s.white(dur), 1200, 4000) * (0.5 + 0.5 * np.sin(2 * np.pi * 1.6 * t)) * np.minimum(1.0, t / 2.0) * 0.18
    return s.fade(s.mix((bed, 0.8, 0), (breath, 1.0, 0), (swirl, 1.0, 0)), fin=0.08, fout=0.2)


@sound("fire/bow_nock", "Fire", "Fire Bow: the new arrow is set on the string, a bright flick of flame and a click")
def fire_bow_nock():
    dur = 0.35
    flick = s.sweep_bandpass(s.white(dur), 1200, 4000, q=2.0) * s.env_exp(dur, 0.003, 0.06) * 0.7
    click = s.highpass(s.crackle(0.08, 300, 0.001), 2500) * s.env_exp(0.08, 0.0005, 0.02)
    return s.fade(s.mix((flick, 1.0, 0), (click, 0.9, 0.02)))


@sound("fire/bow_off", "Fire", "Fire Bow put away: the bow scatters into sparks and gutters out")
def fire_bow_off():
    dur = 0.7
    puff = whoosh(0.5, 1800, 300, q=1.2, peak=0.15)
    sparks = s.highpass(s.crackle(dur, 90, 0.002), 2000) * s.env_exp(dur, 0.005, 0.2) * 0.6
    return s.fade(s.mix((puff, 1.0, 0), (sparks, 0.8, 0.03)))


@sound("fire/bow_fizzle", "Fire", "Fire Bow: too tired to loose the arrow, it sputters on the string")
def fire_bow_fizzle():
    dur = 0.5
    sputter = s.highpass(s.crackle(dur, 40, 0.004), 900) * s.env_exp(dur, 0.01, 0.15)
    hiss = s.bandpass(s.white(dur), 2000, 6000) * s.env_exp(dur, 0.005, 0.1) * 0.3
    return s.fade(s.mix((sputter, 1.0, 0), (hiss, 1.0, 0)))


@sound("fire/slam_gather", "Fire", "Fire Slam: flames swell into a ball overhead")
def fire_slam_gather():
    bed = flame_bed(0.9, 120, 900, 40) * s.env_swell(0.9, 0.85, 1.6)
    return s.fade(bed)


@sound("fire/slam_throw", "Fire", "Fire Slam: the fireball is hurled down")
def fire_slam_throw():
    return s.fade(whoosh(0.35, 1600, 250, q=1.3, peak=0.2))


@sound("fire/explosion", "Fire", "Fire Slam explosion: deep boom with a long crackling tail")
def fire_explosion():
    boom = s.osc(0.9, 70, 32, "sine") * s.env_exp(0.9, 0.003, 0.25)
    blast = s.lowpass(s.white(1.2), 1200) * s.env_exp(1.2, 0.004, 0.25)
    tail = flame_bed(1.6, 150, 900, 50) * s.env_exp(1.6, 0.05, 0.6) * 0.5
    return s.fade(s.mix((boom, 1.0, 0), (blast, 0.8, 0.0), (tail, 1.0, 0.05)))


@sound("fire/daggers_on", "Fire", "Fire Daggers ignite: two quick fwip-ignitions")
def fire_daggers_on():
    a = s.bandpass(s.white(0.2), 400, 3000) * s.env_exp(0.2, 0.002, 0.05)
    b = flame_bed(0.4, 300, 1500, 60) * s.env_exp(0.4, 0.01, 0.12) * 0.6
    return s.fade(s.mix((a, 1.0, 0), (a, 0.8, 0.09), (b, 1.0, 0.02)))


@sound("fire/daggers_loop", "Fire", "Fire Daggers loop: soft crackling hum (loops)")
def fire_daggers_loop():
    dur = 1.8
    bed = flame_bed(dur, 300, 1400, 30) * 0.6
    hum = s.osc(dur, 110, kind="sine") * 0.12
    return s.loopable(s.normalize(s.mix((bed, 1.0, 0), (hum, 1.0, 0))), 0.2)


@sound("fire/daggers_off", "Fire", "Fire Daggers go out: a snap and fizz")
def fire_daggers_off():
    snap = s.highpass(s.white(0.06), 2000) * s.env_exp(0.06, 0.0005, 0.01)
    fizz = s.highpass(s.white(0.5), 3000) * s.env_exp(0.5, 0.01, 0.15) * 0.4
    return s.fade(s.mix((snap, 1.0, 0), (fizz, 1.0, 0.02)))


@sound("fire/dagger_swing", "Fire", "Fire dagger swing: short flaming swish")
def fire_dagger_swing():
    w = whoosh(0.22, 3000, 900, q=2.4, peak=0.25)
    flame = s.highpass(s.crackle(0.22, 60, 0.002), 1500) * s.env_exp(0.22, 0.01, 0.06) * 0.5
    return s.fade(s.mix((w, 1.0, 0), (flame, 1.0, 0)))


@sound("fire/inferno_start", "Fire", "Inferno Blast erupts: huge ignition boom into a roar")
def fire_inferno_start():
    boom = s.lowpass(s.white(0.7), 700) * s.env_exp(0.7, 0.01, 0.2)
    bed = flame_bed(1.2, 100, 1000, 60) * s.env_swell(1.2, 0.3, 1.3)
    return s.fade(s.mix((boom, 1.0, 0), (bed, 0.9, 0.05)))


@sound("fire/inferno_loop", "Fire", "Inferno Blast loop: massive roaring fire (loops)")
def fire_inferno_loop():
    dur = 2.4
    t = s.t_axis(dur)
    bed = flame_bed(dur, 80, 900, 90) * (0.85 + 0.15 * np.sin(2 * np.pi * 1.7 * t))
    sub = s.lowpass(s.brown(dur), 160) * 0.6
    return s.loopable(s.normalize(s.mix((bed, 1.0, 0), (sub, 1.0, 0))), 0.3)


@sound("fire/projectile_loop", "Fire", "Fire in flight: fluttering flame (loops, follows the projectile)")
def fire_projectile_loop():
    dur = 1.2
    t = s.t_axis(dur)
    bed = flame_bed(dur, 250, 1600, 35) * (0.75 + 0.25 * np.sin(2 * np.pi * 9.0 * t))
    return s.loopable(s.normalize(bed), 0.15)


@sound("fire/ember_skin", "Fire", "Ember Skin: soft sizzle when fire or lava touches a firebender")
def fire_ember_skin():
    return s.fade(s.highpass(s.white(0.5), 2500) * s.env_swell(0.5, 0.2, 1.2) * 0.6)


@sound("lightning/charge", "Lightning", "Lightning gathers: rising electric whine with crackles")
def lightning_charge():
    whine = s.osc(1.0, 300, 1400, "saw") * s.env_swell(1.0, 0.9, 1.5) * 0.25
    crack = zap(1.0, 60) * s.env_swell(1.0, 0.8, 1.2)
    return s.fade(s.mix((s.lowpass(whine, 3000), 1.0, 0), (crack, 1.0, 0)))


@sound("lightning/charge_loop", "Lightning", "Lightning charging loop: buzzing crackle (loops)")
def lightning_charge_loop():
    return s.loopable(s.normalize(zap(1.5, 90)), 0.15)


@sound("lightning/strike", "Lightning", "Lightning strike: sharp crack with a ripping tail")
def lightning_strike():
    crack = s.white(0.05) * s.env_exp(0.05, 0.0002, 0.008)
    rip = zap(0.6, 260) * s.env_exp(0.6, 0.002, 0.12)
    low = s.lowpass(s.white(0.8), 300) * s.env_exp(0.8, 0.005, 0.3) * 0.6
    return s.fade(s.mix((crack, 1.0, 0), (rip, 0.9, 0.0), (low, 1.0, 0.01)))


@sound("lightning/fizzle", "Lightning", "Lightning fizzles: weak sputtering zap")
def lightning_fizzle():
    return s.fade(zap(0.35, 40) * s.env_exp(0.35, 0.005, 0.1) * 0.7)


@sound("lightning/redirect_ready", "Lightning", "Redirect ready: a short tense crackle")
def lightning_redirect_ready():
    return s.fade(zap(0.25, 70) * s.env_swell(0.25, 0.6, 1.5) * 0.6)


@sound("lightning/redirect", "Lightning", "Redirect: the bolt is swallowed and spat out again")
def lightning_redirect():
    swoop = s.sweep_bandpass(s.pink(0.6), 3000, 600, q=2.0) * s.env_swell(0.6, 0.4, 1.3)
    out = zap(0.4, 200) * s.env_exp(0.4, 0.002, 0.1)
    return s.fade(s.mix((swoop, 0.8, 0), (out, 1.0, 0.35)))


@sound("lightning/stunned", "Lightning", "Stunned: a nasty buzzing jolt")
def lightning_stunned():
    t = s.t_axis(0.8)
    buzz = s.osc(0.8, 90, kind="square") * 0.2 * (0.5 + 0.5 * np.sin(2 * np.pi * 14 * t))
    return s.fade(s.mix((s.lowpass(buzz, 2000), 1.0, 0), (zap(0.8, 80) * s.env_exp(0.8, 0.01, 0.3), 1.0, 0)))


# =================================================================== Earth

def rumble(dur, hi=180, lfo_hz=0.0, depth=0.0):
    """Deep ground rumble: low-passed brown noise, optionally throbbing."""
    r = s.lowpass(s.brown(dur), hi, order=4)
    if lfo_hz:
        t = s.t_axis(dur)
        r = r * (1 - depth + depth * (0.5 + 0.5 * np.sin(2 * np.pi * lfo_hz * t)))
    return r


def clatter(dur, density=40.0, lo=500, hi=3500, decay=0.012):
    """Pebbles and rock chips knocking together: band-passed clicks with a short ring."""
    return s.bandpass(s.crackle(dur, density, decay), lo, hi)


def grind(dur, lo=120, hi=900):
    """Stone scraping on stone: band-passed noise roughened by a fast irregular flutter."""
    t = s.t_axis(dur)
    rough = 0.55 + 0.45 * np.abs(np.sin(2 * np.pi * 23 * t) * np.sin(2 * np.pi * 37 * t + 1.3))
    return s.bandpass(s.pink(dur), lo, hi) * rough


def thud(dur, f0=90, f1=40, tau=0.12):
    """The body of a heavy impact: a falling low sine with a dull noise attack."""
    body = s.osc(dur, f0, f1, "sine") * s.env_exp(dur, 0.002, tau)
    hit = s.lowpass(s.white(dur), 900) * s.env_exp(dur, 0.001, tau * 0.3)
    return s.mix((body, 1.0, 0), (hit, 0.6, 0))


@sound("earth/stomp", "Earth", "Earthbending stomp: a heavy thud that shakes the ground")
def earth_stomp():
    return s.fade(s.mix((thud(0.6, 85, 35, 0.14), 1.0, 0), (rumble(0.6, 140) * s.env_exp(0.6, 0.01, 0.2), 0.5, 0.02),
                        (clatter(0.35, 30) * s.env_exp(0.35, 0.002, 0.1), 0.25, 0.01)))


@sound("earth/wall_rise", "Earth", "Stone Wall rises: grinding rumble that climbs, with falling grit")
def earth_wall_rise():
    g = s.sweep_bandpass(s.pink(0.9), 120, 520, q=1.2) * s.env_swell(0.9, 0.45, 1.5)
    r = rumble(0.9, 160) * s.env_swell(0.9, 0.3, 1.5)
    c = clatter(0.9, 25) * s.env_swell(0.9, 0.7, 2.0) * 0.5
    return s.fade(s.mix((thud(0.4, 70, 35), 0.7, 0), (g, 0.9, 0.02), (r, 0.8, 0), (c, 0.6, 0.1)))


@sound("earth/wall_crumble", "Earth", "Stone Wall crumbles: rocks tumbling down and settling")
def earth_wall_crumble():
    c = clatter(1.2, 55, 300, 3000, 0.02) * s.env_exp(1.2, 0.05, 0.45)
    r = rumble(1.2, 200) * s.env_exp(1.2, 0.02, 0.4)
    return s.fade(s.mix((c, 1.0, 0), (r, 0.6, 0), (thud(0.3, 70, 40, 0.08), 0.4, 0.05)))


@sound("earth/boulder_throw", "Earth", "Boulder Throw: a punch and the heavy whoosh of a rock flying off")
def earth_boulder_throw():
    w = whoosh(0.5, 900, 200, q=1.2, peak=0.15)
    return s.fade(s.mix((thud(0.3, 110, 60, 0.07), 0.8, 0), (w, 0.9, 0.02), (clatter(0.25, 20) * s.env_exp(0.25, 0.002, 0.06), 0.3, 0)))


@sound("earth/boulder_impact", "Earth", "A boulder hits: crunching smash and scattered debris")
def earth_boulder_impact():
    crunch = s.bandpass(s.white(0.4), 200, 2500) * s.env_exp(0.4, 0.001, 0.05)
    debris = clatter(0.9, 45, 400, 3200, 0.015) * s.env_exp(0.9, 0.02, 0.3)
    return s.fade(s.mix((thud(0.7, 80, 30, 0.16), 1.0, 0), (crunch, 0.8, 0), (debris, 0.7, 0.04)))


@sound("earth/boulder_fall", "Earth", "Sky Crash boulder falling: deep roaring rush of air and rock (loops)")
def earth_boulder_fall():
    rush = wind_bed(3.0, 120, 700, 0.6, depth=0.35)
    r = rumble(3.0, 120, 1.1, 0.4)
    return s.loopable(s.mix((rush, 0.9, 0), (r, 0.8, 0)), 0.3)


@sound("earth/pillar_start", "Earth", "Rising Pillar: a thump and stone grinding upward")
def earth_pillar_start():
    g = grind(0.8, 140, 700) * s.env_swell(0.8, 0.35, 1.4)
    return s.fade(s.mix((thud(0.5, 90, 40, 0.12), 0.9, 0), (g, 0.9, 0.03), (rumble(0.8, 150) * s.env_swell(0.8, 0.3, 1.4), 0.6, 0)))


@sound("earth/pillar_stop", "Earth", "Rising Pillar stops: a heavy stone clunk")
def earth_pillar_stop():
    clunk = s.osc(0.25, 160, 110, "tri") * s.env_exp(0.25, 0.001, 0.04)
    return s.fade(s.mix((thud(0.45, 75, 40, 0.1), 0.9, 0), (s.lowpass(clunk, 1500), 0.6, 0),
                        (clatter(0.3, 25) * s.env_exp(0.3, 0.005, 0.08), 0.35, 0.02)))


@sound("earth/armor_on", "Earth", "Stone Armor forms: rocks flying in and locking into place")
def earth_armor_on():
    gather = clatter(0.7, 35, 500, 3500, 0.01) * s.env_swell(0.7, 0.6, 2.0)
    locks = s.mix(*[(thud(0.15, 160, 90, 0.03), 0.5, 0.25 + k * 0.11) for k in range(4)])
    return s.fade(s.mix((gather, 0.8, 0), (locks, 1.0, 0), (grind(0.7, 200, 900) * s.env_swell(0.7, 0.5, 1.6), 0.4, 0)))


@sound("earth/armor_off", "Earth", "Stone Armor falls off: plates sliding and dropping")
def earth_armor_off():
    slide = grind(0.4, 200, 1000) * s.env_exp(0.4, 0.01, 0.12)
    drops = s.mix(*[(thud(0.2, 120, 70, 0.05), 0.5, 0.1 + k * 0.09) for k in range(4)])
    return s.fade(s.mix((slide, 0.7, 0), (drops, 1.0, 0), (clatter(0.7, 30) * s.env_exp(0.7, 0.05, 0.25), 0.5, 0.05)))


@sound("earth/armor_break", "Earth", "Stone Armor shatters: a sharp crack and a burst of rubble")
def earth_armor_break():
    crack = s.highpass(s.white(0.08), 1200) * s.env_exp(0.08, 0.0005, 0.012)
    rubble = clatter(0.9, 70, 400, 4000, 0.012) * s.env_exp(0.9, 0.005, 0.3)
    return s.fade(s.mix((crack, 1.0, 0), (thud(0.4, 100, 45, 0.08), 0.8, 0), (rubble, 0.9, 0.01)))


@sound("earth/fists_on", "Earth", "Stone Fists: rock gathers around both hands")
def earth_fists_on():
    g = clatter(0.5, 30, 600, 3500, 0.01) * s.env_swell(0.5, 0.6, 2.0)
    return s.fade(s.mix((g, 0.9, 0), (thud(0.2, 140, 80, 0.04), 0.6, 0.3), (thud(0.2, 130, 75, 0.04), 0.6, 0.38)))


@sound("earth/fists_off", "Earth", "Stone Fists crumble off the hands")
def earth_fists_off():
    return s.fade(s.mix((clatter(0.6, 40, 400, 3000, 0.015) * s.env_exp(0.6, 0.02, 0.2), 1.0, 0),
                        (thud(0.2, 110, 60, 0.05), 0.4, 0.05)))


@sound("earth/fists_block", "Earth", "Stone Fists raised to block: a stone clack")
def earth_fists_block():
    clack = s.bandpass(s.white(0.1), 600, 2600) * s.env_exp(0.1, 0.0005, 0.02)
    return s.fade(s.mix((clack, 0.9, 0), (thud(0.25, 150, 90, 0.05), 0.7, 0)))


@sound("earth/fists_blocked", "Earth", "A hit lands on stone gauntlets: a dull stony knock")
def earth_fists_blocked():
    knock = s.osc(0.2, 210, 150, "tri") * s.env_exp(0.2, 0.001, 0.035)
    return s.fade(s.mix((s.lowpass(knock, 1800), 0.8, 0), (thud(0.3, 120, 60, 0.06), 0.8, 0),
                        (clatter(0.25, 25) * s.env_exp(0.25, 0.002, 0.05), 0.3, 0)))


@sound("earth/fist_swing", "Earth", "Stone fist punch: short heavy swoosh")
def earth_fist_swing():
    return s.fade(whoosh(0.22, 1200, 300, q=1.3, peak=0.35))


@sound("earth/fist_hit", "Earth", "Stone fist connects: a crunching thud with chips flying")
def earth_fist_hit():
    crunch = s.bandpass(s.white(0.2), 300, 2800) * s.env_exp(0.2, 0.0005, 0.03)
    return s.fade(s.mix((thud(0.35, 110, 50, 0.08), 1.0, 0), (crunch, 0.7, 0), (clatter(0.3, 30) * s.env_exp(0.3, 0.003, 0.08), 0.4, 0.01)))


@sound("earth/fist_finisher", "Earth", "Stone fists combo finisher: a double crash")
def earth_fist_finisher():
    a = earth_fist_hit()
    b = thud(0.6, 80, 32, 0.15)
    return s.fade(s.mix((a, 0.8, 0), (a, 0.9, 0.07), (b, 1.0, 0.07)))


@sound("earth/dust_on", "Earth", "Dust Veil: a billowing burst of dust")
def earth_dust_on():
    puff = s.bandpass(s.pink(1.0), 250, 3500) * s.env_exp(1.0, 0.02, 0.35)
    sand = s.highpass(s.crackle(1.0, 120, 0.002), 2500) * s.env_exp(1.0, 0.03, 0.4) * 0.4
    return s.fade(s.mix((thud(0.4, 80, 40, 0.1), 0.6, 0), (puff, 1.0, 0.01), (sand, 1.0, 0.02)))


@sound("earth/dust_off", "Earth", "Dust Veil disperses: a long fading hiss of settling dust")
def earth_dust_off():
    hiss = s.sweep_bandpass(s.pink(1.0), 2500, 600, q=1.2) * s.env_exp(1.0, 0.05, 0.35)
    return s.fade(s.mix((hiss, 1.0, 0), (s.highpass(s.crackle(1.0, 60, 0.002), 3000) * s.env_exp(1.0, 0.05, 0.3), 0.3, 0)))


@sound("earth/dust_loop", "Earth", "Inside the dust cloud: soft swirling sand hiss (loops)")
def earth_dust_loop():
    swirl = wind_bed(3.0, 400, 2600, 0.35, depth=0.4)
    sand = s.highpass(s.crackle(3.0, 90, 0.002), 3000) * 0.25
    return s.loopable(s.mix((swirl, 0.8, 0), (sand, 1.0, 0)), 0.3)


@sound("earth/sky_call", "Earth", "Sky Crash called: a stomp and a deep rumble building from above")
def earth_sky_call():
    build = rumble(1.4, 110, 3.0, 0.3) * s.env_swell(1.4, 0.8, 1.2)
    rush = wind_bed(1.4, 150, 900, 0.8, depth=0.3) * s.env_swell(1.4, 0.85, 1.5)
    return s.fade(s.mix((thud(0.5, 90, 40, 0.12), 0.8, 0), (build, 0.9, 0), (rush, 0.5, 0.2)))


@sound("earth/sky_crash", "Earth", "Sky Crash lands: a huge crash, boom and rolling rubble")
def earth_sky_crash():
    boom = s.osc(1.2, 60, 25, "sine") * s.env_exp(1.2, 0.003, 0.35)
    blast = s.lowpass(s.white(1.0), 1500) * s.env_exp(1.0, 0.002, 0.18)
    rubble = clatter(2.0, 60, 300, 3500, 0.02) * s.env_exp(2.0, 0.05, 0.7)
    return s.fade(s.reverb(s.mix((boom, 1.0, 0), (blast, 0.9, 0), (rumble(2.0, 150) * s.env_exp(2.0, 0.02, 0.7), 0.8, 0.02),
                                 (rubble, 0.8, 0.08)), wet=0.15, tail=0.6))


@sound("earth/wave_start", "Earth", "Earth Wave starts: the ground heaves up with a surge")
def earth_wave_start():
    surge = grind(0.8, 100, 600) * s.env_swell(0.8, 0.4, 1.3)
    return s.fade(s.mix((thud(0.5, 85, 38, 0.12), 0.9, 0), (surge, 0.8, 0), (rumble(0.8, 170) * s.env_swell(0.8, 0.4, 1.3), 0.8, 0),
                        (clatter(0.8, 35) * s.env_swell(0.8, 0.5, 1.6), 0.4, 0)))


@sound("earth/wave_loop", "Earth", "Riding the Earth Wave: rolling rumble and churning rock (loops)")
def earth_wave_loop():
    roll = rumble(3.0, 180, 1.6, 0.45)
    churn = grind(3.0, 120, 700) * 0.5
    stones = clatter(3.0, 35, 500, 3000, 0.015) * 0.35
    return s.loopable(s.mix((roll, 1.0, 0), (churn, 0.7, 0), (stones, 1.0, 0)), 0.3)


@sound("earth/wave_hit", "Earth", "The Earth Wave bowls someone over: a rocky thump")
def earth_wave_hit():
    return s.fade(s.mix((thud(0.4, 95, 45, 0.09), 1.0, 0), (clatter(0.4, 40) * s.env_exp(0.4, 0.003, 0.12), 0.6, 0)))


@sound("earth/wave_end", "Earth", "Earth Wave settles: the rumble dies and rocks come to rest")
def earth_wave_end():
    r = rumble(1.0, 170) * s.env_exp(1.0, 0.01, 0.3)
    return s.fade(s.mix((r, 0.9, 0), (thud(0.4, 70, 35, 0.1), 0.6, 0.05), (clatter(1.0, 30) * s.env_exp(1.0, 0.05, 0.3), 0.5, 0.05)))


# =================================================================== Water and bloodbending

def splash(dur=0.5, lo=300, hi=4000, droplets=60.0):
    """A splash: a burst of broadband water noise with droplet clicks falling off after it."""
    burst = s.bandpass(s.white(dur), lo, hi) * s.env_exp(dur, 0.002, dur * 0.18)
    drops = s.highpass(s.crackle(dur, droplets, 0.006), 1200) * s.env_exp(dur, 0.01, dur * 0.45)
    body = s.lowpass(s.brown(dur), 400) * s.env_exp(dur, 0.002, dur * 0.12)
    return s.mix((burst, 0.8, 0), (drops, 0.5, 0.02), (body, 0.6, 0))


def bubbles(dur, rate=18.0, f_lo=300, f_hi=1100):
    """Gurgling: short rising sine chirps at random times (each bubble rings up in pitch as it pops)."""
    n = int(dur * s.SR)
    out = np.zeros(n)
    rng = np.random.default_rng(int(dur * 1000) + int(rate))
    t = 0.0
    while t < dur - 0.05:
        f = rng.uniform(f_lo, f_hi)
        d = rng.uniform(0.02, 0.06)
        chirp = s.osc(d, f, f * 1.8, "sine") * s.env_exp(d, 0.002, d * 0.4)
        i = int(t * s.SR)
        out[i:i + len(chirp)] += chirp[: max(0, n - i)] * rng.uniform(0.3, 1.0)
        t += rng.exponential(1.0 / rate)
    return out


def rush(dur, lo=200, hi=2500, lfo=0.7, depth=0.4):
    """Rushing water: pink noise with a slowly moving band (spouts, waves, streams)."""
    return wind_bed(dur, lo, hi, lfo, depth=depth)


def ice_crackle(dur, density=90.0):
    """Ice forming: dense sharp crackles with glassy pings."""
    cr = s.highpass(s.crackle(dur, density, 0.0025), 2000)
    pings = s.mix(*[(bell(0.25, f, 0.06), 0.25, k * dur / 7) for k, f in enumerate([2600, 3100, 2900, 3500, 2750, 3300, 3050])])
    return s.fit(s.mix((cr, 1.0, 0), (pings, 0.6, 0)), len(cr))


def glass(dur=0.6, f0=2400):
    """Ice shattering: a cluster of bright inharmonic bells over a noisy crack."""
    crack = s.highpass(s.white(0.08), 1500) * s.env_exp(0.08, 0.0005, 0.015)
    ring = s.mix(*[(bell(dur, f0 * r, 0.12), 0.35, k * 0.012) for k, r in enumerate((1.0, 1.37, 1.71, 2.13, 2.6))])
    return s.mix((crack, 1.0, 0), (ring, 0.8, 0.005), (s.highpass(s.crackle(dur, 70, 0.003), 2500) * s.env_exp(dur, 0.01, dur * 0.3), 0.6, 0))


def heartbeat(dur=1.0, bpm=60):
    """Two dull low thumps per beat (bloodbending)."""
    out = np.zeros(int(dur * s.SR))
    beat = 60.0 / bpm
    t = 0.0
    while t < dur - 0.25:
        for off, amp in ((0.0, 1.0), (0.18, 0.7)):
            th = s.osc(0.18, 70, 42, "sine") * s.env_exp(0.18, 0.004, 0.05)
            i = int((t + off) * s.SR)
            out[i:i + len(th)] += th[: max(0, len(out) - i)] * amp
        t += beat
    return out


@sound("water/draw", "Water", "Water pulled from its source: a gurgling stream rushing upwards")
def water_draw():
    st = s.sweep_bandpass(s.pink(0.7), 300, 1800, q=1.4) * s.env_swell(0.7, 0.5, 1.6)
    return s.fade(s.mix((st, 0.8, 0), (bubbles(0.7, 30), 0.5, 0)))


@sound("water/steam", "Water", "Water meets fire: a sharp hiss of steam")
def water_steam():
    h = s.highpass(s.white(0.8), 3000) * s.env_exp(0.8, 0.005, 0.25)
    return s.fade(s.mix((h, 1.0, 0), (s.highpass(s.crackle(0.5, 80, 0.002), 3000) * s.env_exp(0.5, 0.005, 0.12), 0.4, 0)))


@sound("water/shield_form", "Water", "Tide Shield forms: a swirling whoosh that settles into a splash")
def water_shield_form():
    return s.fade(s.mix((whoosh(0.4, 400, 1600, q=1.4, peak=0.7), 0.8, 0), (splash(0.5), 0.6, 0.3)))


@sound("water/shield_hit", "Water", "A hit on the Tide Shield: a heavy slap into water")
def water_shield_hit():
    return s.fade(s.mix((splash(0.45, 200, 3000, 40), 1.0, 0), (s.osc(0.2, 110, 60, "sine") * s.env_exp(0.2, 0.002, 0.05), 0.5, 0)))


@sound("water/shield_hiss", "Water", "Fire on the Tide Shield: a splash that boils off into steam")
def water_shield_hiss():
    return s.fade(s.mix((splash(0.4), 0.7, 0), (water_steam(), 0.8, 0.05)))


@sound("water/shield_burst", "Water", "Tide Shield worn out: it bursts and the water crashes down")
def water_shield_burst():
    return s.fade(s.mix((splash(0.9, 150, 4000, 90), 1.0, 0), (s.lowpass(s.brown(0.9), 300) * s.env_exp(0.9, 0.003, 0.2), 0.6, 0)))


@sound("water/shield_end", "Water", "Tide Shield let go: the water pours down to the ground")
def water_shield_end():
    pour = rush(0.8, 300, 2000, 1.4, 0.3) * s.env_exp(0.8, 0.01, 0.3)
    return s.fade(s.mix((pour, 0.8, 0), (splash(0.5), 0.5, 0.25)))


@sound("water/whip_on", "Water", "Water Whip drawn: water spirals up around the arm")
def water_whip_on():
    sw = s.sweep_bandpass(s.pink(0.6), 300, 2400, q=1.8) * s.env_swell(0.6, 0.6, 1.8)
    return s.fade(s.mix((sw, 0.8, 0), (bubbles(0.6, 26, 500, 1400), 0.4, 0.1)))


@sound("water/whip_crack", "Water", "Water Whip lash: a whip crack with a spray of water")
def water_whip_crack():
    crack = s.bandpass(s.white(0.05), 1500, 7000) * s.env_exp(0.05, 0.0003, 0.008)
    swish = whoosh(0.25, 2400, 600, q=1.6, peak=0.75)
    return s.fade(s.mix((swish, 0.5, 0), (crack, 1.0, 0.18), (splash(0.3, 800, 5000, 50), 0.4, 0.19)))


@sound("water/whip_hit", "Water", "The whip strikes someone: a wet slap")
def water_whip_hit():
    slap = s.bandpass(s.white(0.12), 400, 3500) * s.env_exp(0.12, 0.0005, 0.02)
    return s.fade(s.mix((slap, 1.0, 0), (splash(0.35), 0.6, 0.01), (s.osc(0.15, 140, 70, "sine") * s.env_exp(0.15, 0.002, 0.04), 0.5, 0)))


@sound("water/cannon_charge", "Water", "Water Cannon charging: water swirls in and is squeezed into a ball, the pressure rising")
def water_cannon_charge():
    dur = 1.8
    swirl = s.sweep_bandpass(s.pink(dur), 250, 2600, q=2.2) * s.env_swell(dur, 0.85, 1.4)
    hum = s.osc(dur, 70, 190, "sine") * s.env_swell(dur, 0.95, 2.0) * 0.5
    return s.fade(s.mix((swirl, 0.8, 0), (bubbles(dur, 34, 500, 1800), 0.45, 0.05), (hum, 0.6, 0)))


@sound("water/cannon_fire", "Water", "Water Cannon fires: a hard pressure burst into a roaring jet")
def water_cannon_fire():
    dur = 0.9
    burst = s.bandpass(s.white(dur), 200, 6000) * s.env_exp(dur, 0.001, 0.12)
    thump = s.osc(0.4, 120, 45, "sine") * s.env_exp(0.4, 0.001, 0.09)
    jet = rush(dur, 500, 5000, 3.0, 0.2) * s.env_exp(dur, 0.01, 0.5)
    return s.fade(s.mix((burst, 0.9, 0), (thump, 0.9, 0), (jet, 0.7, 0.03), (splash(0.5, 400, 5000, 70), 0.5, 0.05)))


@sound("water/cannon_hit", "Water", "The jet slams into someone: a heavy, wet impact")
def water_cannon_hit():
    slam = s.bandpass(s.white(0.25), 150, 4000) * s.env_exp(0.25, 0.0005, 0.04)
    body = s.osc(0.3, 95, 40, "sine") * s.env_exp(0.3, 0.001, 0.08)
    return s.fade(s.mix((slam, 1.0, 0), (body, 0.9, 0), (splash(0.45, 300, 4500, 80), 0.7, 0.01)))


@sound("water/tentacle_swing", "Water", "Full-moon tentacles swing: a heavy, wet whoosh")
def water_tentacle_swing():
    sw = whoosh(0.45, 1800, 300, q=1.3, peak=0.55)
    drip = s.highpass(s.crackle(0.45, 50, 0.004), 1500) * s.env_exp(0.45, 0.05, 0.2)
    return s.fade(s.mix((sw, 0.9, 0), (rush(0.45, 300, 2000, 2.0, 0.3) * s.env_swell(0.45, 0.5, 2.0), 0.5, 0), (drip, 0.3, 0.1)))


@sound("water/tentacle_slap", "Water", "A tentacle slaps down: a huge wet smack with a thud")
def water_tentacle_slap():
    smack = s.bandpass(s.white(0.2), 300, 6000) * s.env_exp(0.2, 0.0003, 0.025)
    thud = s.osc(0.35, 110, 45, "sine") * s.env_exp(0.35, 0.001, 0.09)
    return s.fade(s.mix((smack, 1.0, 0), (thud, 0.9, 0), (splash(0.6, 250, 5000, 90), 0.8, 0.01)))


@sound("water/tentacle_sweep", "Water", "The tentacles sweep a full circle: a long swirling rush ending in splashes")
def water_tentacle_sweep():
    dur = 0.9
    swirl = s.sweep_bandpass(s.pink(dur), 400, 2400, q=1.6) * s.env_swell(dur, 0.55, 1.6)
    return s.fade(s.mix((swirl, 0.9, 0), (splash(0.5, 300, 4500, 70), 0.7, 0.45), (splash(0.4, 400, 5000, 60), 0.5, 0.6)))


@sound("water/whip_off", "Water", "Water Whip let go: the water splashes to the ground")
def water_whip_off():
    return s.fade(splash(0.5, 200, 3500, 50))


@sound("water/freeze_cast", "Water", "Deep Freeze cast: an icy shimmer")
def water_freeze_cast():
    sh = s.mix(*[(bell(0.6, f, 0.25), 0.3, k * 0.04) for k, f in enumerate([1900, 2533, 3020, 3800])])
    return s.fade(s.mix((sh, 1.0, 0), (s.highpass(s.white(0.6), 5000) * s.env_swell(0.6, 0.3, 2.0), 0.15, 0)))


@sound("water/freeze", "Water", "Something freezes solid: crackling ice closing in, and a creak")
def water_freeze():
    creak = s.osc(0.9, 180, 120, "saw") * s.env_swell(0.9, 0.6, 1.5) * 0.15
    return s.fade(s.mix((ice_crackle(0.9, 120) * s.env_swell(0.9, 0.3, 1.2), 1.0, 0), (s.lowpass(creak, 900), 1.0, 0.1)))


@sound("water/ice_shatter", "Water", "Ice shatters: a glassy crash")
def water_ice_shatter():
    return s.fade(glass(0.9, 2200))


@sound("water/ice_melt", "Water", "Ice melts: trickling drips")
def water_ice_melt():
    drips = s.mix(*[(s.osc(0.06, f, f * 1.5, "sine") * s.env_exp(0.06, 0.002, 0.02), 0.4, k * 0.09) for k, f in enumerate([900, 1300, 1100, 1500, 1000, 1250])])
    return s.fade(s.mix((drips, 1.0, 0), (rush(0.6, 800, 2500, 2.0, 0.2) * s.env_exp(0.6, 0.02, 0.2), 0.2, 0)))


@sound("water/wave_charge", "Water", "Crashing Wave charging: water gathering and swirling around the bender")
def water_wave_charge():
    return s.fade(s.mix((rush(1.2, 150, 1200, 1.0, 0.4) * s.env_swell(1.2, 0.7, 1.4), 1.0, 0), (bubbles(1.2, 20, 300, 900), 0.3, 0)))


@sound("water/wave_push", "Water", "Crashing Wave released: the bender's heavy push")
def water_wave_push():
    return s.fade(whoosh(0.4, 1400, 250, q=1.2, peak=0.25))


@sound("water/wave_release", "Water", "The wave sets off: a surging roar")
def water_wave_release():
    roar = rush(1.0, 120, 1500, 0.8, 0.3) * s.env_exp(1.0, 0.05, 0.4)
    return s.fade(s.mix((roar, 1.0, 0), (splash(0.6, 150, 3000, 60), 0.6, 0)))


@sound("water/wave_crash", "Water", "The wave smashes against a wall: a crashing boom and spray")
def water_wave_crash():
    boom = s.osc(0.7, 75, 35, "sine") * s.env_exp(0.7, 0.003, 0.18)
    return s.fade(s.mix((boom, 0.8, 0), (splash(1.2, 120, 5000, 120), 1.0, 0), (rush(1.2, 400, 3000, 1.5, 0.3) * s.env_exp(1.2, 0.05, 0.45), 0.5, 0.1)))


@sound("water/wave_full", "Water", "Crashing Wave (Full Moon) fully charged: a shimmering surge")
def water_wave_full():
    shimmer = s.mix(*[(bell(1.0, f, 0.4), 0.3, k * 0.05) for k, f in enumerate([523, 784, 1046, 1568])])
    return s.fade(s.reverb(s.mix((shimmer, 0.8, 0), (rush(1.0, 300, 2000, 2.0, 0.2) * s.env_swell(1.0, 0.3, 1.5), 0.6, 0)), wet=0.25, tail=0.6))


@sound("water/spout_start", "Water", "Water Spout rises: a geyser surging up")
def water_spout_start():
    geyser = s.sweep_bandpass(s.pink(1.0), 200, 2500, q=1.1) * s.env_swell(1.0, 0.5, 1.2)
    return s.fade(s.mix((geyser, 1.0, 0), (splash(0.5), 0.5, 0)))


@sound("water/spout_end", "Water", "Water Spout collapses back into the water")
def water_spout_end():
    return s.fade(s.mix((splash(0.9, 120, 3500, 80), 1.0, 0), (s.lowpass(s.brown(0.6), 250) * s.env_exp(0.6, 0.01, 0.2), 0.5, 0.1)))


@sound("water/icefall_rise", "Water", "Icefall: water rising high into the air")
def water_icefall_rise():
    return s.fade(s.mix((s.sweep_bandpass(s.pink(0.9), 250, 2200, q=1.5) * s.env_swell(0.9, 0.6, 1.5), 1.0, 0), (bubbles(0.9, 24), 0.4, 0)))


@sound("water/icefall_freeze", "Water", "Icefall: the hanging water freezes and cracks into spikes")
def water_icefall_freeze():
    return s.fade(s.mix((ice_crackle(0.6, 140), 1.0, 0), (glass(0.5, 3000), 0.5, 0.3)))


@sound("water/icefall_smash", "Water", "An Icefall spike smashes into the ground")
def water_icefall_smash():
    thud = s.osc(0.5, 90, 40, "sine") * s.env_exp(0.5, 0.002, 0.12)
    return s.fade(s.mix((thud, 1.0, 0), (glass(0.8, 1800), 0.8, 0)))


@sound("water/barrage_form", "Water", "Frost Barrage: water freezing into a ring of spikes")
def water_barrage_form():
    tink = s.mix(*[(bell(0.4, f, 0.1), 0.35, k * 0.06) for k, f in enumerate([2400, 2850, 3200, 2650, 3600, 3000, 3400])])
    return s.fade(s.mix((ice_crackle(0.6, 70), 0.6, 0), (tink, 0.8, 0.05)))


@sound("water/spike_fire", "Water", "An ice spike shot: a sharp icy whistle")
def water_spike_fire():
    whistle = s.osc(0.25, 3200, 1400, "sine") * s.env_exp(0.25, 0.005, 0.08)
    return s.fade(s.mix((whoosh(0.25, 3000, 900, q=2.0, peak=0.2), 0.7, 0), (whistle, 0.3, 0)))


@sound("water/spike_hit", "Water", "An ice spike hits: a thunk and a small shatter")
def water_spike_hit():
    thunk = s.osc(0.15, 180, 100, "tri") * s.env_exp(0.15, 0.001, 0.03)
    return s.fade(s.mix((s.lowpass(thunk, 2000), 0.8, 0), (glass(0.4, 3000), 0.5, 0.01)))


@sound("water/spike_drop", "Water", "Leftover ice spikes fall to the ground")
def water_spike_drop():
    tinks = s.mix(*[(glass(0.25, 2600 + k * 300), 0.4, k * 0.07) for k in range(4)])
    return s.fade(tinks)


@sound("water/spout_loop", "Water", "Water Spout: rushing, swirling water (loops)")
def water_spout_loop():
    return s.loopable(s.mix((rush(3.0, 200, 2200, 0.9, 0.35), 1.0, 0), (bubbles(3.0, 14, 300, 1000), 0.25, 0)), 0.3)


@sound("water/wave_loop", "Water", "A rolling wave: surf roar (loops)")
def water_wave_loop():
    return s.loopable(s.mix((rush(3.0, 100, 1600, 0.5, 0.45), 1.0, 0), (s.highpass(s.crackle(3.0, 40, 0.004), 1500), 0.25, 0)), 0.3)


@sound("water/shield_loop", "Water", "Tide Shield held: gently churning water (loops)")
def water_shield_loop():
    return s.loopable(s.mix((rush(3.0, 300, 1400, 0.6, 0.3), 0.7, 0), (bubbles(3.0, 10, 300, 900), 0.3, 0)), 0.3)


@sound("water/whip_loop", "Water", "Water Whip held: soft sloshing (loops)")
def water_whip_loop():
    return s.loopable(s.mix((rush(3.0, 400, 1600, 1.2, 0.5), 0.5, 0), (bubbles(3.0, 8, 400, 1000), 0.3, 0)), 0.3)


@sound("water/barrage_loop", "Water", "Frost Barrage held: a cold crystalline hum (loops)")
def water_barrage_loop():
    t = s.t_axis(3.0)
    hum = (np.sin(2 * np.pi * 880 * t) * 0.15 + np.sin(2 * np.pi * 1320 * t) * 0.1) * (0.6 + 0.4 * np.sin(2 * np.pi * 0.7 * t))
    return s.loopable(s.mix((hum, 0.6, 0), (s.highpass(s.crackle(3.0, 6, 0.004), 3000), 0.4, 0)), 0.3)


@sound("water/gather_loop", "Water", "Crashing Wave charging: water swirling round (loops)")
def water_gather_loop():
    return s.loopable(rush(3.0, 150, 1300, 1.0, 0.5), 0.3)


@sound("water/blob_loop", "Water", "Icefall's water hanging in the air: sloshing and bubbling (loops)")
def water_blob_loop():
    return s.loopable(s.mix((rush(3.0, 300, 1200, 1.5, 0.5), 0.5, 0), (bubbles(3.0, 16, 250, 900), 0.6, 0)), 0.3)


@sound("blood/seize", "Bloodbending", "Puppet Master takes hold: a deep heartbeat and a creak of joints")
def blood_seize():
    creak = s.lowpass(s.osc(0.6, 160, 90, "saw") * s.env_swell(0.6, 0.5, 1.5), 700) * 0.4
    return s.fade(s.mix((heartbeat(0.9, 80), 1.0, 0), (creak, 0.7, 0.2), (s.lowpass(s.brown(0.9), 200) * s.env_swell(0.9, 0.5, 1.2), 0.4, 0)))


@sound("blood/release", "Bloodbending", "Puppet Master lets go: a long fading exhale")
def blood_release():
    exhale = s.bandpass(s.pink(1.0), 300, 1500) * s.env_exp(1.0, 0.05, 0.35)
    return s.fade(s.mix((exhale, 0.7, 0), (heartbeat(1.0, 50) * s.env_exp(1.0, 0.0, 0.4), 0.6, 0)))


@sound("blood/disarm", "Bloodbending", "Disarm: a sharp twist and crack")
def blood_disarm():
    crack = s.bandpass(s.white(0.06), 800, 4000) * s.env_exp(0.06, 0.0005, 0.01)
    thump = s.osc(0.25, 90, 50, "sine") * s.env_exp(0.25, 0.002, 0.06)
    return s.fade(s.mix((thump, 0.8, 0), (crack, 1.0, 0.03)))


@sound("blood/loop", "Bloodbending", "Puppet Master held: a slow heartbeat over a low drone (loops)")
def blood_loop():
    t = s.t_axis(3.0)
    drone = s.lowpass(np.sin(2 * np.pi * 55 * t) * 0.3 + s.brown(3.0) * 0.5, 300)
    return s.loopable(s.mix((heartbeat(3.0, 60), 1.0, 0), (drone, 0.4, 0)), 0.2)


# =================================================================== items

def slosh(dur, density=9.0):
    """Water moving in a bag: soft low bubbles with a wet band of noise."""
    n = int(dur * s.SR)
    out = np.zeros(n)
    rng = np.random.default_rng(int(dur * 1000) + int(density))
    for _ in range(int(dur * density)):
        start = int(rng.uniform(0, max(1, n - 3000)))
        f = rng.uniform(180, 420)
        d = rng.uniform(0.03, 0.08)
        b = s.osc(d, f, f * 1.6, "sine") * s.env_exp(d, 0.003, d * 0.4)
        out[start:start + len(b)] += b[: n - start] * rng.uniform(0.3, 0.8)
    wet = s.bandpass(s.white(dur), 300, 1500) * s.env_swell(dur, 0.4, 1.4) * 0.25
    return out + wet


@sound("item/waterskin_fill", "Items", "Waterskin refilled: water gurgling into a leather bag")
def item_waterskin_fill():
    return s.fade(s.lowpass(s.mix((slosh(0.9, 16), 1.0, 0)), 2500))


@sound("item/waterskin_draw", "Items", "Waterskin uncorked: a soft pop and a slosh")
def item_waterskin_draw():
    pop = s.osc(0.06, 900, 400, "sine") * s.env_exp(0.06, 0.001, 0.015)
    return s.fade(s.mix((pop, 0.8, 0), (s.lowpass(slosh(0.45, 10), 2200), 0.8, 0.04)))


@sound("item/waterskin_empty", "Items", "Waterskin empties: a last gurgle and a hollow flap")
def item_waterskin_empty():
    flap = s.lowpass(s.white(0.08), 900) * s.env_exp(0.08, 0.002, 0.02)
    return s.fade(s.mix((s.lowpass(slosh(0.4, 7), 1800), 0.7, 0), (flap, 0.6, 0.35)))


@sound("item/staff_equip", "Items", "Wind staff taken in hand: a light wooden swish")
def item_staff_equip():
    knock = s.bandpass(s.white(0.05), 600, 2000) * s.env_exp(0.05, 0.001, 0.012)
    return s.fade(s.mix((whoosh(0.3, 500, 2500, q=2.0, peak=0.4), 0.6, 0), (knock, 0.5, 0.0)))


@sound("item/staff_glide_start", "Items", "Glider snaps open: a cloth snap and a rising rush of wind")
def item_staff_glide_start():
    snap = s.bandpass(s.white(0.07), 800, 4000) * s.env_exp(0.07, 0.0008, 0.015)
    return s.fade(s.mix((snap, 1.0, 0), (snap, 0.6, 0.05), (whoosh(0.8, 300, 2800, q=1.8, peak=0.3), 0.7, 0.03)))


@sound("item/staff_glide_loop", "Items", "Gliding: steady wind over the glider cloth (loops)")
def item_staff_glide_loop():
    dur = 3.0
    bed = wind_bed(dur, 250, 2400, 0.5, depth=0.35)
    flutter = s.bandpass(s.white(dur), 900, 1600) * (0.5 + 0.5 * np.sin(2 * np.pi * 6 * s.t_axis(dur))) * 0.08
    return s.loopable(s.mix((bed, 1.0, 0), (flutter, 1.0, 0)), 0.3)


@sound("item/staff_boost", "Items", "Wind staff boost: a strong gust thrown behind")
def item_staff_boost():
    thump = s.lowpass(s.brown(0.3), 300) * s.env_exp(0.3, 0.002, 0.08)
    return s.fade(s.mix((whoosh(0.6, 2500, 300, q=1.6, peak=0.15), 1.0, 0), (thump, 0.6, 0)))


@sound("item/glider_charge", "Items", "Glider charged boost (decision 121): the meter fills, air gathering under the wings in a rising, tightening rush")
def item_glider_charge():
    dur = 1.6
    t = s.t_axis(dur)
    rush = s.sweep_bandpass(s.pink(dur), 250, 2600, q=2.2) * np.minimum(1.0, t / 1.3)
    whistle = s.osc(dur, 420, 1100, "sine") * np.minimum(1.0, t / 1.5) * 0.08
    return s.fade(s.mix((rush, 0.9, 0), (whistle, 1.0, 0)), fin=0.05, fout=0.08)


@sound("item/glider_charged_boost", "Items", "Glider charged boost (decision 121): a huge blast of air throws the glider forward, a boom and a long roaring wake")
def item_glider_charged_boost():
    dur = 1.8
    boom = s.lowpass(s.brown(0.7), 160, order=4) * s.env_exp(0.7, 0.002, 0.16)
    blast = whoosh(0.9, 4200, 260, q=1.4, peak=0.08)
    roar = s.bandpass(s.pink(dur), 180, 1400) * s.env_exp(dur, 0.01, 0.55) * 0.6
    snap = s.highpass(s.white(0.05), 2000) * s.env_exp(0.05, 0.0005, 0.01)
    return s.fade(s.reverb(s.mix((snap, 0.8, 0), (boom, 1.0, 0), (blast, 1.0, 0.01), (roar, 0.8, 0.05)), wet=0.3, tail=0.8))


@sound("water/tsunami_call", "Water", "Ocean's Wrath (decision 121): the sea draws back with a long hollow suck and a deep rising swell")
def water_tsunami_call():
    dur = 3.0
    t = s.t_axis(dur)
    suck = s.sweep_bandpass(s.pink(dur), 1800, 160, q=1.4) * s.env_swell(dur, 0.55, 1.4)
    swell = s.lowpass(s.brown(dur), 140, order=4) * np.minimum(1.0, t / 2.6)
    gurgle = s.bandpass(s.crackle(dur, 30, 0.01), 300, 1200) * 0.3
    return s.fade(s.reverb(s.mix((suck, 0.8, 0), (swell, 1.0, 0), (gurgle, 0.6, 0.2)), wet=0.35, tail=0.8), fin=0.1)


@sound("water/tsunami_catch", "Water", "Ocean's Wrath (decision 121): dragged into the wave, a crash and then everything muffled")
def water_tsunami_catch():
    dur = 1.2
    crash = s.bandpass(s.white(0.3), 500, 6000) * s.env_exp(0.3, 0.002, 0.06)
    plunge = s.lowpass(s.brown(dur), 500) * s.env_exp(dur, 0.005, 0.35)
    bubbles = s.bandpass(s.crackle(dur, 70, 0.006), 300, 1500) * s.env_exp(dur, 0.05, 0.4) * 0.6
    return s.fade(s.mix((crash, 0.7, 0), (plunge, 1.0, 0.03), (bubbles, 0.8, 0.08)))


@sound("water/tsunami_slam", "Water", "Ocean's Wrath (decision 121): a wall of water slams into a cliff, a deep boom and a long crashing spray")
def water_tsunami_slam():
    dur = 2.4
    boom = s.lowpass(s.brown(1.0), 120, order=4) * s.env_exp(1.0, 0.003, 0.25)
    crash = s.bandpass(s.white(dur), 400, 7000) * s.env_exp(dur, 0.01, 0.5) * 0.7
    rain = s.highpass(s.crackle(dur, 260, 0.003), 1500) * s.env_swell(dur, 0.35, 1.2) * 0.4
    return s.fade(s.reverb(s.mix((boom, 1.0, 0), (crash, 0.8, 0.02), (rain, 0.8, 0.3)), wet=0.4, tail=0.9))


@sound("water/tsunami_underwater", "Water", "Inside the tsunami (decision 121, loop): a muffled, heaving roar, turbulent bubbles and knocks, like being underwater in a storm")
def water_tsunami_underwater():
    dur = 4.0
    t = s.t_axis(dur)
    roar = s.lowpass(s.brown(dur), 220, order=4) * (0.75 + 0.25 * np.sin(2 * np.pi * 0.5 * t))
    churn = s.lowpass(s.bandpass(s.pink(dur), 120, 900), 700) * (0.6 + 0.4 * np.sin(2 * np.pi * 0.75 * t + 1.0)) * 0.6
    bubbles = s.lowpass(s.bandpass(s.crackle(dur, 90, 0.008), 200, 1400), 1200) * 0.7
    knocks = s.lowpass(s.crackle(dur, 3, 0.03), 260) * 1.4
    return s.loopable(s.normalize(s.mix((roar, 1.0, 0), (churn, 1.0, 0), (bubbles, 1.0, 0), (knocks, 1.0, 0))), 0.4)


@sound("water/debris_hit", "Water", "Ocean's Wrath (decision 121): a log or a body hits you underwater, a dull, heavy thud")
def water_debris_hit():
    dur = 0.5
    thud = s.lowpass(s.brown(dur), 200, order=4) * s.env_exp(dur, 0.001, 0.08)
    knock = s.lowpass(s.osc(0.2, 140, 70, "sine"), 400) * s.env_exp(0.2, 0.001, 0.04)
    return s.fade(s.mix((thud, 1.0, 0), (knock, 0.8, 0)))


@sound("water/tree_torn", "Water", "Ocean's Wrath (decision 122): a whole tree torn out by the wave, trunk creaking and splitting, roots ripping")
def water_tree_torn():
    dur = 1.8
    # a long groan of wood bending, then a splitting crack and the roots tearing out of the soil
    creak = s.bandpass(s.osc(dur, 160, 95, "saw"), 120, 900) * s.env_swell(dur, 0.35, 1.4) * 0.5
    crack = s.bandpass(s.crackle(dur, 420, 0.006), 600, 5000) * s.env_exp(dur, 0.002, 0.18)
    crack = np.roll(crack, int(0.35 * s.SR))
    rip = s.lowpass(s.brown(dur), 500, order=4) * s.env_exp(dur, 0.02, 0.6)
    rip = np.roll(rip, int(0.4 * s.SR))
    thump = s.osc(dur, 75, 38, "sine") * s.env_exp(dur, 0.002, 0.25)
    thump = np.roll(thump, int(0.38 * s.SR))
    return s.fade(s.reverb(s.mix((creak, 1.0, 0), (crack, 1.0, 0), (rip, 0.8, 0), (thump, 0.8, 0)), wet=0.25, tail=0.7))


@sound("npc/boss_breath", "NPC", "Iroh's Dragon's Breath (decision 121): a long drawn breath, then a roaring sweep of fire")
def npc_boss_breath():
    dur = 3.2
    breath = whoosh(0.8, 300, 1400, q=1.3, peak=0.9) * 0.7
    roar = flame_bed(2.4, 120, 1300, 90) * s.env_swell(2.4, 0.2, 1.2)
    return s.fade(s.reverb(s.mix((breath, 1.0, 0), (roar, 1.0, 0.75)), wet=0.25, tail=0.5))[: int(dur * s.SR)]


@sound("npc/boss_ring", "NPC", "Iroh's Ring of Fire (decision 121): a stamp, then fire bursting outwards all round")
def npc_boss_ring():
    stamp = s.lowpass(s.brown(0.4), 200, order=4) * s.env_exp(0.4, 0.001, 0.08)
    burst = flame_bed(1.2, 200, 1800, 120) * s.env_exp(1.2, 0.005, 0.3)
    sweep = whoosh(0.9, 600, 2600, q=1.8, peak=0.1) * 0.6
    return s.fade(s.reverb(s.mix((stamp, 1.0, 0), (burst, 0.9, 0.35), (sweep, 0.8, 0.35)), wet=0.3, tail=0.5))


@sound("npc/boss_grab", "NPC", "Hama's Blood Slam (decision 121): a heartbeat swelling under a strained, rising whine")
def npc_boss_grab():
    dur = 1.4
    beat = lambda: s.lowpass(s.osc(0.3, 60, 40, "sine"), 200) * s.env_exp(0.3, 0.003, 0.08)
    whine = s.osc(dur, 220, 520, "saw") * s.env_swell(dur, 0.9, 1.6) * 0.08
    return s.fade(s.mix((beat(), 1.0, 0), (beat(), 1.0, 0.45), (beat(), 1.1, 0.85), (s.lowpass(whine, 1800), 1.0, 0)))


@sound("npc/boss_slam", "NPC", "Hama's Blood Slam lands (decision 121): a body hitting the ground hard")
def npc_boss_slam():
    thud = s.lowpass(s.brown(0.6), 160, order=4) * s.env_exp(0.6, 0.001, 0.12)
    crack = s.highpass(s.crackle(0.3, 160, 0.002), 1500) * s.env_exp(0.3, 0.002, 0.05)
    return s.fade(s.reverb(s.mix((thud, 1.0, 0), (crack, 0.7, 0)), wet=0.2, tail=0.3))


@sound("npc/boss_frost", "NPC", "Hama's Ice Field (decision 121): frost creaking and crackling across the ground")
def npc_boss_frost():
    dur = 1.2
    creak = s.bandpass(s.crackle(dur, 60, 0.004), 1500, 6000) * s.env_swell(dur, 0.8, 1.4)
    hiss = s.bandpass(s.white(dur), 4000, 9000) * s.env_swell(dur, 0.85, 1.6) * 0.3
    return s.fade(s.mix((creak, 1.0, 0), (hiss, 1.0, 0)))


@sound("npc/boss_whirlpool", "NPC", "Hama's Whirlpool (decision 121): water churning round and round, sucking inwards")
def npc_boss_whirlpool():
    dur = 3.5
    t = s.t_axis(dur)
    churn = s.bandpass(s.pink(dur), 200, 1500) * (0.6 + 0.4 * np.sin(2 * np.pi * 1.2 * t)) * s.env_swell(dur, 0.3, 1.0)
    suck = s.sweep_bandpass(s.pink(dur), 1200, 250, q=1.4) * 0.5
    return s.fade(s.reverb(s.mix((churn, 1.0, 0), (suck, 1.0, 0)), wet=0.3, tail=0.5), fin=0.1)


@sound("air/staff_slash", "Air", "Wind staff slash: a fast, wide cut of air")
def air_staff_slash():
    cut = whoosh(0.4, 600, 5000, q=2.6, peak=0.55)
    hiss = s.highpass(s.white(0.25), 4000) * s.env_exp(0.25, 0.01, 0.07) * 0.3
    return s.fade(s.mix((cut, 1.0, 0), (hiss, 1.0, 0.12)))


@sound("item/scroll_open", "Items", "A scroll unrolled: dry paper rustle")
def item_scroll_open():
    rustle = s.bandpass(s.white(0.5), 1500, 6500) * s.env_swell(0.5, 0.3, 1.5)
    crackle = s.crackle(0.5, 40, 0.003) * 0.3
    return s.fade(s.mix((rustle, 0.6, 0), (s.highpass(crackle, 2000), 0.6, 0)))


@sound("item/scroll_learn", "Items", "A technique learned: a warm rising chime with a breath")
def item_scroll_learn():
    notes = [392.0, 523.25, 659.25, 783.99, 1046.5]
    parts = [(bell(1.4, f, 0.5), 0.45, k * 0.08) for k, f in enumerate(notes)]
    breath = whoosh(1.0, 300, 2000, q=1.2, peak=0.5)
    return s.fade(s.reverb(s.mix(*parts, (breath, 0.35, 0.0)), wet=0.35, tail=0.9))


@sound("item/scroll_fail", "Items", "The scroll refuses: a dull low tone and paper rustle")
def item_scroll_fail():
    tone = s.osc(0.4, 220, 150, "tri") * s.env_exp(0.4, 0.005, 0.15)
    rustle = s.bandpass(s.white(0.3), 1500, 5000) * s.env_exp(0.3, 0.01, 0.1)
    return s.fade(s.mix((s.lowpass(tone, 1500), 0.7, 0), (rustle, 0.4, 0.05)))


# =================================================================== hostile benders

@sound("npc/notice", "NPC", "A hostile bender notices a player: a short, sharp 'hah!' and a swish of the stance")
def npc_notice():
    dur = 0.45
    # a voiced burst: a saw at a low pitch through two vowel bands ("ah"), with a quick rise and fall
    voice = s.osc(dur, 150, 120, "saw")
    voice = s.bandpass(voice, 500, 1100) * 0.7 + s.bandpass(voice, 1100, 2600) * 0.35
    breath = s.bandpass(s.white(dur), 900, 4000) * 0.25
    body = (voice + breath) * s.env_exp(dur, 0.012, 0.12)
    swish = whoosh(0.35, 600, 3500, q=2.2, peak=0.4)
    return s.fade(s.reverb(s.mix((body, 1.0, 0.0), (swish, 0.5, 0.05)), wet=0.15, tail=0.3))


# =================================================================== avatar

def pad(dur, freqs, lo=300, hi=2600):
    """A soft, voice-like chord: three detuned saws per note through a vowel band, so it sounds sung, not played."""
    out = np.zeros(int(dur * s.SR))
    for f in freqs:
        for det in (0.996, 1.0, 1.005):
            out += s.osc(dur, f * det, kind="saw") / len(freqs)
    return s.bandpass(out, lo, hi)


@sound("avatar/state_start", "Avatar", "Avatar State begins: rising rush, a deep boom and a swelling sung chord")
def avatar_state_start():
    dur = 2.6
    rush = whoosh(1.0, 150, 4500, q=2.0, peak=0.95)
    boom = s.osc(1.6, 75, 32, "sine") * s.env_exp(1.6, 0.004, 0.45)
    thud = s.lowpass(s.brown(0.5), 260) * s.env_exp(0.5, 0.002, 0.12)
    chord = pad(1.7, [110.0, 164.81, 220.0, 277.18, 329.63]) * s.env_swell(1.7, 0.25, 1.3)
    shimmer = s.highpass(s.white(1.6), 6000) * s.env_swell(1.6, 0.2, 2.0) * 0.25
    return s.fade(s.reverb(s.mix((rush, 0.6, 0.0), (boom, 1.0, 0.9), (thud, 0.8, 0.9), (chord, 0.55, 0.85),
                                 (shimmer, 0.6, 0.9)), wet=0.35, tail=1.0), fout=0.3)[: int(dur * s.SR)]


@sound("avatar/state_ignite", "Avatar", "Avatar State entrance (decision 121): the build-up before the burst, a deep drone, two heartbeats and air rushing in")
def avatar_state_ignite():
    dur = 1.5
    drone = s.lowpass(s.osc(dur, 48, 96, "saw"), 500) * s.env_swell(dur, 0.95, 1.5) * 0.6
    beat = lambda: s.lowpass(s.osc(0.35, 70, 40, "sine"), 300) * s.env_exp(0.35, 0.003, 0.09)
    rush = s.sweep_bandpass(s.pink(dur), 200, 4200, q=1.6) * s.env_swell(dur, 0.96, 1.8)
    chord = pad(dur, [110.0, 164.81, 220.0, 329.63]) * s.env_swell(dur, 0.9, 2.2) * 0.7
    return s.fade(s.reverb(s.mix((drone, 0.9, 0), (beat(), 1.0, 0.05), (beat(), 1.0, 0.6), (rush, 0.7, 0),
                                 (chord, 0.4, 0.2)), wet=0.3, tail=0.3), fin=0.02, fout=0.05)[: int(dur * s.SR)]


@sound("avatar/state_end", "Avatar", "Avatar State fades: the chord sinks away with a long breath")
def avatar_state_end():
    chord = pad(1.6, [220.0, 277.18, 329.63]) * s.env_exp(1.6, 0.02, 0.5)
    sink = s.lowpass(s.osc(1.6, 330, 110, "tri"), 1200) * s.env_exp(1.6, 0.01, 0.4)
    breath = whoosh(1.2, 3000, 300, q=1.5, peak=0.25)
    return s.fade(s.reverb(s.mix((chord, 0.6, 0.0), (sink, 0.35, 0.05), (breath, 0.45, 0.0)), wet=0.35, tail=0.8))


@sound("avatar/state_loop", "Avatar", "Avatar State held (client loop on the avatar): a low hum with a faint sung chord")
def avatar_state_loop():
    dur = 4.0
    t = s.t_axis(dur)
    hum = np.sin(2 * np.pi * 55 * t) * 0.5 + np.sin(2 * np.pi * 110 * t) * 0.3
    hum *= 0.8 + 0.2 * np.sin(2 * np.pi * 0.5 * t)  # two slow swells per loop, so it loops cleanly
    chord = pad(dur, [220.0, 329.63, 440.0], 400, 2000) * (0.6 + 0.4 * np.sin(2 * np.pi * 0.25 * t))
    air = s.bandpass(s.pink(dur), 2000, 7000) * 0.08
    return s.loopable(s.mix((s.lowpass(hum, 400), 0.8, 0), (chord, 0.25, 0), (air, 1.0, 0)), 0.3)


# =================================================================== spirit world, meditation, dialogue

def soft_bell(dur, f, decay=0.9):
    """A glassy temple bell: few partials, slow decay."""
    return bell(dur, f, decay, partials=((1.0, 1.0), (2.01, 0.35), (3.0, 0.12), (4.2, 0.05)))


@sound("spirit/ambience", "Spirit World", "Spirit World ambience (biome loop): a hushed choir-like pad, slow wind and faint shimmer")
def spirit_ambience():
    dur = 8.0
    t = s.t_axis(dur)
    chord = pad(dur, [146.83, 220.0, 293.66, 369.99], 250, 1800)
    chord *= 0.55 + 0.45 * np.sin(2 * np.pi * t / dur) ** 2  # one slow breath per loop
    wind = s.bandpass(s.pink(dur), 300, 1600) * (0.6 + 0.4 * np.sin(2 * np.pi * 2 * t / dur + 1.0))
    shimmer = s.bandpass(s.white(dur), 5000, 9000) * (0.5 + 0.5 * np.sin(2 * np.pi * 4 * t / dur)) * 0.25
    return s.loopable(s.reverb(s.mix((chord, 0.35, 0), (wind, 0.18, 0), (shimmer, 0.12, 0)), wet=0.4, tail=0.5), 0.6)


@sound("spirit/chime", "Spirit World", "A far-off chime now and then in the Spirit World (biome addition)")
def spirit_chime():
    notes = [880.0, 1174.66, 1318.51]
    out = s.mix(*[(soft_bell(2.2, f), 0.5, i * 0.18) for i, f in enumerate(notes)])
    return s.fade(s.reverb(out, wet=0.5, tail=1.2), fout=0.4)


@sound("spirit/meditate_start", "Meditation", "Sitting down to meditate: a long breath in and a low singing bowl")
def spirit_meditate_start():
    breath = whoosh(1.2, 400, 1400, q=1.2, peak=0.25)
    bowl = soft_bell(2.4, 196.0, 1.4)
    return s.fade(s.reverb(s.mix((breath, 0.35, 0), (bowl, 0.5, 0.35)), wet=0.35, tail=0.8), fout=0.4)


@sound("spirit/meditate_end", "Meditation", "Standing up from meditation: a soft breath out")
def spirit_meditate_end():
    return s.fade(whoosh(0.7, 1200, 350, q=1.2, peak=0.3), fout=0.2)


@sound("spirit/veil_calls", "Spirit World", "The mini-game opens: the veil calls, a rising shimmer over a low hum")
def spirit_veil_calls():
    rise = s.osc(1.6, 220, 660, "sine") * s.env_swell(1.6, 0.7, 1.5)
    shimmer = s.bandpass(s.white(1.6), 3000, 8000) * s.env_swell(1.6, 0.8, 2.0) * 0.4
    hum = s.osc(1.6, 110, 110, "sine") * s.env_swell(1.6, 0.5, 1.2)
    return s.fade(s.reverb(s.mix((rise, 0.35, 0), (shimmer, 0.4, 0), (hum, 0.4, 0)), wet=0.4, tail=0.8), fout=0.3)


@sound("spirit/minigame_tick", "Meditation", "Mini-game: the moonbeam turns at an end of the bar (soft tick)")
def spirit_minigame_tick():
    return s.fade(s.osc(0.06, 1500, 1300, "tri") * s.env_exp(0.06, 0.001, 0.015) * 0.6)


@sound("spirit/minigame_hit", "Meditation", "Mini-game: a hit in the glow (a clear bell, higher each time in code)")
def spirit_minigame_hit():
    return s.fade(s.reverb(soft_bell(1.0, 659.25, 0.6), wet=0.3, tail=0.5), fout=0.2)


@sound("spirit/minigame_success", "Meditation", "Mini-game won: three bells and a swelling chord, the veil opens")
def spirit_minigame_success():
    bells = s.mix(*[(soft_bell(1.6, f, 0.8), 0.5, i * 0.12) for i, f in enumerate([659.25, 783.99, 987.77])])
    chord = pad(1.8, [329.63, 493.88, 659.25]) * s.env_swell(1.8, 0.5, 1.5)
    return s.fade(s.reverb(s.mix((bells, 0.6, 0), (chord, 0.35, 0.2)), wet=0.4, tail=1.0), fout=0.4)


@sound("spirit/minigame_fail", "Meditation", "Mini-game missed: a dull, falling tone and a sigh")
def spirit_minigame_fail():
    fall = s.osc(0.7, 330, 140, "tri") * s.env_exp(0.7, 0.005, 0.25)
    sour = s.osc(0.7, 349, 150, "sine") * s.env_exp(0.7, 0.005, 0.25)
    sigh = whoosh(0.6, 900, 300, q=1.0, peak=0.4)
    return s.fade(s.mix((fall, 0.5, 0), (sour, 0.3, 0), (sigh, 0.25, 0.1)), fout=0.2)


@sound("spirit/cross", "Spirit World", "Crossing the veil (heard by everyone near): a deep rush and a bright chime")
def spirit_cross():
    rush = whoosh(1.4, 120, 3000, q=1.6, peak=0.55)
    chime = soft_bell(2.0, 1046.5, 0.9)
    low = s.osc(1.4, 70, 45, "sine") * s.env_exp(1.4, 0.01, 0.5)
    return s.fade(s.reverb(s.mix((rush, 0.6, 0), (chime, 0.35, 0.5), (low, 0.6, 0.4)), wet=0.4, tail=1.0), fout=0.4)


@sound("spirit/arrive", "Spirit World", "Arriving on the spirit island (or caught after falling): a soft landing chime")
def spirit_arrive():
    out = s.mix((soft_bell(1.8, 783.99, 0.9), 0.4, 0), (soft_bell(1.8, 1174.66, 0.9), 0.3, 0.1), (whoosh(0.6, 2000, 500, q=1.0, peak=0.3), 0.25, 0))
    return s.fade(s.reverb(out, wet=0.4, tail=0.8), fout=0.3)


@sound("spirit/veil_in", "Spirit World", "Screen veil when entering (UI): a bright swell")
def spirit_veil_in():
    sw = s.bandpass(s.white(1.4), 2000, 9000) * s.env_swell(1.4, 0.3, 1.5)
    tone = pad(1.4, [523.25, 783.99]) * s.env_swell(1.4, 0.3, 1.5)
    return s.fade(s.reverb(s.mix((sw, 0.3, 0), (tone, 0.25, 0)), wet=0.4, tail=0.6), fout=0.3)


@sound("spirit/veil_out", "Spirit World", "Screen veil when leaving (UI): a falling swell")
def spirit_veil_out():
    sw = s.bandpass(s.white(1.4), 800, 5000) * s.env_swell(1.4, 0.3, 1.5)
    tone = pad(1.4, [392.0, 261.63]) * s.env_swell(1.4, 0.3, 1.5)
    return s.fade(s.reverb(s.mix((sw, 0.3, 0), (tone, 0.25, 0)), wet=0.4, tail=0.6), fout=0.3)


@sound("spirit/scroll_appears", "Meditation", "The firebending scroll appears in the Fire Temple: a burst of flame and a gong")
def spirit_scroll_appears():
    flame = s.lowpass(flame_bed(1.0, 150, 2500, 60.0), 4000) * s.env_swell(1.0, 0.25, 2.0)
    gong = bell(2.6, 98.0, 1.5, partials=((1.0, 1.0), (1.48, 0.5), (2.1, 0.35), (2.9, 0.2), (4.1, 0.1)))
    return s.fade(s.reverb(s.mix((flame, 0.5, 0), (gong, 0.6, 0.15)), wet=0.35, tail=1.0), fout=0.5)


@sound("spirit/moon_learned", "Meditation", "The moon blessing is learned at the oasis: silvery shimmer and a rising chord")
def spirit_moon_learned():
    chord = pad(2.4, [293.66, 440.0, 587.33, 739.99]) * s.env_swell(2.4, 0.4, 1.4)
    shimmer = s.bandpass(s.white(2.4), 6000, 11000) * s.env_swell(2.4, 0.5, 1.6) * 0.3
    bells = s.mix(*[(soft_bell(1.6, f, 0.8), 0.3, 0.3 + i * 0.2) for i, f in enumerate([1174.66, 1479.98, 1760.0])])
    return s.fade(s.reverb(s.mix((chord, 0.4, 0), (shimmer, 0.4, 0), (bells, 0.5, 0)), wet=0.45, tail=1.2), fout=0.5)


@sound("spirit/trade", "Spirit World", "The trade with Tui and La: a deep pulse like a heartbeat, a dark choir and a tide rushing in")
def spirit_trade():
    beats = s.mix(*[(s.osc(0.35, 70, 40, "sine") * s.env_exp(0.35, 0.003, 0.09), 0.9, t0) for t0 in (0.0, 0.28, 0.9, 1.18)])
    choir = pad(2.6, [110.0, 130.81, 164.81, 207.65], 200, 1500) * s.env_swell(2.6, 0.55, 1.4)
    tide = whoosh(2.0, 200, 1800, q=1.3, peak=0.6)
    return s.fade(s.reverb(s.mix((beats, 0.7, 0), (choir, 0.4, 0.3), (tide, 0.35, 0.5)), wet=0.4, tail=1.0), fout=0.5)


@sound("dialogue/open", "Spirit World dialogue", "Spirit dialogue opens: a soft rising two-note chime")
def dialogue_open():
    return s.fade(s.reverb(s.mix((soft_bell(0.9, 587.33, 0.5), 0.4, 0), (soft_bell(0.9, 880.0, 0.5), 0.35, 0.09)), wet=0.3, tail=0.5))


@sound("dialogue/close", "Spirit World dialogue", "Spirit dialogue closes: the two notes falling")
def dialogue_close():
    return s.fade(s.reverb(s.mix((soft_bell(0.8, 880.0, 0.4), 0.35, 0), (soft_bell(0.8, 587.33, 0.4), 0.35, 0.08)), wet=0.3, tail=0.4))


@sound("dialogue/hover", "Spirit World dialogue", "Mouse over a dialogue option: a tiny glassy tick")
def dialogue_hover():
    return s.fade(s.osc(0.05, 2400, 2300, "sine") * s.env_exp(0.05, 0.001, 0.012) * 0.6)


@sound("dialogue/choose", "Spirit World dialogue", "A dialogue option picked: a clear single bell")
def dialogue_choose():
    return s.fade(s.reverb(soft_bell(0.8, 783.99, 0.4), wet=0.25, tail=0.4))


@sound("dialogue/next", "Spirit World dialogue", "Next line of dialogue: a soft page-like puff")
def dialogue_next():
    return s.fade(whoosh(0.18, 2500, 1200, q=1.0, peak=0.3) * 0.6)


# =================================================================== Hama, Iroh, the Water Tribe (requests round 2)

def voiced(dur, f0, f1, bands=((450, 1000, 0.7), (1100, 2500, 0.35)), breath=0.25, attack=0.02, tau=0.18, vibrato=0.0):
    """A wordless voice: a saw through vowel bands with some breath."""
    t = s.t_axis(dur)
    voice = s.osc(dur, f0, f1, "saw")
    if vibrato:
        voice = voice * (1.0 + vibrato * np.sin(2 * np.pi * 7.0 * t))
    out = np.zeros_like(voice)
    for lo, hi, amp in bands:
        out += s.bandpass(voice, lo, hi) * amp
    out += s.bandpass(s.white(dur), 800, 3800) * breath
    return out * s.env_exp(dur, attack, tau)


@sound("npc/hama_voice", "NPC", "Hama speaks: a dry, creaky murmur of an old woman, falling at the end")
def npc_hama_voice():
    a = voiced(0.32, 235, 215, bands=((550, 1100, 0.6), (1300, 2900, 0.4)), breath=0.35, tau=0.14, vibrato=0.08)
    b = voiced(0.42, 225, 170, bands=((500, 1000, 0.6), (1200, 2700, 0.35)), breath=0.4, tau=0.2, vibrato=0.1)
    return s.fade(s.reverb(s.mix((a, 0.9, 0.0), (b, 1.0, 0.3)), wet=0.18, tail=0.35))


@sound("npc/iroh_voice", "NPC", "Iroh speaks: a warm, low, amused 'hm-hm'")
def npc_iroh_voice():
    hum = ((250, 600, 0.9), (700, 1400, 0.25))
    a = voiced(0.22, 112, 118, bands=hum, breath=0.08, tau=0.12)
    b = voiced(0.34, 120, 98, bands=hum, breath=0.08, tau=0.18)
    return s.fade(s.reverb(s.mix((a, 1.0, 0.0), (b, 1.0, 0.24)), wet=0.15, tail=0.3))


@sound("npc/tribe_voice", "NPC", "A Water Tribe bender speaks: a short, friendly call")
def npc_tribe_voice():
    a = voiced(0.36, 165, 190, bands=((500, 1150, 0.7), (1200, 2600, 0.35)), breath=0.15, tau=0.16)
    return s.fade(s.reverb(a, wet=0.2, tail=0.4))


@sound("npc/tea_pour", "NPC", "Tea poured into a cup: a thin stream with bubbles, then a soft clink of the cup")
def npc_tea_pour():
    dur = 1.3
    stream = s.sweep_bandpass(s.pink(dur), 900, 1600, q=2.5) * s.env_swell(dur, 0.35, 1.5) * 0.6
    bubbles = np.zeros(int(dur * s.SR))
    rng = np.random.default_rng(7)
    for _ in range(26):
        at = int(rng.uniform(0.05, 1.05) * s.SR)
        b = s.osc(0.04, rng.uniform(500, 1100), rng.uniform(900, 1600), "sine") * s.env_exp(0.04, 0.002, 0.012)
        bubbles[at:at + len(b)] += b[:max(0, len(bubbles) - at)] * 0.35
    clink = bell(0.5, 2350, 0.12) * 0.35
    return s.fade(s.reverb(s.mix((stream, 1.0, 0.0), (bubbles, 1.0, 0.0), (clink, 1.0, 1.1)), wet=0.12, tail=0.3))


@sound("npc/scroll_gift", "NPC", "Iroh hands over a scroll: paper rustle and a warm low chime")
def npc_scroll_gift():
    rustle = s.bandpass(s.white(0.45), 1500, 6000) * s.env_swell(0.45, 0.3, 2.0) * 0.5
    chime = soft_bell(1.6, 392.0, 0.8) * 0.7 + soft_bell(1.6, 587.33, 0.7) * 0.4
    return s.fade(s.reverb(s.mix((rustle, 1.0, 0.0), (chime, 1.0, 0.25)), wet=0.25, tail=0.6))


@sound("block/chest_locked", "Blocks", "A locked chest tried: wood knocks and an iron padlock rattles")
def block_chest_locked():
    knock = s.lowpass(s.white(0.08), 600) * s.env_exp(0.08, 0.001, 0.02)
    out = [(knock, 1.0, 0.0)]
    for k, (at, f) in enumerate(((0.03, 1850), (0.11, 2400), (0.17, 2050), (0.26, 2600))):
        out.append((bell(0.25, f, 0.05, partials=((1.0, 1.0), (2.7, 0.4), (5.1, 0.2))), 0.4 - k * 0.05, at))
    return s.fade(s.reverb(s.mix(*out), wet=0.1, tail=0.2))


@sound("block/chest_unlock", "Blocks", "A key turns with two clicks, the padlock clunks open and drops, the lid creaks")
def block_chest_unlock():
    click1 = s.highpass(s.white(0.03), 2500) * s.env_exp(0.03, 0.0005, 0.006)
    click2 = s.highpass(s.white(0.03), 2200) * s.env_exp(0.03, 0.0005, 0.006)
    clunk = s.lowpass(s.white(0.3), 900) * s.env_exp(0.3, 0.001, 0.04) + bell(0.3, 900, 0.06) * 0.3
    drop = bell(0.4, 1600, 0.08, partials=((1.0, 1.0), (2.6, 0.4))) * 0.4
    creak = s.bandpass(s.osc(0.55, 230, 160, "saw"), 300, 1400) * s.env_swell(0.55, 0.4, 1.5) * 0.35
    return s.fade(s.reverb(s.mix((click1, 0.8, 0.0), (click2, 0.8, 0.12), (clunk, 1.0, 0.28), (drop, 1.0, 0.45), (creak, 1.0, 0.6)),
                           wet=0.12, tail=0.3))


@sound("block/sun_shimmer", "Blocks", "Noon light in the Fire Temple: a soft, warm shimmer of high bells")
def block_sun_shimmer():
    dur = 2.2
    parts = []
    for k, f in enumerate((1318.5, 1567.98, 1975.5, 2349.3, 2637.0)):
        parts.append((soft_bell(dur - 0.15 * k, f, 0.9) * 0.25, 1.0, 0.12 * k))
    pad = s.lowpass(s.pink(dur), 2500) * s.env_swell(dur, 0.4, 1.5) * 0.08
    parts.append((pad, 1.0, 0.0))
    return s.fade(s.reverb(s.mix(*parts), wet=0.35, tail=0.8))


# =================================================================== beam clashes (decision 115)

@sound("clash/start", "Combat", "Two beams slam into each other: a deep boom and a burst of crackling energy")
def clash_start():
    dur = 1.6
    boom = s.lowpass(s.brown(dur), 160, order=4) * s.env_exp(dur, 0.002, 0.45)
    hit = s.osc(0.8, 90, 30, "sine") * s.env_exp(0.8, 0.001, 0.2)
    crack = s.highpass(s.crackle(dur, 140, 0.003), 1500) * s.env_exp(dur, 0.005, 0.5)
    roar = wind_bed(dur, 200, 3000, 6.0, 0.4) * s.env_swell(dur, 0.25, 1.2)
    return s.fade(s.reverb(s.mix((boom, 1.0, 0), (hit, 1.0, 0), (crack, 0.5, 0.02), (roar, 0.6, 0.05)), wet=0.25, tail=0.6))


@sound("clash/loop", "Combat", "A beam clash grinding on: two roaring forces pushing against each other")
def clash_loop():
    dur = 1.2
    roar = wind_bed(dur, 120, 2600, 4.0, 0.5)
    grind = s.bandpass(s.osc(dur, 55, 62, "saw"), 60, 900) * 0.4
    crack = s.highpass(s.crackle(dur, 70, 0.003), 2000) * 0.5
    return s.loopable(s.mix((roar, 0.8, 0), (grind, 0.6, 0), (crack, 0.4, 0)))


@sound("clash/end", "Combat", "A beam clash is won: the winning beam blasts through in a huge explosion")
def clash_end():
    dur = 2.2
    blast = s.lowpass(s.white(dur), 2500) * s.env_exp(dur, 0.001, 0.25)
    boom = s.lowpass(s.brown(dur), 130, order=4) * s.env_exp(dur, 0.002, 0.8)
    sub = s.osc(1.2, 70, 25, "sine") * s.env_exp(1.2, 0.001, 0.35)
    debris = s.highpass(s.crackle(dur, 60, 0.004), 900) * s.env_exp(dur, 0.05, 0.7)
    return s.fade(s.reverb(s.mix((blast, 0.9, 0), (boom, 1.0, 0), (sub, 1.0, 0), (debris, 0.5, 0.1)), wet=0.3, tail=0.9))


@sound("impact/quake_rumble", "Impacts", "An aftershock: a long, deep rumble of the ground heaving")
def impact_quake_rumble():
    dur = 2.6
    rumble = s.lowpass(s.brown(dur), 90, order=4) * s.env_swell(dur, 0.25, 1.4)
    grind = s.lowpass(s.crackle(dur, 40, 0.006), 600) * s.env_swell(dur, 0.35, 1.2) * 0.5
    sub = s.osc(dur, 42, 34, "sine") * s.env_swell(dur, 0.3, 1.3) * 0.7
    return s.fade(s.reverb(s.mix((rumble, 1.0, 0), (grind, 0.7, 0.1), (sub, 0.9, 0)), wet=0.25, tail=0.8))


@sound("impact/air_heavy", "Impacts", "A heavy air hit: a concussive whump with a burst of wind")
def impact_air_heavy():
    dur = 0.9
    whump = s.lowpass(s.brown(dur), 220, order=4) * s.env_exp(dur, 0.001, 0.12)
    burst = s.highpass(s.white(dur), 900) * s.env_exp(dur, 0.001, 0.05) * 0.5
    tail = wind_bed(dur, 400, 3000, 5.0, 0.4) * s.env_exp(dur, 0.02, 0.3) * 0.5
    return s.fade(s.reverb(s.mix((whump, 1.0, 0), (burst, 0.8, 0), (tail, 0.6, 0.03)), wet=0.2, tail=0.4))


@sound("impact/fire_heavy", "Impacts", "A heavy fire hit: a deep whoomp, a flash of crackle and a short roar")
def impact_fire_heavy():
    dur = 1.0
    whoomp = s.lowpass(s.brown(dur), 180, order=4) * s.env_exp(dur, 0.002, 0.18)
    crackle = s.highpass(s.crackle(dur, 120, 0.003), 1200) * s.env_exp(dur, 0.002, 0.25) * 0.6
    roar = s.bandpass(s.white(dur), 300, 2500) * s.env_exp(dur, 0.01, 0.2) * 0.4
    return s.fade(s.reverb(s.mix((whoomp, 1.0, 0), (crackle, 0.7, 0.01), (roar, 0.6, 0)), wet=0.2, tail=0.5))


@sound("impact/water_heavy", "Impacts", "A heavy water hit: a deep slap and a crashing splash")
def impact_water_heavy():
    dur = 1.0
    slap = s.lowpass(s.brown(dur), 260, order=3) * s.env_exp(dur, 0.001, 0.1)
    splash = s.bandpass(s.white(dur), 500, 5000) * s.env_exp(dur, 0.003, 0.22) * 0.7
    drops = s.highpass(s.crackle(dur, 60, 0.004), 2500) * s.env_exp(dur, 0.05, 0.3) * 0.35
    return s.fade(s.reverb(s.mix((slap, 1.0, 0), (splash, 0.8, 0.005), (drops, 0.5, 0.05)), wet=0.25, tail=0.5))


@sound("impact/earth_heavy", "Impacts", "A heavy earth hit: a deep crunching thud and falling grit")
def impact_earth_heavy():
    dur = 1.1
    thud = s.osc(0.7, 75, 35, "sine") * s.env_exp(0.7, 0.001, 0.18)
    crunch = s.lowpass(s.brown(dur), 400, order=3) * s.env_exp(dur, 0.001, 0.12)
    grit = s.highpass(s.crackle(dur, 90, 0.004), 1500) * s.env_exp(dur, 0.03, 0.35) * 0.5
    return s.fade(s.reverb(s.mix((thud, 1.0, 0), (crunch, 0.9, 0), (grit, 0.6, 0.04)), wet=0.2, tail=0.5))


@sound("impact/lightning_heavy", "Impacts", "A heavy lightning hit: a sharp crack over a rolling boom")
def impact_lightning_heavy():
    dur = 1.4
    crack = s.highpass(s.white(dur), 2000) * s.env_exp(dur, 0.0005, 0.03)
    boom = s.lowpass(s.brown(dur), 150, order=4) * s.env_exp(dur, 0.005, 0.45)
    sizzle = s.highpass(s.crackle(dur, 200, 0.002), 3000) * s.env_exp(dur, 0.01, 0.25) * 0.4
    return s.fade(s.reverb(s.mix((crack, 1.0, 0), (boom, 1.0, 0.02), (sizzle, 0.5, 0)), wet=0.3, tail=0.8))


@sound("raid/horn", "World", "A Fire Nation war horn: a low brassy blast that swells and falls, with a drum underneath")
def raid_horn():
    dur = 3.4
    vib = 1 + 0.01 * np.sin(np.linspace(0, dur * 2 * np.pi * 5, int(dur * s.SR)))
    horn = s.lowpass(s.osc(dur, 98, 98, "saw") * vib[: len(s.osc(dur, 98, 98, "saw"))], 900) * s.env_adsr(dur, 0.35, 0.4, 0.8, 1.2)
    fifth = s.lowpass(s.osc(dur, 147, 146, "saw"), 1000) * s.env_adsr(dur, 0.5, 0.4, 0.5, 1.2) * 0.4
    drum = s.mix(*[(s.lowpass(s.brown(0.5), 120) * s.env_exp(0.5, 0.002, 0.12), 0.9, t) for t in (0.0, 0.8, 1.6, 2.2)])
    return s.fade(s.reverb(s.mix((horn, 0.9, 0), (fifth, 0.6, 0.1), (drum, 0.8, 0)), wet=0.35, tail=1.5))


@sound("sanctuary/door_open", "World", "The sanctuary's great wooden doors grind open: a deep creak over a stone rumble")
def sanctuary_door_open():
    dur = 2.6
    rumble = s.lowpass(s.brown(dur), 120, order=4) * s.env_swell(dur, 0.4, 1.4)
    creak = s.bandpass(s.osc(dur, 70, 52, "saw"), 120, 900) * s.env_swell(dur, 0.3, 1.0) * 0.6
    groan = s.bandpass(s.osc(dur, 140, 115, "saw"), 200, 1400) * s.env_swell(dur, 0.6, 2.0) * 0.35
    thud = s.osc(0.6, 60, 35, "sine") * s.env_exp(0.6, 0.002, 0.18)
    return s.fade(s.reverb(s.mix((rumble, 1.0, 0), (creak, 0.8, 0.05), (groan, 0.6, 0.3), (thud, 0.9, 2.0)), wet=0.35, tail=1.0))


@sound("sanctuary/door_close", "World", "The sanctuary doors swing shut and boom closed")
def sanctuary_door_close():
    dur = 2.4
    creak = s.bandpass(s.osc(1.6, 60, 48, "saw"), 110, 800) * s.env_swell(1.6, 0.5, 1.2) * 0.5
    boom = s.lowpass(s.brown(1.4), 140, order=4) * s.env_exp(1.4, 0.002, 0.4)
    hit = s.osc(0.9, 55, 30, "sine") * s.env_exp(0.9, 0.001, 0.25)
    return s.fade(s.reverb(s.mix((creak, 0.8, 0), (boom, 1.0, 1.0), (hit, 1.0, 1.0)), wet=0.4, tail=1.2))


@sound("sanctuary/awaken", "World", "The air Avatars wake: a rising chord of wind and a deep hum through the stone")
def sanctuary_awaken():
    dur = 3.2
    hum = s.mix((s.osc(dur, 110, 110, "sine"), 0.5, 0), (s.osc(dur, 165, 165, "sine"), 0.35, 0), (s.osc(dur, 220, 222, "sine"), 0.25, 0))
    hum = hum * s.env_swell(dur, 0.7, 1.5)
    wind = wind_bed(dur, 300, 4000, 3.0, 0.5) * s.env_swell(dur, 0.6, 1.2)
    return s.fade(s.reverb(s.mix((hum, 0.8, 0), (wind, 0.9, 0.2)), wet=0.45, tail=1.4))


@sound("sanctuary/blackout", "World", "Everything goes dark: a soft rushing fall into silence")
def sanctuary_blackout():
    dur = 2.8
    fall = s.lowpass(s.white(dur), 1800) * s.env_exp(dur, 0.01, 0.5) * 0.6
    sub = s.osc(dur, 80, 30, "sine") * s.env_exp(dur, 0.02, 0.9)
    return s.fade(s.reverb(s.mix((fall, 0.8, 0), (sub, 0.9, 0)), wet=0.5, tail=1.5))


@sound("sanctuary/door_blast", "World", "Two beams of air blasted at the sanctuary doors (decision 118): a rising double roar that holds")
def sanctuary_door_blast():
    dur = 2.4
    left = wind_bed(dur, 260, 5200, 5.5, 0.35) * s.env_adsr(dur, 0.12, 0.3, 0.85, 0.5)
    right = wind_bed(dur, 320, 6000, 6.3, 0.35) * s.env_adsr(dur, 0.14, 0.3, 0.85, 0.5)
    onset = whoosh(0.6, 400, 2600, peak=0.4)
    body = s.lowpass(s.brown(dur), 260) * s.env_adsr(dur, 0.2, 0.3, 0.7, 0.6) * 0.5
    return s.fade(s.reverb(s.mix((onset, 0.9, 0), (left, 0.7, 0.05), (right, 0.7, 0.08), (body, 0.6, 0.1)), wet=0.3, tail=0.8))


@sound("sanctuary/door_horns", "World", "The wind runs up through the great bronze horns of the doors: a deep hollow horn call over rushing air")
def sanctuary_door_horns():
    dur = 2.6
    vib = 1 + 0.006 * np.sin(np.linspace(0, dur * 2 * np.pi * 4.5, int(dur * s.SR)))
    base = s.osc(dur, 73.4, 73.4, "saw")
    tone = s.bandpass(base * vib[: len(base)], 60, 700) * s.env_adsr(dur, 0.45, 0.4, 0.85, 0.9)
    upper = s.bandpass(s.osc(dur, 110, 111, "saw"), 90, 900) * s.env_adsr(dur, 0.7, 0.4, 0.6, 0.9) * 0.45
    breath = wind_bed(dur, 180, 2600, 3.0, 0.4) * s.env_swell(dur, 0.5, 1.2) * 0.8
    return s.fade(s.reverb(s.mix((tone, 0.8, 0), (upper, 0.6, 0.15), (breath, 0.9, 0)), wet=0.45, tail=1.4))


@sound("sanctuary/door_unlock", "World", "The iron clasp at the top of the doors springs open: a ratchet, a heavy clank and a burst of air")
def sanctuary_door_unlock():
    dur = 1.6
    ratchet = s.mix(*[(s.bandpass(s.white(0.05), 900, 4200) * s.env_exp(0.05, 0.001, 0.02), 0.6, k * 0.055) for k in range(6)])
    clank = s.mix((bell(1.2, 196.0, 0.25), 0.6, 0), (bell(1.2, 293.7, 0.2), 0.4, 0))
    thud = s.osc(0.7, 70, 40, "sine") * s.env_exp(0.7, 0.002, 0.2)
    puff = whoosh(0.8, 2400, 500, peak=0.3)
    return s.fade(s.reverb(s.mix((ratchet, 0.8, 0), (clank, 0.9, 0.34), (thud, 1.0, 0.34), (puff, 0.7, 0.36)), wet=0.4, tail=1.0))


@sound("oasis/dial_turn", "World", "A moon dial of the oasis seal turned by hand: a short stone grind, a click and a soft chime (decision 118)")
def oasis_dial_turn():
    grind = s.bandpass(s.brown(0.32), 200, 1600) * s.env_adsr(0.32, 0.02, 0.1, 0.7, 0.12) * 0.7
    click = s.bandpass(s.white(0.04), 1200, 5000) * s.env_exp(0.04, 0.001, 0.015)
    chime = bell(1.0, 880.0, 0.35) * 0.35
    return s.fade(s.reverb(s.mix((grind, 0.9, 0), (click, 0.8, 0.28), (chime, 0.6, 0.3)), wet=0.3, tail=0.6))


@sound("oasis/seal_open", "World", "The moon seal melts away: ice cracking, a rush of meltwater and a rising chord of bells (decision 118)")
def oasis_seal_open():
    dur = 3.4
    cracks = s.mix(*[(s.bandpass(s.white(0.06), 1500, 7000) * s.env_exp(0.06, 0.001, 0.02), 0.5, t) for t in (0.0, 0.11, 0.19, 0.33, 0.42, 0.6)])
    melt = s.lowpass(s.pink(dur), 2400) * s.env_swell(dur, 0.35, 1.3) * 0.45
    drips = s.mix(*[(bell(0.4, f, 0.08) * 0.2, 0.5, t) for f, t in ((1567.98, 0.9), (1318.5, 1.2), (1760.0, 1.5), (1174.7, 1.9))])
    chord = s.mix((bell(dur, 523.25, 1.1), 0.4, 0.6), (bell(dur, 659.25, 1.1), 0.35, 0.8), (bell(dur, 783.99, 1.2), 0.3, 1.0),
                  (bell(dur, 1046.5, 1.2), 0.25, 1.2))
    return s.fade(s.reverb(s.mix((cracks, 0.9, 0), (melt, 0.8, 0.1), (drips, 0.6, 0), (chord, 0.8, 0)), wet=0.5, tail=1.5))


@sound("oasis/seal_close", "World", "Ice grows back over the shrine's doorway: a rising crystal shimmer and a soft thud")
def oasis_seal_close():
    dur = 2.2
    shimmer = s.sweep_bandpass(s.white(dur), 900, 6000, q=3.0) * s.env_swell(dur, 0.7, 1.6) * 0.5
    tones = s.mix((bell(dur, 1174.7, 0.6), 0.3, 0.2), (bell(dur, 1567.98, 0.6), 0.25, 0.5), (bell(dur, 2093.0, 0.6), 0.2, 0.8))
    thud = s.osc(0.5, 90, 50, "sine") * s.env_exp(0.5, 0.002, 0.15)
    return s.fade(s.reverb(s.mix((shimmer, 0.8, 0), (tones, 0.6, 0), (thud, 0.8, 1.5)), wet=0.45, tail=1.0))


@sound("spirit/avatar_appear", "Spirit", "A past Avatar's spirit appears: a shimmering bell swell")
def spirit_avatar_appear():
    dur = 2.4
    chime = s.mix((bell(dur, 523.25, 0.9), 0.5, 0), (bell(dur, 659.25, 0.9), 0.4, 0.15), (bell(dur, 783.99, 1.0), 0.35, 0.3))
    air = wind_bed(dur, 800, 6000, 2.0, 0.4) * s.env_swell(dur, 0.4, 1.0) * 0.4
    return s.fade(s.reverb(s.mix((chime, 0.9, 0), (air, 0.6, 0)), wet=0.5, tail=1.4))


@sound("spirit/avatar_fade", "Spirit", "The spirit fades: a falling chime and a breath of wind")
def spirit_avatar_fade():
    dur = 2.2
    chime = s.mix((bell(dur, 783.99, 0.7), 0.4, 0), (bell(dur, 587.33, 0.8), 0.35, 0.2), (bell(dur, 392.0, 1.0), 0.3, 0.4))
    air = wind_bed(dur, 600, 5000, 2.0, 0.4) * s.env_exp(dur, 0.05, 0.7) * 0.4
    return s.fade(s.reverb(s.mix((chime, 0.9, 0), (air, 0.6, 0)), wet=0.5, tail=1.2))


@sound("spirit/gem_shine", "Spirit", "The setting sun strikes Roku's gem: a warm ringing glint")
def spirit_gem_shine():
    dur = 2.0
    glint = s.mix((bell(dur, 1046.5, 0.6), 0.5, 0), (bell(dur, 1567.98, 0.5), 0.3, 0.05))
    warm = s.osc(dur, 220, 220, "sine") * s.env_swell(dur, 0.5, 1.5) * 0.3
    return s.fade(s.reverb(s.mix((glint, 0.9, 0), (warm, 0.6, 0)), wet=0.4, tail=1.0))


# =================================================================== decision 128: Wan Shi Tong's library and Koh

def _hoot(dur, f):
    """One owl's hoot: a soft round tone that swells and falls a little, with breath in it."""
    tone = s.osc(dur, f * 1.04, f * 0.92, "sine") + 0.25 * s.osc(dur, f * 2.08, f * 1.84, "sine")
    breath = s.bandpass(s.pink(dur), f * 0.8, f * 3.5) * 0.25
    return (tone + breath) * s.env_adsr(dur, 0.06, 0.1, 0.8, dur * 0.45)


@sound("owl/hoot", "Library", "Wan Shi Tong hoots as he takes wing: a deep two-note hoot in a stone hall")
def owl_hoot():
    return s.fade(s.reverb(s.mix((_hoot(0.55, 210), 0.9, 0), (_hoot(0.8, 186), 0.9, 0.62)), wet=0.45, tail=1.2))


@sound("owl/voice", "Library", "Wan Shi Tong speaks: a low, dry murmur with a soft hoot in it")
def owl_voice():
    dur = 0.9
    murmur = s.sweep_bandpass(s.brown(dur), 260, 620, q=2.2) * s.env_adsr(dur, 0.04, 0.15, 0.7, 0.3)
    return s.fade(s.reverb(s.mix((murmur, 0.8, 0), (_hoot(0.35, 230), 0.4, 0.42)), wet=0.35, tail=0.8))


@sound("owl/wings", "Library", "Wan Shi Tong's great wings beating: three heavy whooshes of air")
def owl_wings():
    beats = [(s.lowpass(s.pink(0.42), 900) * s.env_swell(0.42, 0.35, 1.6), 0.9, t) for t in (0.0, 0.45, 0.9)]
    return s.fade(s.reverb(s.mix(*beats), wet=0.3, tail=0.6))


@sound("owl/carry", "Library", "Wan Shi Tong carries someone up out of the spirit wilds: a rising rush of wings and a bright chord")
def owl_carry():
    dur = 2.6
    rush = s.sweep_bandpass(s.pink(dur), 300, 3800, q=1.4) * s.env_swell(dur, 0.6, 1.3) * 0.7
    chord = s.mix((bell(dur, 392.0, 1.2), 0.4, 0.9), (bell(dur, 587.33, 1.2), 0.35, 1.1), (bell(dur, 783.99, 1.3), 0.3, 1.3))
    return s.fade(s.reverb(s.mix((rush, 0.9, 0), (chord, 0.7, 0), (owl_wings(), 0.5, 0)), wet=0.45, tail=1.4))


@sound("library/seal_close", "Library", "Wan Shi Tong's seal closes an opening: a stone grind, a heavy thud and a ringing gold chord")
def library_seal_close():
    dur = 2.6
    grind = s.bandpass(s.brown(1.1), 120, 1400) * s.env_adsr(1.1, 0.05, 0.2, 0.8, 0.3) * 0.8
    thud = s.osc(0.7, 70, 38, "sine") * s.env_exp(0.7, 0.002, 0.22)
    chord = s.mix((bell(dur, 293.66, 1.0), 0.45, 1.0), (bell(dur, 440.0, 1.0), 0.35, 1.05), (bell(dur, 587.33, 1.1), 0.3, 1.1))
    return s.fade(s.reverb(s.mix((grind, 0.9, 0), (thud, 1.0, 1.0), (chord, 0.6, 0)), wet=0.5, tail=1.6))


@sound("library/seal_open", "Library", "The seal lifts: the glyph light breaking up into falling chimes and a stone sigh")
def library_seal_open():
    dur = 2.2
    chimes = s.mix(*[(bell(0.9, f, 0.3) * 0.3, 0.5, t) for f, t in ((1174.7, 0.0), (880.0, 0.12), (987.77, 0.25), (659.25, 0.4), (587.33, 0.6))])
    sigh = s.lowpass(s.brown(dur), 500) * s.env_swell(dur, 0.4, 1.2) * 0.5
    return s.fade(s.reverb(s.mix((chimes, 0.8, 0), (sigh, 0.7, 0)), wet=0.5, tail=1.2))


@sound("library/taken_back", "Library", "Stolen treasure vanishes back to the library: a rustle of pages and a soft falling chime")
def library_taken_back():
    rustle = s.bandpass(s.white(0.4), 2000, 7000) * s.env_exp(0.4, 0.01, 0.12) * 0.5
    chime = s.mix((bell(1.2, 783.99, 0.5), 0.4, 0.1), (bell(1.2, 523.25, 0.6), 0.35, 0.3))
    return s.fade(s.reverb(s.mix((rustle, 0.8, 0), (chime, 0.7, 0)), wet=0.4, tail=0.8))


def _whisper(dur, lo, hi, seed_shift=0.0):
    """A breathy, unvoiced whisper: noise through a wandering mouth-shaped band, syllables pulsing."""
    n = int(dur * s.SR)
    t = np.arange(n) / s.SR
    syll = 0.55 + 0.45 * np.abs(np.sin(2 * np.pi * (3.1 + seed_shift) * t)) ** 1.6
    return s.sweep_bandpass(s.pink(dur), lo, hi, q=3.0) * syll


@sound("koh/voice", "Koh", "Koh speaks: a slow, breathy whisper close to the ear, with a low growl under it")
def koh_voice():
    dur = 1.3
    whisper = _whisper(dur, 1400, 600) * s.env_adsr(dur, 0.08, 0.2, 0.8, 0.4) * 0.9
    growl = s.lowpass(s.osc(dur, 62, 55, "saw"), 300) * s.env_swell(dur, 0.5, 1.4) * 0.35
    return s.fade(s.reverb(s.mix((whisper, 0.9, 0), (growl, 0.7, 0)), wet=0.35, tail=1.0))


@sound("koh/scream", "Koh", "Koh's jumpscare: a tearing shriek of many voices rising, over a roar")
def koh_scream():
    dur = 1.5
    voices = sum(s.osc(dur, f0, f0 * 1.9, "saw") * w for f0, w in ((310, 0.5), (331, 0.4), (466, 0.35), (622, 0.3), (880, 0.2)))
    voices = s.bandpass(voices, 400, 6000) * s.env_adsr(dur, 0.01, 0.2, 0.85, 0.4)
    hiss = s.highpass(s.white(dur), 2500) * s.env_exp(dur, 0.005, 0.5) * 0.5
    roar = s.lowpass(s.brown(dur), 400) * s.env_exp(dur, 0.005, 0.6)
    x = np.tanh(2.2 * s.mix((voices, 0.8, 0), (hiss, 0.5, 0), (roar, 0.9, 0)))
    return s.fade(s.reverb(x, wet=0.3, tail=0.8))


@sound("koh/sting", "Koh", "A horror sting when Koh is suddenly face to face: a clashing cluster of high strings swelling to a hit")
def koh_sting():
    dur = 1.8
    cluster = sum(s.osc(dur, f, f * 1.01, "saw") for f in (1244.5, 1318.5, 1396.9, 1480.0, 1864.7)) * 0.15
    cluster = s.bandpass(cluster, 900, 7000) * s.env_swell(dur, 0.25, 2.5)
    hit = s.mix((s.lowpass(s.white(0.5), 900) * s.env_exp(0.5, 0.001, 0.12), 1.0, 0),
                (s.osc(0.6, 55, 40, "sine") * s.env_exp(0.6, 0.001, 0.25), 1.0, 0))
    return s.fade(s.reverb(s.mix((cluster, 0.8, 0), (hit, 1.0, 0.02)), wet=0.45, tail=1.3))


@sound("koh/heartbeat", "Koh", "A loud slow heartbeat while Koh talks to you (loop)")
def koh_heartbeat():
    dur = 1.2
    def thump(d, f):
        return s.lowpass(s.osc(d, f, f * 0.6, "sine") + 0.3 * s.brown(d), 180) * s.env_exp(d, 0.003, 0.07)
    x = s.mix((thump(0.25, 60), 1.0, 0.0), (thump(0.25, 52), 0.7, 0.26))
    return s.fit(x, int(dur * s.SR))


@sound("koh/lair_drone", "Koh", "Koh's lair: a slow dark drone, a cold draught and far-off creaks (loop)")
def koh_lair_drone():
    dur = 12.0
    t = np.arange(int(dur * s.SR)) / s.SR
    lfo = 0.6 + 0.4 * np.sin(2 * np.pi * t / dur * 2)
    drone = sum(s.lowpass(s.osc(dur, f, f, "saw"), 260) for f in (41.2, 43.65, 61.7)) * 0.25 * lfo
    draught = s.sweep_bandpass(s.pink(dur), 300, 900, q=1.2) * 0.35 * (0.6 + 0.4 * np.sin(2 * np.pi * t / dur * 3 + 1))
    creaks = s.mix(*[(s.bandpass(s.crackle(0.5, 40, 0.01), 300, 1800) * 0.4, 0.5, t0) for t0 in (2.1, 5.4, 8.8)])
    return s.loopable(s.reverb(s.mix((drone, 1.0, 0), (draught, 0.8, 0), (creaks, 0.6, 0)), wet=0.4, tail=1.5), xfade=1.0)


@sound("koh/skitter", "Koh", "Koh's hundred feet clicking over stone")
def koh_skitter():
    dur = 1.0
    clicks = s.bandpass(s.crackle(dur, 70, 0.003), 1500, 6000) * s.env_adsr(dur, 0.05, 0.2, 0.8, 0.3)
    return s.fade(s.reverb(clicks, wet=0.4, tail=0.8))


@sound("koh/legs", "Koh", "Koh's many legs on the stone as he crawls (decision 129): a dry chitinous rattle with knocks under it")
def koh_legs():
    dur = 0.6
    clicks = s.bandpass(s.crackle(dur, 150, 0.0018), 1800, 7500) * s.env_adsr(dur, 0.03, 0.15, 0.7, 0.25)
    knocks = s.lowpass(s.crackle(dur, 22, 0.012), 700) * s.env_adsr(dur, 0.02, 0.2, 0.6, 0.3) * 0.8
    return s.fade(s.reverb(s.mix((clicks, 0.9, 0), (knocks, 0.7, 0)), wet=0.35, tail=0.7))


@sound("koh/creak", "Koh", "The stone of Koh's lair creaking somewhere near (decision 129): slow stick-slip groans")
def koh_creak():
    dur = 1.6
    t = s.t_axis(dur)
    rate = 34 + 18 * np.sin(2 * np.pi * t * 0.9)
    phase = np.cumsum(rate) / s.SR
    pulses = (np.sin(2 * np.pi * phase) > 0.96).astype(float)
    body = s.bandpass(pulses + 0.15 * s.brown(dur), 180, 1400) * s.env_swell(dur, 0.45, 1.6)
    return s.fade(s.reverb(body * 1.6, wet=0.5, tail=1.2))


@sound("koh/drip", "Koh", "Water dripping in the dark of Koh's lair (decision 129): a single drop in a cave")
def koh_drip():
    drop = s.osc(0.09, 900, 1900, "sine") * s.env_exp(0.09, 0.001, 0.02)
    return s.fade(s.reverb(s.fit(drop, int(0.9 * s.SR)), room=0.8, wet=0.6, tail=1.4))


@sound("koh/skitter_far", "Koh", "Something skittering inside the walls, far off (decision 129)")
def koh_skitter_far():
    dur = 1.3
    clicks = s.lowpass(s.bandpass(s.crackle(dur, 90, 0.002), 900, 5000), 3000) * s.env_swell(dur, 0.5, 1.4)
    return s.fade(s.reverb(clicks * 0.8, room=0.8, wet=0.65, tail=1.3))


@sound("koh/breath", "Koh", "A slow heavy breath out of the dark (decision 129)")
def koh_breath():
    dur = 2.2
    inhale = s.sweep_bandpass(s.pink(1.0), 300, 1100, q=1.4) * s.env_swell(1.0, 0.8, 1.6)
    exhale = s.sweep_bandpass(s.pink(1.2), 900, 250, q=1.4) * s.env_swell(1.2, 0.25, 1.4)
    rattle = s.lowpass(s.crackle(1.2, 30, 0.01), 400) * s.env_swell(1.2, 0.3, 1.5) * 0.4
    return s.fade(s.reverb(s.mix((inhale, 0.7, 0), (exhale, 0.9, 1.0), (rattle, 0.6, 1.0)), wet=0.4, tail=1.0))


def _far_whisper(dur, rate, lo, hi):
    """Round 21's whispers in the lair: hissing syllables at a set rate, sibilants on their peaks (its own name: it
    shadowed _whisper above, so koh/voice and koh/notice failed to generate)."""
    t = s.t_axis(dur)
    syll = np.clip(np.sin(2 * np.pi * t * rate + 1.3 * np.sin(2 * np.pi * t * 1.7)), 0, 1) ** 2
    hiss = s.bandpass(s.white(dur), lo, hi) * syll
    sibil = s.highpass(s.white(dur), 4500) * (syll > 0.85) * 0.5
    return s.mix((hiss, 1.0, 0), (sibil, 0.6, 0)) * s.env_swell(dur, 0.5, 1.4)


@sound("koh/whisper_far", "Koh", "Whispers somewhere in Koh's lair, words that cannot be made out (decision 129)")
def koh_whisper_far():
    return s.fade(s.reverb(_far_whisper(2.0, 4.5, 600, 3200) * 0.8, room=0.8, wet=0.6, tail=1.4))


@sound("koh/whisper_close", "Koh", "A whisper right behind you (decision 129)")
def koh_whisper_close():
    return s.fade(s.reverb(_far_whisper(1.4, 5.5, 900, 6500), wet=0.15, tail=0.4))


@sound("koh/flicker", "Koh", "The dark flickers (decision 129): an electric crackle and a dying buzz")
def koh_flicker():
    dur = 0.35
    buzz = s.bandpass(s.osc(dur, 100, 96, "saw"), 80, 2000) * s.env_exp(dur, 0.002, 0.08) * 0.6
    crack = s.bandpass(s.crackle(dur, 200, 0.001), 2000, 8000) * s.env_exp(dur, 0.001, 0.05)
    return s.fade(s.mix((buzz, 0.8, 0), (crack, 0.9, 0)))


@sound("koh/drop", "Koh", "Koh drops from the ceiling (decision 129): a rush of air and a heavy landing")
def koh_drop():
    whoosh = s.sweep_bandpass(s.pink(0.45), 2500, 300, q=1.5) * s.env_swell(0.45, 0.8, 2.0)
    thud = s.mix((s.osc(0.6, 70, 32, "sine") * s.env_exp(0.6, 0.002, 0.18), 1.0, 0),
                 (s.lowpass(s.brown(0.6), 500) * s.env_exp(0.6, 0.002, 0.12), 0.8, 0))
    return s.fade(s.reverb(s.mix((whoosh, 0.8, 0), (thud, 1.0, 0.42)), wet=0.35, tail=0.8))


@sound("spirit/watcher_stare", "Spirits", "The mask watcher, looked at (decision 129): a thin glassy tone rising under a hush")
def spirit_watcher_stare():
    dur = 1.3
    t = s.t_axis(dur)
    tone = sum(s.osc(dur, f, f * 1.6, "sine") * w for f, w in ((660, 0.5), (990, 0.3), (1320, 0.2)))
    trem = 0.6 + 0.4 * np.sin(2 * np.pi * t * 7)
    hush = s.bandpass(s.white(dur), 2000, 7000) * 0.15
    return s.fade(s.reverb(s.mix((tone * trem * s.env_swell(dur, 0.85, 1.5), 1.0, 0), (hush * s.env_swell(dur, 0.6, 1.2), 0.7, 0)),
                           wet=0.45, tail=0.9))


@sound("koh/rush", "Koh", "Koh rushes at you: a flurry of clicking feet and a rising hiss")
def koh_rush():
    dur = 1.3
    clicks = s.bandpass(s.crackle(dur, 160, 0.002), 1200, 7000) * s.env_swell(dur, 0.7, 1.2)
    hiss = s.sweep_bandpass(s.white(dur), 800, 5000, q=2.0) * s.env_swell(dur, 0.8, 1.5) * 0.5
    return s.fade(s.reverb(s.mix((clicks, 0.9, 0), (hiss, 0.8, 0)), wet=0.3, tail=0.6))


@sound("koh/blink", "Koh", "Koh slips out of sight and back: a backwards rush of air and a soft thud")
def koh_blink():
    dur = 0.7
    rush = s.sweep_bandpass(s.pink(dur), 4000, 400, q=1.6) * s.env_swell(dur, 0.85, 2.0) * 0.8
    thud = s.osc(0.3, 80, 45, "sine") * s.env_exp(0.3, 0.002, 0.08)
    return s.fade(s.reverb(s.mix((rush, 0.9, 0), (thud, 0.7, 0.55)), wet=0.35, tail=0.6))


@sound("koh/face_change", "Koh", "Koh changes his face: a wet crack and a turning whoosh")
def koh_face_change():
    crack = s.bandpass(s.white(0.12), 600, 4000) * s.env_exp(0.12, 0.001, 0.03)
    squelch = s.lowpass(s.brown(0.3), 900) * s.env_exp(0.3, 0.005, 0.08)
    turn = s.sweep_bandpass(s.pink(0.6), 500, 2500, q=1.8) * s.env_swell(0.6, 0.5, 1.5) * 0.6
    return s.fade(s.reverb(s.mix((crack, 0.9, 0), (squelch, 0.7, 0.02), (turn, 0.7, 0.05)), wet=0.35, tail=0.6))


@sound("koh/prompt", "Koh", "One of Koh's keys flashes on the screen: a sharp glassy tick")
def koh_prompt():
    tick = s.bandpass(s.white(0.05), 3000, 9000) * s.env_exp(0.05, 0.0005, 0.01)
    tone = bell(0.35, 1661.2, 0.12) * 0.4
    return s.fade(s.mix((tick, 0.8, 0), (tone, 0.6, 0)))


@sound("koh/prompt_hit", "Koh", "A key of Koh's pressed in time: a muted tick")
def koh_prompt_hit():
    return s.fade(s.lowpass(s.osc(0.08, 900, 600, "tri") * s.env_exp(0.08, 0.001, 0.02), 2500))


@sound("koh/prompt_miss", "Koh", "A key of Koh's missed: a low dissonant thud")
def koh_prompt_miss():
    x = s.osc(0.5, 73.4, 60, "saw") + s.osc(0.5, 77.8, 63, "saw")
    return s.fade(s.lowpass(x, 400) * s.env_exp(0.5, 0.002, 0.15) * 0.6)


@sound("koh/strike", "Koh", "Koh rears and strikes: a hiss and a heavy rush")
def koh_strike():
    dur = 0.6
    hiss = s.bandpass(s.white(dur), 1500, 6000) * s.env_swell(dur, 0.6, 2.0) * 0.6
    rush = s.lowpass(s.pink(dur), 1200) * s.env_swell(dur, 0.7, 2.0)
    return s.fade(s.mix((hiss, 0.8, 0), (rush, 0.9, 0)))


@sound("koh/bite", "Koh", "Koh's jaws snap shut")
def koh_bite():
    snap = s.bandpass(s.white(0.08), 800, 5000) * s.env_exp(0.08, 0.0005, 0.02)
    body = s.osc(0.2, 140, 70, "sine") * s.env_exp(0.2, 0.001, 0.05)
    return s.fade(s.reverb(s.mix((snap, 1.0, 0), (body, 0.8, 0)), wet=0.25, tail=0.4))


@sound("koh/crush", "Koh", "The monster face's blow lands: a deep crunching impact")
def koh_crush():
    boom = s.osc(0.8, 60, 30, "sine") * s.env_exp(0.8, 0.002, 0.25)
    crunch = s.bandpass(s.crackle(0.3, 300, 0.004), 400, 3000) * s.env_exp(0.3, 0.001, 0.1)
    return s.fade(s.reverb(s.mix((boom, 1.0, 0), (crunch, 0.8, 0)), wet=0.35, tail=0.8))


@sound("koh/roar", "Koh", "Koh's roar when a fight begins: many voices in a rising howl")
def koh_roar():
    dur = 2.2
    voices = sum(s.osc(dur, f, f * 1.25, "saw") * w for f, w in ((98, 0.5), (103.8, 0.4), (147, 0.3), (196, 0.2)))
    voices = s.lowpass(voices, 1800) * s.env_adsr(dur, 0.15, 0.3, 0.8, 0.8)
    breath = s.bandpass(s.pink(dur), 300, 2000) * s.env_adsr(dur, 0.1, 0.3, 0.7, 0.8) * 0.5
    return s.fade(s.reverb(np.tanh(1.6 * s.mix((voices, 0.9, 0), (breath, 0.8, 0))), wet=0.45, tail=1.4))


@sound("koh/defeat", "Koh", "Koh is beaten: a long falling wail sinking into the dark")
def koh_defeat():
    dur = 3.0
    wail = sum(s.osc(dur, f, f * 0.45, "saw") * w for f, w in ((392, 0.4), (415.3, 0.3), (587.3, 0.25)))
    wail = s.lowpass(wail, 2200) * s.env_adsr(dur, 0.05, 0.4, 0.7, 1.6)
    return s.fade(s.reverb(wail, wet=0.55, tail=2.0))


@sound("koh/notice", "Koh", "Koh notices you: a single deep click and a far-off whisper")
def koh_notice():
    click = s.bandpass(s.white(0.06), 1000, 4000) * s.env_exp(0.06, 0.0005, 0.02)
    whisper = _whisper(1.2, 1800, 700, 0.4) * s.env_swell(1.2, 0.5, 1.5) * 0.6
    return s.fade(s.reverb(s.mix((click, 0.8, 0), (whisper, 0.8, 0.2)), wet=0.6, tail=1.6))


@sound("koh/secret", "Koh", "Koh tells an avatar the secret of reaching Tui and La: a low chord of moon and sea")
def koh_secret():
    dur = 3.0
    chord = s.mix((bell(dur, 220.0, 1.6), 0.4, 0), (bell(dur, 329.63, 1.6), 0.35, 0.2), (bell(dur, 440.0, 1.7), 0.3, 0.4),
                  (bell(dur, 554.37, 1.7), 0.25, 0.6))
    sea = s.lowpass(s.pink(dur), 700) * s.env_swell(dur, 0.5, 1.2) * 0.4
    return s.fade(s.reverb(s.mix((chord, 0.8, 0), (sea, 0.6, 0)), wet=0.55, tail=1.8))


@sound("koh/face_back", "Koh", "Your face is your own again: a soft breath in and a warm tone")
def koh_face_back():
    breath = s.bandpass(s.pink(0.9), 400, 2500) * s.env_swell(0.9, 0.6, 1.4) * 0.6
    tone = s.osc(1.2, 330, 330, "sine") * s.env_adsr(1.2, 0.2, 0.2, 0.6, 0.6) * 0.4
    return s.fade(s.reverb(s.mix((breath, 0.8, 0), (tone, 0.7, 0.3)), wet=0.4, tail=1.0))


@sound("koh/gather", "Koh", "The bender face gathers an element: a rising, wavering hum")
def koh_gather():
    dur = 1.0
    hum = s.osc(dur, 180, 420, "tri") * s.env_swell(dur, 0.85, 1.5) * 0.5
    air = s.sweep_bandpass(s.pink(dur), 400, 2600, q=2.0) * s.env_swell(dur, 0.85, 1.5) * 0.5
    return s.fade(s.reverb(s.mix((hum, 0.8, 0), (air, 0.7, 0)), wet=0.35, tail=0.6))


# ------------------------------------------------------------------ decision 129: the new lands' spirits and ambience

@sound("spirit/lurker", "Spirits", "The bog lurker (decision 129): a wet, bubbling gurgle under a low growl")
def spirit_lurker():
    dur = 1.1
    t = s.t_axis(dur)
    bubbles = s.bandpass(s.crackle(dur, 38, 0.012), 150, 900) * 1.4
    growl = s.osc(dur, 70, 52, "saw") * (0.6 + 0.4 * np.sin(2 * np.pi * t * 23))
    growl = s.lowpass(growl, 420) * s.env_swell(dur, 0.4, 1.4)
    wet = s.bandpass(s.brown(dur), 120, 600) * 0.5 * s.env_swell(dur, 0.5, 1.2)
    return s.fade(s.reverb(s.mix((bubbles, 1.0, 0), (growl, 0.9, 0), (wet, 0.8, 0)), wet=0.3, tail=0.6))


@sound("spirit/warden", "Spirits", "The root warden (decision 129): a deep wooden groan, creaking as it bends")
def spirit_warden():
    dur = 1.5
    t = s.t_axis(dur)
    rate = 22 + 14 * np.sin(2 * np.pi * t * 0.6)
    phase = np.cumsum(rate) / s.SR
    creak = s.bandpass((np.sin(2 * np.pi * phase) > 0.93).astype(float) + 0.1 * s.brown(dur), 120, 1100)
    groan = s.lowpass(s.osc(dur, 58, 44, "saw"), 300) * s.env_swell(dur, 0.5, 1.3)
    return s.fade(s.reverb(s.mix((creak * s.env_swell(dur, 0.45, 1.5), 1.4, 0), (groan, 0.8, 0)), wet=0.35, tail=0.9))


@sound("spirit/swarm", "Spirits", "The petal swarm (decision 129): hundreds of soft wings fluttering, a faint glassy shimmer over them")
def spirit_swarm():
    dur = 1.2
    t = s.t_axis(dur)
    flutter = s.bandpass(s.white(dur), 900, 4200) * (0.55 + 0.45 * np.sin(2 * np.pi * t * 38) ** 2)
    shimmer = sum(s.osc(dur, f, f * 1.03, "sine") * w for f, w in ((1800, 0.3), (2700, 0.2), (3600, 0.12)))
    return s.fade(s.reverb(s.mix((flutter * s.env_swell(dur, 0.5, 1.1), 0.9, 0), (shimmer * s.env_swell(dur, 0.6, 1.4), 0.4, 0)),
                           wet=0.35, tail=0.7))


@sound("spirit/marsh", "Spirit Wilds", "The Lantern Marsh now and then (decision 129, biome addition): a far croak, a drip, water moving")
def spirit_marsh():
    dur = 2.4
    croak = np.zeros(int(dur * s.SR))
    for k, at in enumerate((0.15, 0.42, 0.66)):
        c = s.lowpass(s.osc(0.16, 180 - 20 * k, 140 - 20 * k, "saw"), 700) * s.env_exp(0.16, 0.005, 0.05)
        i = int(at * s.SR)
        croak[i:i + len(c)] += c
    drip = s.osc(0.08, 1100, 2100, "sine") * s.env_exp(0.08, 0.001, 0.02)
    drip = np.pad(drip, (int(1.6 * s.SR), 0))
    drip = s.fit(drip, len(croak))
    water = s.lowpass(s.brown(dur), 500) * 0.25 * s.env_swell(dur, 0.5, 1.0)
    return s.fade(s.reverb(s.mix((croak, 1.0, 0), (drip, 0.6, 0), (water, 0.8, 0)), room=0.6, wet=0.4, tail=1.2))


@sound("spirit/grove", "Spirit Wilds", "The Elder Grove now and then (decision 129, biome addition): an old trunk creaks, leaves stir")
def spirit_grove():
    dur = 2.2
    t = s.t_axis(dur)
    rate = 18 + 10 * np.sin(2 * np.pi * t * 0.5)
    phase = np.cumsum(rate) / s.SR
    creak = s.bandpass((np.sin(2 * np.pi * phase) > 0.95).astype(float), 200, 1300) * s.env_swell(dur, 0.35, 1.6)
    leaves = s.bandpass(s.white(dur), 2500, 8000) * 0.18 * (0.5 + 0.5 * np.sin(2 * np.pi * t * 1.3)) * s.env_swell(dur, 0.6, 1.0)
    return s.fade(s.reverb(s.mix((creak, 1.2, 0), (leaves, 1.0, 0)), room=0.7, wet=0.45, tail=1.3))


# =================================================================== decision 135: the Avatar trials

@sound("trials/orb_giggle", "Trials", "The trials' orb giggles: four quick bubbly notes, gliding up, with a sparkle (decision 135)")
def trials_orb_giggle():
    parts = []
    for f, t in ((880.0, 0.0), (1046.5, 0.12), (1318.5, 0.23), (1174.7, 0.37)):
        d = 0.15
        tt = s.t_axis(d)
        tone = s.osc(d, f, f * 1.12, "sine") * s.env_adsr(d, 0.008, 0.04, 0.5, 0.07) * (1 + 0.25 * np.sin(2 * np.pi * 28 * tt))
        parts.append((tone, 0.5, t))
    sparkle = s.mix(*[(bell(0.5, f, 0.12), 0.25, t) for f, t in ((2637.0, 0.05), (3136.0, 0.3), (3520.0, 0.46))])
    return s.fade(s.reverb(s.mix(*parts, (sparkle, 0.6, 0)), wet=0.3, tail=0.5), fout=0.15)


@sound("trials/orb_chime", "Trials", "The trials' orb pops in or out: a quick sparkling run of bells and a breath of air")
def trials_orb_chime():
    notes = [1046.5, 1174.7, 1318.5, 1568.0, 1760.0, 2093.0]
    run = s.mix(*[(bell(0.6, f, 0.18), 0.35, i * 0.045) for i, f in enumerate(notes)])
    air = whoosh(0.5, 2000, 7000, q=2.0, peak=0.3) * 0.35
    return s.fade(s.reverb(s.mix((run, 1.0, 0), (air, 0.6, 0)), wet=0.35, tail=0.6), fout=0.2)


@sound("trials/gates_open", "Trials", "The four gates of the trials' hall open: stone grinding under a swelling choir")
def trials_gates_open():
    dur = 3.6
    choir = pad(dur, [130.81, 196.0, 261.63, 329.63, 392.0]) * s.env_swell(dur, 0.55, 1.4)
    grind = s.bandpass(s.brown(dur), 60, 500) * s.env_swell(dur, 0.3, 1.2) * 0.8
    shimmer = s.sweep_bandpass(s.white(dur), 2500, 8000, q=3.0) * s.env_swell(dur, 0.7, 1.8) * 0.15
    return s.fade(s.reverb(s.mix((choir, 0.7, 0), (grind, 0.6, 0), (shimmer, 0.5, 0)), wet=0.5, tail=1.6), fout=0.6)


@sound("trials/bell", "Trials", "A clear temple bell of the trials (a gate sealed, a ring flown through, a round survived; pitched in the cues)")
def trials_bell():
    dur = 2.6
    out = s.mix((soft_bell(dur, 659.25, 1.1), 0.5, 0), (soft_bell(dur, 987.77, 0.9), 0.3, 0.01), (soft_bell(dur, 1318.5, 0.7), 0.2, 0.02))
    return s.fade(s.reverb(out, wet=0.4, tail=1.2), fout=0.5)


@sound("trials/fanfare", "Trials", "A trial passed: a rising run of bells and a short sung chord")
def trials_fanfare():
    dur = 2.6
    run = s.mix(*[(bell(1.6, f, 0.6), 0.4, i * 0.12) for i, f in enumerate((523.25, 659.25, 783.99, 1046.5))])
    chord = pad(dur - 0.5, [261.63, 329.63, 392.0, 523.25]) * s.env_swell(dur - 0.5, 0.35, 1.3)
    return s.fade(s.reverb(s.mix((run, 0.9, 0), (chord, 0.5, 0.45)), wet=0.45, tail=1.2), fout=0.5)


@sound("trials/rewind", "Trials", "Taken back to a trial's start: a reversed shimmer sucked in, then a soft thump")
def trials_rewind():
    shimmer = soft_bell(0.7, 1318.5, 0.3)[::-1] * 0.6
    suck = whoosh(0.7, 4000, 500, q=1.3, peak=0.85) * 0.6
    thump = s.osc(0.3, 140, 60, "sine") * s.env_exp(0.3, 0.002, 0.08)
    return s.fade(s.reverb(s.mix((shimmer, 0.7, 0), (suck, 0.8, 0), (thump, 0.6, 0.68)), wet=0.25, tail=0.4))


@sound("trials/warn", "Trials", "The squares of the fire trial flicker red: a low double throb and a hiss rising under it")
def trials_warn():
    dur = 1.2
    t = s.t_axis(dur)
    throb = s.osc(dur, 110, 95, "saw") * (0.5 + 0.5 * np.sin(2 * np.pi * 3.0 * t - np.pi / 2)) ** 2
    throb = s.lowpass(throb, 600) * s.env_adsr(dur, 0.02, 0.2, 0.8, 0.3)
    hiss = s.sweep_bandpass(s.white(dur), 800, 5000, q=2.0) * s.env_swell(dur, 0.85, 1.5) * 0.3
    return s.fade(s.reverb(s.mix((throb, 0.8, 0), (hiss, 0.6, 0)), wet=0.2, tail=0.3))


@sound("trials/tick", "Trials", "The fire trial's countdown: a dry wooden tick")
def trials_tick():
    knock = s.bandpass(s.white(0.08), 1200, 4200) * s.env_exp(0.08, 0.0005, 0.012)
    tone = s.osc(0.1, 1800, 1500, "sine") * s.env_exp(0.1, 0.001, 0.02)
    return s.fade(s.mix((knock, 0.8, 0), (tone, 0.4, 0)), fout=0.02)


@sound("trials/ascend", "Trials", "Becoming the Avatar after the trials: a deep drone swelling into a full sung chord with bells")
def trials_ascend():
    dur = 5.0
    drone = s.lowpass(s.osc(dur, 65.41, kind="saw"), 300) * s.env_swell(dur, 0.6, 1.2) * 0.8
    choir = pad(dur, [130.81, 196.0, 261.63, 329.63, 392.0, 523.25]) * s.env_swell(dur, 0.65, 1.6)
    bells = s.mix(*[(soft_bell(2.5, f, 1.2), 0.3, 1.6 + i * 0.22) for i, f in enumerate((523.25, 659.25, 783.99, 1046.5, 1318.5))])
    air = whoosh(dur, 300, 3000, q=1.2, peak=0.6) * 0.3
    return s.fade(s.reverb(s.mix((drone, 0.6, 0), (choir, 0.8, 0), (bells, 0.7, 0), (air, 0.5, 0)), wet=0.5, tail=2.0), fout=1.0)


@sound("trials/ripple", "Trials", "A ripple on the water trial's still water: a drip and a rising bloop over a soft lap")
def trials_ripple():
    bloop = s.osc(0.25, 900, 1600, "sine") * s.env_exp(0.25, 0.002, 0.06)
    drip = s.bandpass(s.white(0.05), 2000, 6000) * s.env_exp(0.05, 0.0005, 0.01)
    lap = s.lowpass(s.pink(0.5), 900) * s.env_swell(0.5, 0.3, 1.5) * 0.4
    return s.fade(s.reverb(s.mix((bloop, 0.6, 0.02), (drip, 0.5, 0), (lap, 0.6, 0)), wet=0.3, tail=0.4))


def main() -> None:
    manifest = []
    for name, category, description, fn in REGISTRY:
        s.seed(zlib.crc32(name.encode()))
        data = np.asarray(fn(), dtype=np.float64)
        path = SOUNDS / f"{name}.ogg"
        s.write_ogg(data, path)
        manifest.append({"path": str(path.relative_to(ROOT)), "category": category, "description": description,
                         "seconds": round(len(data) / s.SR, 3)})
    out = ROOT / "tools/manifest_sounds.json"
    out.write_text(json.dumps(sorted(manifest, key=lambda e: e["path"]), indent=1) + "\n")
    print(f"generated {len(manifest)} sounds")


if __name__ == "__main__":
    main()
