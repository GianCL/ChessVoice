"""Genera 10 nuevas pistas instrumentales alegres y modernas 100 % originales
(CC0 1.0 Universal, aptas para Google Play) en `.ogg` mono 22,050 Hz 48 kbps con fade limpio
para bucle: synthwave, electropop, arcade/chiptune, lo-fi enfoque, piano moderno, cuerdas
modernas, ambient épico suave, tropical ligero, house luminoso y funk digital.
"""
import hashlib
import math
import os
import random
import subprocess
import wave
from array import array

OUT_DIR = r"E:\Proyectos\ChessVoice-AUT27\app\src\main\res\raw"
SR = 22050
DURATION_SEC = 40.0
TWO_PI = 2.0 * math.pi

# (raw_name, group, title, style, bpm, root_midi, prog_degrees, seed)
TRACKS = [
    ("bg_v82_01_starlight_synth", "Synth & Pop", "Pulso Estelar", "Synthwave", 118, 57, [0, 5, 3, 4], 8201),
    ("bg_v82_02_solar_pop", "Synth & Pop", "Brillo Solar", "Electropop", 122, 60, [0, 4, 5, 3], 8202),
    ("bg_v82_03_pixel_knight", "Arcade", "Caballo Pixel", "Arcade / Chiptune", 130, 62, [0, 3, 4, 0], 8203),
    ("bg_v82_04_turbo_bishop", "Arcade", "Alfil Turbo", "Chiptune melódico", 126, 65, [0, 5, 4, 3], 8204),
    ("bg_v82_05_velvet_lofi", "Enfoque", "Lo-Fi de Estudio", "Lo-fi enfoque", 92, 55, [5, 3, 0, 4], 8205),
    ("bg_v82_06_modern_piano", "Enfoque", "Piano Moderno", "Piano contemporáneo", 104, 60, [0, 5, 2, 4], 8206),
    ("bg_v82_07_glass_strings", "Épico & Cuerdas", "Cuerdas de Cristal", "Cuerdas modernas", 108, 62, [0, 4, 3, 5], 8207),
    ("bg_v82_08_royal_horizon", "Épico & Cuerdas", "Horizonte Real", "Ambient épico suave", 98, 58, [0, 3, 5, 4], 8208),
    ("bg_v82_09_island_breeze", "Ritmo", "Brisa Tropical", "Tropical ligero", 114, 64, [0, 4, 5, 3], 8209),
    ("bg_v82_10_digital_groove", "Ritmo", "Groove Digital", "Funk electrónico", 116, 55, [0, 2, 3, 4], 8210),
]
MAJOR_SCALE = [0, 2, 4, 5, 7, 9, 11]


def midi_to_hz(m):
    return 440.0 * (2.0 ** ((m - 69.0) / 12.0))


def add_kick(buf, start_s, amp):
    n0 = int(start_s * SR)
    n1 = min(len(buf), n0 + int(0.15 * SR))
    phase = 0.0
    for i in range(n0, n1):
        t = (i - n0) / SR
        f = 48.0 + 110.0 * math.exp(-34.0 * t)
        phase += TWO_PI * f / SR
        buf[i] += math.sin(phase) * amp * math.exp(-15.0 * t)


def add_hat(buf, start_s, amp, rng, open_hat=False):
    n0 = int(start_s * SR)
    n1 = min(len(buf), n0 + int((0.08 if open_hat else 0.026) * SR))
    prev = 0.0
    for i in range(n0, n1):
        t = (i - n0) / SR
        raw = rng.uniform(-1.0, 1.0)
        hp = raw - prev * 0.85
        prev = raw
        buf[i] += hp * amp * math.exp(-(24.0 if open_hat else 68.0) * t)


def add_snare(buf, start_s, amp, rng):
    n0 = int(start_s * SR)
    n1 = min(len(buf), n0 + int(0.10 * SR))
    prev = 0.0
    for i in range(n0, n1):
        t = (i - n0) / SR
        raw = rng.uniform(-1.0, 1.0)
        bp = raw - prev * 0.55
        prev = raw
        body = math.sin(TWO_PI * 195.0 * t) * 0.4
        buf[i] += (bp * 0.6 + body) * amp * math.exp(-28.0 * t)


def add_pad(buf, start_s, dur_s, freq, amp, beat_s, timbre="synth"):
    n0 = int(start_s * SR)
    nlen = int(dur_s * SR)
    n1 = min(len(buf), n0 + nlen)
    att = max(1, int((0.14 if timbre in ("strings", "ambient") else 0.06) * SR))
    rel = max(1, int(0.18 * SR))
    for i in range(n0, n1):
        k = i - n0
        t = k / SR
        env = (k / att) if k < att else (max(0.0, (nlen - k) / rel) if k > nlen - rel else 1.0)
        sc = 1.0 if timbre in ("strings", "ambient", "piano") else (0.62 + 0.38 * min(1.0, ((t % beat_s) / beat_s) * 2.4))
        ph = TWO_PI * freq * t
        ph2 = TWO_PI * (freq * 1.003) * t
        if timbre == "strings":
            vib = 1.0 + 0.0025 * math.sin(TWO_PI * 5.2 * t)
            val = math.sin(ph * vib) * 0.52 + math.sin(ph2 * 2.0) * 0.24 + math.sin(ph * 3.0) * 0.12
        elif timbre == "ambient":
            val = math.sin(ph) * 0.62 + math.sin(ph2) * 0.38
        else:
            val = math.sin(ph) * 0.52 + math.sin(ph * 2.0) * 0.20 + math.sin(ph2) * 0.28
        buf[i] += val * amp * env * sc


def add_voice(buf, start_s, dur_s, freq, amp, timbre="pluck"):
    n0 = int(start_s * SR)
    nlen = int(dur_s * SR)
    n1 = min(len(buf), n0 + nlen)
    att = max(1, int(0.006 * SR))
    for i in range(n0, n1):
        k = i - n0
        t = k / SR
        decay = 3.2 if timbre == "piano" else (7.0 if timbre == "tropical" else 5.0)
        env = (k / att) if k < att else math.exp(-(decay / max(0.05, dur_s)) * t)
        ph = TWO_PI * freq * t
        if timbre == "chip":
            val = math.sin(ph) * 0.65 + math.sin(ph * 3.0) * 0.22 + math.sin(ph * 5.0) * 0.10
        elif timbre == "piano":
            val = math.sin(ph) * 0.72 + math.sin(ph * 2.0) * 0.20 * math.exp(-3.0 * t) + math.sin(ph * 3.0) * 0.08 * math.exp(-5.0 * t)
        elif timbre == "tropical":
            val = math.sin(ph) * 0.78 + math.sin(ph * 4.0) * 0.16 * math.exp(-16.0 * t)
        elif timbre == "funk":
            val = math.sin(ph) * 0.55 + math.sin(ph * 2.0) * 0.28 + math.sin(ph * 3.0) * 0.16 * math.exp(-6.0 * t)
        else:
            val = math.sin(ph) * 0.64 + math.sin(ph * 2.0) * 0.24 * math.exp(-4.0 * t) + math.sin(ph * 3.0) * 0.10
        buf[i] += val * amp * env


def add_bass(buf, start_s, dur_s, freq, amp):
    n0 = int(start_s * SR)
    nlen = int(dur_s * SR)
    n1 = min(len(buf), n0 + nlen)
    att = max(1, int(0.008 * SR))
    for i in range(n0, n1):
        k = i - n0
        t = k / SR
        env = (k / att) if k < att else math.exp(-(4.2 / dur_s) * t)
        ph = TWO_PI * freq * t
        buf[i] += (math.sin(ph) * 0.84 + math.sin(ph * 2.0) * 0.16 * math.exp(-6.0 * t)) * amp * env


def render_track(raw_name, style, bpm, root_midi, prog, seed):
    rng = random.Random(seed)
    n_total = int(DURATION_SEC * SR)
    buf = [0.0] * n_total
    beat_s = 60.0 / bpm
    bar_s = beat_s * 4.0
    n_bars = int(DURATION_SEC / bar_s) + 1

    sl = style.lower()
    if "chiptune" in sl or "arcade" in sl:
        timbre, has_drums, pad_t = "chip", True, "synth"
    elif "piano" in sl:
        timbre, has_drums, pad_t = "piano", False, "ambient"
    elif "cuerdas" in sl:
        timbre, has_drums, pad_t = "piano", False, "strings"
    elif "ambient" in sl:
        timbre, has_drums, pad_t = "tropical", False, "ambient"
    elif "tropical" in sl:
        timbre, has_drums, pad_t = "tropical", True, "ambient"
    elif "funk" in sl:
        timbre, has_drums, pad_t = "funk", True, "synth"
    elif "lo-fi" in sl:
        timbre, has_drums, pad_t = "piano", True, "ambient"
    else:
        timbre, has_drums, pad_t = "pluck", True, "synth"

    def deg_midi(deg, oct_shift=0):
        o, r = divmod(deg, len(MAJOR_SCALE))
        return root_midi + (o + oct_shift) * 12 + MAJOR_SCALE[r]

    pento = [0, 1, 2, 4, 5, 7, 8]
    motif = []
    cur = rng.choice([2, 3, 4])
    for step in range(8):
        if step in (2, 6) and rng.random() < 0.35:
            motif.append(None)
        else:
            cur = max(0, min(len(pento) - 1, cur + rng.choice([-2, -1, 1, 1, 2])))
            motif.append(pento[cur])

    for bar in range(n_bars):
        t_bar = bar * bar_s
        if t_bar >= DURATION_SEC:
            break
        deg = prog[bar % len(prog)]
        for cm in (deg_midi(deg, 0), deg_midi(deg + 2, 0), deg_midi(deg + 4, 0)):
            add_pad(buf, t_bar, bar_s * 0.99, midi_to_hz(cm), 0.062 if pad_t in ("strings", "ambient") else 0.052, beat_s, timbre=pad_t)

        for b in range(4):
            tb = t_bar + b * beat_s
            if tb >= DURATION_SEC:
                break
            if has_drums:
                if "lo-fi" in sl:
                    if b in (0, 2):
                        add_kick(buf, tb, 0.25)
                    if b in (1, 3):
                        add_snare(buf, tb, 0.08, rng)
                else:
                    add_kick(buf, tb, 0.22)
                    if b in (1, 3):
                        add_snare(buf, tb, 0.085, rng)
                add_hat(buf, tb + beat_s * 0.5, 0.028, rng, open_hat=(b == 3 and "lo-fi" not in sl))
            add_bass(buf, tb, beat_s * 0.78, midi_to_hz(deg_midi(deg, -2)), 0.16 if not has_drums else 0.18)

        arp = [deg_midi(deg, 1), deg_midi(deg + 2, 1), deg_midi(deg + 4, 1), deg_midi(deg + 2, 1)]
        step_div = 4 if (pad_t in ("strings", "ambient") and "tropical" not in sl) else 8
        for idx in range(step_div):
            ta = t_bar + idx * (bar_s / step_div)
            if ta >= DURATION_SEC:
                break
            add_voice(buf, ta, (bar_s / step_div) * 0.85, midi_to_hz(arp[idx % 4]), 0.058, timbre=timbre)

        if bar >= 1:
            shift = 0 if (bar // 4) % 2 == 0 else 1
            for b in range(4):
                tm = t_bar + b * beat_s
                if tm >= DURATION_SEC:
                    break
                md = motif[(bar % 2) * 4 + b]
                if md is not None:
                    add_voice(buf, tm, beat_s * 0.88, midi_to_hz(deg_midi(md + shift, 1)), 0.125, timbre=timbre)

    d_idx = int(beat_s * 0.5 * SR)
    for i in range(d_idx, n_total):
        buf[i] += buf[i - d_idx] * 0.22

    fi = int(0.8 * SR)
    fo = int(1.8 * SR)
    for i in range(min(fi, n_total)):
        buf[i] *= i / float(fi)
    for i in range(min(fo, n_total)):
        buf[n_total - 1 - i] *= i / float(fo)

    peak = max(abs(x) for x in buf) or 1.0
    scale_pcm = (32767.0 * 0.63) / peak
    pcm = array("h", (max(-32767, min(32767, int(round(x * scale_pcm)))) for x in buf))

    wav_path = os.path.join(OUT_DIR, raw_name + ".wav.tmp")
    ogg_path = os.path.join(OUT_DIR, raw_name + ".ogg")
    with wave.open(wav_path, "wb") as w:
        w.setnchannels(1)
        w.setsampwidth(2)
        w.setframerate(SR)
        w.writeframes(pcm.tobytes())
    subprocess.run(
        ["ffmpeg", "-y", "-hide_banner", "-loglevel", "error", "-i", wav_path, "-c:a", "libvorbis", "-b:a", "48k", "-ac", "1", "-ar", str(SR), ogg_path],
        check=True,
    )
    os.remove(wav_path)
    sz = os.path.getsize(ogg_path)
    sha = hashlib.sha256(open(ogg_path, "rb").read()).hexdigest()
    return sz, sha


if __name__ == "__main__":
    os.makedirs(OUT_DIR, exist_ok=True)
    total = 0
    for raw_name, group, title, style, bpm, root, prog, seed in TRACKS:
        sz, sha = render_track(raw_name, style, bpm, root, prog, seed)
        total += sz
        print(f"{raw_name}.ogg | {group} | {title} | {style} · {bpm} BPM | {sz} B ({sz/1024:.1f} KiB) | {sha[:16]}")
    print(f"TOTAL_BYTES={total} ({total/1024/1024:.2f} MiB)")
