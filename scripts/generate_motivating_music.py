"""Genera 10 pistas instrumentales motivadoras y alegres 100 % originales (CC0 1.0 Universal)
en formato `.ogg` mono 22,050 Hz 48 kbps (~240–290 KB c/u) con fade-in/fade-out limpio para bucle.
Cero copyright, cero cláusulas NC/SA, 100 % aptas para distribución comercial en Google Play.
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
DURATION_SEC = 44.0

# (raw_name, title, bpm, root_midi, scale_offsets, progression_degrees, mood, seed)
TRACKS = [
    ("bg_mot_01_amanecer", "Amanecer en e4", 108, 60, [0, 2, 4, 5, 7, 9, 11], [0, 4, 5, 3], "Alegre", 101),
    ("bg_mot_02_valle_verde", "Valle Verde", 102, 67, [0, 2, 4, 5, 7, 9, 11], [0, 3, 4, 0], "Optimista", 102),
    ("bg_mot_03_torre_dorada", "Torre Dorada", 116, 65, [0, 2, 4, 5, 7, 9, 11], [0, 5, 3, 4], "Energía", 103),
    ("bg_mot_04_brisa_real", "Brisa Real", 96, 62, [0, 2, 4, 5, 7, 9, 11], [3, 4, 0, 5], "Enfoque", 104),
    ("bg_mot_05_caballo_agil", "Caballo Ágil", 122, 69, [0, 2, 4, 5, 7, 9, 11], [0, 4, 2, 5], "Dinámica", 105),
    ("bg_mot_06_camino_maestro", "Camino al Maestro", 112, 58, [0, 2, 4, 5, 7, 9, 11], [0, 3, 5, 4], "Motivadora", 106),
    ("bg_mot_07_chispas_tacticas", "Chispas Tácticas", 126, 63, [0, 2, 4, 5, 7, 9, 11], [0, 4, 3, 4], "Victoria", 107),
    ("bg_mot_08_horarios_de_sol", "Horizonte de Sol", 100, 64, [0, 2, 4, 5, 7, 9, 11], [5, 3, 0, 4], "Calma feliz", 108),
    ("bg_mot_09_dino_aventura", "Dino Aventura", 118, 60, [0, 2, 4, 5, 7, 9, 11], [0, 2, 3, 4], "Juguetona", 109),
    ("bg_mot_10_marcha_final", "Marcha de Campeones", 120, 67, [0, 2, 4, 5, 7, 9, 11], [0, 5, 3, 4], "Triunfal", 110),
]

TWO_PI = 2.0 * math.pi


def midi_to_hz(m):
    return 440.0 * (2.0 ** ((m - 69.0) / 12.0))


def add_tone(buf, start_s, dur_s, freq, amp, kind="marimba"):
    n_start = int(start_s * SR)
    n_len = int(dur_s * SR)
    n_end = min(len(buf), n_start + n_len)
    if n_start >= len(buf) or n_len <= 0:
        return
    if kind == "marimba":
        attack = max(1, int(0.008 * SR))
        decay = 4.2 / dur_s
        for i in range(n_start, n_end):
            k = i - n_start
            t = k / SR
            env = (k / attack) if k < attack else math.exp(-decay * (t - 0.008))
            ph = TWO_PI * freq * t
            val = math.sin(ph) * 0.72 + math.sin(ph * 2.0) * 0.22 * math.exp(-6.0 * t) + math.sin(ph * 3.0) * 0.06 * math.exp(-10.0 * t)
            buf[i] += val * amp * env
    elif kind == "pad":
        attack = max(1, int(0.18 * SR))
        release = max(1, int(0.28 * SR))
        for i in range(n_start, n_end):
            k = i - n_start
            t = k / SR
            env = 1.0
            if k < attack:
                env = k / attack
            elif k > n_len - release:
                env = max(0.0, (n_len - k) / release)
            ph1 = TWO_PI * freq * t
            ph2 = TWO_PI * (freq * 1.003) * t
            val = (math.sin(ph1) + math.sin(ph2)) * 0.42 + math.sin(ph1 * 0.5) * 0.16
            buf[i] += val * amp * env
    elif kind == "bass":
        attack = max(1, int(0.012 * SR))
        decay = 3.2 / dur_s
        for i in range(n_start, n_end):
            k = i - n_start
            t = k / SR
            env = (k / attack) if k < attack else math.exp(-decay * (t - 0.012))
            ph = TWO_PI * freq * t
            val = math.sin(ph) * 0.85 + math.sin(ph * 2.0) * 0.15 * math.exp(-5.0 * t)
            buf[i] += val * amp * env


def add_shaker(buf, start_s, amp, rng):
    n_start = int(start_s * SR)
    n_len = int(0.032 * SR)
    n_end = min(len(buf), n_start + n_len)
    prev = 0.0
    for i in range(n_start, n_end):
        k = i - n_start
        env = math.sin(math.pi * k / n_len)
        raw = rng.uniform(-1.0, 1.0)
        hp = raw - prev * 0.72
        prev = raw
        buf[i] += hp * amp * env


def render_track(raw_name, bpm, root_midi, scale, prog, seed):
    rng = random.Random(seed)
    n_total = int(DURATION_SEC * SR)
    buf = [0.0] * n_total
    beat_s = 60.0 / bpm
    bar_s = beat_s * 4.0
    n_bars = int(DURATION_SEC / bar_s) + 1

    # Motivo melódico alegre de 2 compases (índices pentatónicos sobre escala mayor)
    pento = [0, 1, 2, 4, 5, 7, 8, 9]
    motif = []
    cur = rng.choice([2, 3, 4])
    for step in range(8):
        if step in (3, 7) and rng.random() < 0.35:
            motif.append(None)
        else:
            delta = rng.choice([-2, -1, 0, 1, 1, 2])
            cur = max(0, min(len(pento) - 1, cur + delta))
            motif.append(pento[cur])

    def degree_midi(deg, octave_shift=0):
        octv, rem = divmod(deg, len(scale))
        return root_midi + (octv + octave_shift) * 12 + scale[rem]

    for bar in range(n_bars):
        t_bar = bar * bar_s
        if t_bar >= DURATION_SEC:
            break
        deg = prog[bar % len(prog)]
        chord = [degree_midi(deg, -1), degree_midi(deg + 2, -1), degree_midi(deg + 4, -1)]
        # Pad cálido de fondo
        for cm in chord:
            add_tone(buf, t_bar, bar_s * 0.98, midi_to_hz(cm), 0.065, kind="pad")
        # Bajo suave en negras/blancas
        add_tone(buf, t_bar, beat_s * 1.9, midi_to_hz(degree_midi(deg, -2)), 0.16, kind="bass")
        add_tone(buf, t_bar + beat_s * 2.0, beat_s * 1.85, midi_to_hz(degree_midi(deg + 4, -2)), 0.12, kind="bass")
        # Arpegio alegre tipo marimba/kalimba en corcheas
        arp = [degree_midi(deg, 0), degree_midi(deg + 2, 0), degree_midi(deg + 4, 0), degree_midi(deg + 2, 0)]
        for eighth in range(8):
            ta = t_bar + eighth * (beat_s * 0.5)
            if ta >= DURATION_SEC:
                break
            am = arp[eighth % len(arp)]
            add_tone(buf, ta, beat_s * 0.58, midi_to_hz(am), 0.11 if eighth % 2 == 0 else 0.075, kind="marimba")
            if eighth % 2 == 1:
                add_shaker(buf, ta, 0.028, rng)
        # Melodía principal con pequeña variación cada 4 compases
        mel_offset = 0 if (bar // 4) % 2 == 0 else 1
        for beat in range(4):
            tm = t_bar + beat * beat_s
            if tm >= DURATION_SEC:
                break
            note_deg = motif[(bar % 2) * 4 + beat]
            if note_deg is not None and bar >= 1:
                nm = degree_midi(note_deg + mel_offset, 0)
                add_tone(buf, tm, beat_s * 0.92, midi_to_hz(nm), 0.18, kind="marimba")

    # Echo suave (reverb ligero de sala)
    delay_samples = int(beat_s * 0.5 * SR)
    for i in range(delay_samples, n_total):
        buf[i] += buf[i - delay_samples] * 0.22

    # Fade-in 1.2 s y fade-out 2.0 s para bucle limpio
    fi = int(1.2 * SR)
    fo = int(2.0 * SR)
    for i in range(min(fi, n_total)):
        buf[i] *= (i / float(fi))
    for i in range(min(fo, n_total)):
        buf[n_total - 1 - i] *= (i / float(fo))

    peak = max(abs(x) for x in buf) or 1.0
    scale_pcm = (32767.0 * 0.63) / peak  # -4 dBFS sin clipping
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
    for raw_name, title, bpm, root, scale, prog, mood, seed in TRACKS:
        sz, sha = render_track(raw_name, bpm, root, scale, prog, seed)
        total += sz
        print(f"{raw_name}.ogg | {title} | {bpm} BPM | {mood} | {sz} B ({sz/1024:.1f} KiB) | {sha[:16]}")
    print(f"TOTAL_BYTES={total} ({total/1024/1024:.2f} MiB)")
