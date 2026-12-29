#!/usr/bin/env python3
"""
Generate original, compact, royalty-free sound effects for TaxiMeter events.

Synthesizes 9 subtle, click-free mono audio cues using pure Python DSP (sine,
harmonic partials, filtered transients, and smooth cosine/exponential envelopes)
and encodes them to compact OGG Opus under app/src/main/res/raw/ using ffmpeg
(or uncompressed PCM WAV when --wav is passed).

Usage:
    python3 scripts/generate_sounds.py
    python3 scripts/generate_sounds.py --wav
"""

from __future__ import annotations

import argparse
import math
import random
import shutil
import struct
import subprocess
import tempfile
import wave
from pathlib import Path

SAMPLE_RATE = 48_000  # Native Opus rate for clean zero-resampling encoding.
TWO_PI = 2.0 * math.pi


def make_buffer(duration_s: float) -> list[float]:
    return [0.0] * int(round(duration_s * SAMPLE_RATE))


def mix_into(dst: list[float], src: list[float], start_s: float, gain: float = 1.0) -> None:
    offset = int(round(start_s * SAMPLE_RATE))
    for i, sample in enumerate(src):
        idx = offset + i
        if 0 <= idx < len(dst):
            dst[idx] += sample * gain


def apply_fade(samples: list[float], fade_in_ms: float = 3.0, fade_out_ms: float = 10.0) -> list[float]:
    n = len(samples)
    if n == 0:
        return samples
    in_n = min(n // 2, int(round(fade_in_ms * SAMPLE_RATE / 1000.0)))
    out_n = min(n // 2, int(round(fade_out_ms * SAMPLE_RATE / 1000.0)))
    out = list(samples)
    for i in range(in_n):
        w = 0.5 * (1.0 - math.cos(math.pi * i / max(1, in_n)))
        out[i] *= w
    for i in range(out_n):
        w = 0.5 * (1.0 - math.cos(math.pi * i / max(1, out_n)))
        out[n - 1 - i] *= w
    return out


def normalize_peak(samples: list[float], target_peak: float) -> list[float]:
    peak = max((abs(s) for s in samples), default=0.0)
    if peak <= 1e-9:
        return samples
    scale = target_peak / peak
    return [max(-0.98, min(0.98, s * scale)) for s in samples]


def synth_tone(
    duration_s: float,
    freq_hz: float,
    end_freq_hz: float | None = None,
    harmonics: tuple[tuple[float, float], ...] = ((1.0, 1.0),),
    attack_ms: float = 4.0,
    decay_rate: float = 10.0,
    fade_out_ms: float = 12.0,
) -> list[float]:
    """Synthesize a smooth decaying tone with optional pitch glide and partials."""
    n = int(round(duration_s * SAMPLE_RATE))
    f1 = freq_hz if end_freq_hz is None else end_freq_hz
    attack_n = max(1, int(round(attack_ms * SAMPLE_RATE / 1000.0)))
    buf = [0.0] * n
    phase = 0.0
    for i in range(n):
        t = i / SAMPLE_RATE
        frac = i / max(1, n - 1)
        inst_freq = freq_hz + (f1 - freq_hz) * frac
        phase += TWO_PI * inst_freq / SAMPLE_RATE
        env = math.exp(-decay_rate * t)
        if i < attack_n:
            env *= 0.5 * (1.0 - math.cos(math.pi * i / attack_n))
        val = 0.0
        for mult, amp in harmonics:
            val += amp * math.sin(phase * mult)
        buf[i] = val * env
    return apply_fade(buf, fade_in_ms=2.0, fade_out_ms=fade_out_ms)


def synth_mechanical_click(
    duration_s: float,
    body_hz: float,
    ring_hz: float,
    noise_seed: int,
    noise_mix: float = 0.28,
    decay_rate: float = 130.0,
) -> list[float]:
    """Synthesize a crisp, damped mechanical click with deterministic filtered noise."""
    n = int(round(duration_s * SAMPLE_RATE))
    rng = random.Random(noise_seed)
    buf = [0.0] * n
    lp = 0.0
    hp_prev = 0.0
    for i in range(n):
        t = i / SAMPLE_RATE
        env = math.exp(-decay_rate * t)
        # Deterministic band-shaped noise burst for crisp mechanical texture.
        raw = rng.uniform(-1.0, 1.0)
        lp = 0.65 * lp + 0.35 * raw
        band = lp - hp_prev
        hp_prev = lp * 0.6
        tone = (
            0.55 * math.sin(TWO_PI * body_hz * t) * math.exp(-decay_rate * 0.75 * t)
            + 0.45 * math.sin(TWO_PI * ring_hz * t) * math.exp(-decay_rate * 1.2 * t)
        )
        buf[i] = (tone + noise_mix * band) * env
    return apply_fade(buf, fade_in_ms=1.0, fade_out_ms=6.0)


def cue_trip_start() -> list[float]:
    """Crisp classic meter flag-drop click followed by a soft ascending chime."""
    buf = make_buffer(0.32)
    click = synth_mechanical_click(
        duration_s=0.028, body_hz=620.0, ring_hz=2350.0, noise_seed=101, noise_mix=0.35, decay_rate=140.0
    )
    note1 = synth_tone(
        duration_s=0.14,
        freq_hz=523.25,  # C5
        harmonics=((1.0, 1.0), (2.0, 0.22), (3.0, 0.06)),
        attack_ms=4.0,
        decay_rate=14.0,
        fade_out_ms=18.0,
    )
    note2 = synth_tone(
        duration_s=0.22,
        freq_hz=783.99,  # G5
        harmonics=((1.0, 1.0), (2.0, 0.20), (3.0, 0.05)),
        attack_ms=4.0,
        decay_rate=10.5,
        fade_out_ms=26.0,
    )
    mix_into(buf, click, 0.002, gain=0.85)
    mix_into(buf, note1, 0.036, gain=0.75)
    mix_into(buf, note2, 0.105, gain=0.90)
    return normalize_peak(apply_fade(buf, fade_in_ms=1.5, fade_out_ms=20.0), target_peak=0.45)


def cue_trip_resume() -> list[float]:
    """Light double-pip confirmation distinct from fresh flag-drop start."""
    buf = make_buffer(0.22)
    pip1 = synth_tone(
        duration_s=0.075,
        freq_hz=659.25,  # E5
        harmonics=((1.0, 1.0), (2.0, 0.15)),
        attack_ms=3.5,
        decay_rate=26.0,
        fade_out_ms=14.0,
    )
    pip2 = synth_tone(
        duration_s=0.11,
        freq_hz=880.00,  # A5
        harmonics=((1.0, 1.0), (2.0, 0.15)),
        attack_ms=3.5,
        decay_rate=20.0,
        fade_out_ms=18.0,
    )
    mix_into(buf, pip1, 0.004, gain=0.80)
    mix_into(buf, pip2, 0.090, gain=0.95)
    return normalize_peak(apply_fade(buf, fade_in_ms=2.0, fade_out_ms=16.0), target_peak=0.40)


def cue_trip_stop() -> list[float]:
    """Gentle descending two-note completion chime."""
    buf = make_buffer(0.35)
    note1 = synth_tone(
        duration_s=0.15,
        freq_hz=783.99,  # G5
        harmonics=((1.0, 1.0), (2.0, 0.18)),
        attack_ms=5.0,
        decay_rate=13.0,
        fade_out_ms=20.0,
    )
    note2 = synth_tone(
        duration_s=0.24,
        freq_hz=523.25,  # C5
        harmonics=((1.0, 1.0), (2.0, 0.16), (3.0, 0.04)),
        attack_ms=5.0,
        decay_rate=9.5,
        fade_out_ms=30.0,
    )
    mix_into(buf, note1, 0.005, gain=0.85)
    mix_into(buf, note2, 0.105, gain=0.95)
    return normalize_peak(apply_fade(buf, fade_in_ms=2.5, fade_out_ms=24.0), target_peak=0.42)


def cue_trip_reset() -> list[float]:
    """Soft low neutral blip."""
    buf = make_buffer(0.145)
    blip = synth_tone(
        duration_s=0.135,
        freq_hz=350.0,
        end_freq_hz=265.0,
        harmonics=((1.0, 1.0), (2.0, 0.12)),
        attack_ms=5.0,
        decay_rate=19.0,
        fade_out_ms=20.0,
    )
    mix_into(buf, blip, 0.004, gain=1.0)
    return normalize_peak(apply_fade(buf, fade_in_ms=2.5, fade_out_ms=16.0), target_peak=0.35)


def cue_fare_tick() -> list[float]:
    """Very subtle mechanical meter tick."""
    buf = make_buffer(0.048)
    tick = synth_mechanical_click(
        duration_s=0.040, body_hz=440.0, ring_hz=2600.0, noise_seed=202, noise_mix=0.20, decay_rate=165.0
    )
    mix_into(buf, tick, 0.002, gain=1.0)
    return normalize_peak(apply_fade(buf, fade_in_ms=1.0, fade_out_ms=8.0), target_peak=0.22)


def cue_surcharge() -> list[float]:
    """Distinct soft coin/bell pip."""
    buf = make_buffer(0.24)
    ping1 = synth_tone(
        duration_s=0.16,
        freq_hz=987.77,  # B5
        harmonics=((1.0, 1.0), (2.0, 0.25), (3.01, 0.10)),
        attack_ms=2.5,
        decay_rate=16.0,
        fade_out_ms=20.0,
    )
    ping2 = synth_tone(
        duration_s=0.19,
        freq_hz=1318.51,  # E6
        harmonics=((1.0, 1.0), (2.0, 0.18), (2.99, 0.08)),
        attack_ms=2.5,
        decay_rate=14.0,
        fade_out_ms=26.0,
    )
    mix_into(buf, ping1, 0.003, gain=0.78)
    mix_into(buf, ping2, 0.042, gain=0.92)
    return normalize_peak(apply_fade(buf, fade_in_ms=2.0, fade_out_ms=22.0), target_peak=0.38)


def cue_city_switch() -> list[float]:
    """Light UI selection tick."""
    buf = make_buffer(0.060)
    tap = synth_tone(
        duration_s=0.052,
        freq_hz=960.0,
        end_freq_hz=1180.0,
        harmonics=((1.0, 1.0), (2.0, 0.14)),
        attack_ms=2.0,
        decay_rate=55.0,
        fade_out_ms=12.0,
    )
    mix_into(buf, tap, 0.002, gain=1.0)
    return normalize_peak(apply_fade(buf, fade_in_ms=1.5, fade_out_ms=10.0), target_peak=0.28)


def cue_gps_lost() -> list[float]:
    """Subtle muted alert double-pip when GPS signal drops."""
    buf = make_buffer(0.27)
    pip1 = synth_tone(
        duration_s=0.095,
        freq_hz=311.13,  # Eb4
        harmonics=((1.0, 1.0), (2.0, 0.10)),
        attack_ms=5.0,
        decay_rate=22.0,
        fade_out_ms=16.0,
    )
    pip2 = synth_tone(
        duration_s=0.125,
        freq_hz=261.63,  # C4
        harmonics=((1.0, 1.0), (2.0, 0.10)),
        attack_ms=5.0,
        decay_rate=18.0,
        fade_out_ms=20.0,
    )
    mix_into(buf, pip1, 0.004, gain=0.90)
    mix_into(buf, pip2, 0.125, gain=0.95)
    return normalize_peak(apply_fade(buf, fade_in_ms=2.5, fade_out_ms=18.0), target_peak=0.36)


def cue_gps_restored() -> list[float]:
    """Soft single recovery pip when GPS signal returns."""
    buf = make_buffer(0.165)
    pip = synth_tone(
        duration_s=0.155,
        freq_hz=622.25,  # Eb5
        end_freq_hz=698.46,  # F5 gentle lift
        harmonics=((1.0, 1.0), (2.0, 0.14)),
        attack_ms=4.0,
        decay_rate=17.0,
        fade_out_ms=22.0,
    )
    mix_into(buf, pip, 0.004, gain=1.0)
    return normalize_peak(apply_fade(buf, fade_in_ms=2.5, fade_out_ms=18.0), target_peak=0.34)


CUES = {
    "sfx_trip_start": cue_trip_start,
    "sfx_trip_resume": cue_trip_resume,
    "sfx_trip_stop": cue_trip_stop,
    "sfx_trip_reset": cue_trip_reset,
    "sfx_fare_tick": cue_fare_tick,
    "sfx_surcharge": cue_surcharge,
    "sfx_city_switch": cue_city_switch,
    "sfx_gps_lost": cue_gps_lost,
    "sfx_gps_restored": cue_gps_restored,
}


def write_wav(path: Path, samples: list[float]) -> None:
    pcm = bytearray()
    for s in samples:
        clamped = max(-1.0, min(1.0, s))
        pcm.extend(struct.pack("<h", int(round(clamped * 32767.0))))
    with wave.open(str(path), "wb") as wf:
        wf.setnchannels(1)
        wf.setsampwidth(2)
        wf.setframerate(SAMPLE_RATE)
        wf.writeframes(bytes(pcm))


def encode_ogg_opus(wav_path: Path, ogg_path: Path, ffmpeg_bin: str) -> None:
    cmd = [
        ffmpeg_bin,
        "-y",
        "-loglevel",
        "error",
        "-i",
        str(wav_path),
        "-c:a",
        "libopus",
        "-b:a",
        "48k",
        "-ac",
        "1",
        "-application",
        "audio",
        "-f",
        "ogg",
        str(ogg_path),
    ]
    subprocess.run(cmd, check=True)


def main() -> None:
    parser = argparse.ArgumentParser(description="Generate TaxiMeter sound effect assets.")
    parser.add_argument(
        "--out-dir",
        type=Path,
        default=Path(__file__).resolve().parent.parent / "app" / "src" / "main" / "res" / "raw",
        help="Target raw resources directory.",
    )
    parser.add_argument(
        "--wav",
        action="store_true",
        help="Write uncompressed PCM WAV files instead of OGG Opus.",
    )
    args = parser.parse_args()

    out_dir: Path = args.out_dir
    out_dir.mkdir(parents=True, exist_ok=True)
    ffmpeg_bin = None if args.wav else shutil.which("ffmpeg")
    if not args.wav and ffmpeg_bin is None:
        raise SystemExit("ffmpeg not found on PATH; install ffmpeg or pass --wav")

    total_bytes = 0
    with tempfile.TemporaryDirectory() as tmp:
        tmp_dir = Path(tmp)
        for name, synth_fn in CUES.items():
            samples = synth_fn()
            if ffmpeg_bin:
                wav_tmp = tmp_dir / f"{name}.wav"
                out_path = out_dir / f"{name}.ogg"
                write_wav(wav_tmp, samples)
                encode_ogg_opus(wav_tmp, out_path, ffmpeg_bin)
            else:
                out_path = out_dir / f"{name}.wav"
                write_wav(out_path, samples)
            size = out_path.stat().st_size
            total_bytes += size
            duration_ms = int(round(len(samples) / SAMPLE_RATE * 1000))
            print(f"  {out_path.name:24s}  {duration_ms:4d} ms  {size:6d} bytes")

    print(f"Generated {len(CUES)} cues in {out_dir} ({total_bytes / 1024.0:.1f} KB total)")


if __name__ == "__main__":
    main()
