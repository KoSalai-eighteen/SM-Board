#!/usr/bin/env python3
"""Generate SM-Board's own short "firm click" key sounds (3 slots).

Original synthesis only: a decaying sine partial pair plus a brief
high-passed noise tick, ~11-13 ms each, 44.1 kHz mono 16-bit WAV,
matching the other sm_snd_*.wav resources. No sampled/third-party audio.

Usage: python3 scripts/generate_firm_click_sounds.py
Writes app/src/main/res/raw/sm_snd_firm_{normal,delete,mod}.wav
"""
import math
import random
import struct
import wave
from pathlib import Path

SR = 44100
OUT = Path(__file__).resolve().parent.parent / "app/src/main/res/raw"

# slot -> (duration_ms, [(freq_hz, gain, decay_tau_ms), ...], noise_gain, noise_tau_ms)
SLOTS = {
    "normal": (11.0, [(2400, 0.75, 2.6), (4800, 0.35, 1.4)], 0.55, 1.1),
    "delete": (13.0, [(1500, 0.80, 3.0), (3000, 0.32, 1.6)], 0.45, 1.2),
    "mod": (12.0, [(1750, 0.78, 2.9), (900, 0.40, 3.4), (3500, 0.28, 1.5)], 0.48, 1.1),
}


def render(duration_ms, partials, noise_gain, noise_tau_ms, seed):
    rng = random.Random(seed)
    n = int(SR * duration_ms / 1000.0)
    samples = []
    prev_noise = 0.0
    for i in range(n):
        t_ms = i * 1000.0 / SR
        attack = min(1.0, i / (0.0003 * SR))  # 0.3 ms ramp, avoids a DC thump
        tail = min(1.0, (n - i) / (0.001 * SR))  # 1 ms fade to exact silence
        v = 0.0
        for freq, gain, tau in partials:
            v += gain * math.sin(2.0 * math.pi * freq * i / SR) * math.exp(-t_ms / tau)
        noise = rng.uniform(-1.0, 1.0)
        v += noise_gain * (noise - prev_noise) * 0.5 * math.exp(-t_ms / noise_tau_ms)
        prev_noise = noise
        samples.append(v * attack * tail)
    peak = max(abs(s) for s in samples) or 1.0
    scale = 0.88 / peak
    return [max(-1.0, min(1.0, s * scale)) for s in samples]


def main():
    OUT.mkdir(parents=True, exist_ok=True)
    for idx, (slot, (dur, partials, ng, ntau)) in enumerate(SLOTS.items()):
        samples = render(dur, partials, ng, ntau, seed=20261220 + idx)
        path = OUT / f"sm_snd_firm_{slot}.wav"
        with wave.open(str(path), "wb") as w:
            w.setnchannels(1)
            w.setsampwidth(2)
            w.setframerate(SR)
            w.writeframes(b"".join(struct.pack("<h", int(s * 32767)) for s in samples))
        print(f"{path.name}: {len(samples)} samples, {len(samples) * 1000.0 / SR:.1f} ms")


if __name__ == "__main__":
    main()
