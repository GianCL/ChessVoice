"""Genera 5 pistas instrumentales de música electrónica alegre y moderna 100 % originales
(CC0 1.0 Universal, aptas para Google Play) en `.ogg` mono 22,050 Hz 56 kbps con fade limpio
para bucle: synthwave ligero, electropop suave, chiptune/arcade limpio, lo-fi electrónico
y beat de enfoque.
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
DURATION_SEC = 48.0
TWO_PI = 2.0 * math.pi

# (raw_name, title, style, bpm, root_midi, prog_degrees, seed)
TRACKS = [
    ("bg_elec_01_synth_pulse", "Pulso Synthwave", "Synthwave ligero", 116, 57, [0, 5, 3, 4], 201),
    ("bg_elec_02_neon_pop", "Neón Electropop", "Electropop suave", 122, 60, [0, 4, 5, 3], 202),
    ("bg_elec_03_arcade_quest", "Arcade Quest", "Chiptune / Arcade", 128, 62, [0, 3, 4, 0], 203),
    ("bg_elec_04_lofi_circuit", "Circuito Lo-Fi", "Lo-fi electrónico", 94, 55, [5, 3, 0, 4], 204),
    ("bg_elec_05_focus_beat", "Beat de Enfoque", "Electrónica minimal", 112, 64, [0, 2, 5, 3], 205),
]
MAJOR_SCALE = [0, 2, 4, 5, 7, 9, 11]


def midi_to_hz(m):
    return 440.0 * (2.0 ** ((m - 69.0) / 12.0))


def add_kick(buf, start_s, amp):
    n0 = int(start_s * SR)
    nlen = int(0.16 * SR)
    n1 = min(len(buf), n0 + nlen)
    phase = 0.0
    for i in range(n0, n1):
        t = (i - n0) / SR
        f = 48.0 + 115.0 * math.exp(-34.0 * t)
        phase += TWO_PI * f / SR
        env = math.exp(-14.0 * t)
        buf[i] += math.sin(phase) * amp * env


def add_hat(buf, start_s, amp, rng, open_hat=False):
    n0 = int(start_s * SR)
    nlen = int((0.085 if open_hat else 0.028) * SR)
    n1 = min(len(buf), n0 + nlen)
    prev = 0.0
    for i in range(n0, n1):
        k = i - n0
        t = k / SR
        raw = rng.uniform(-1.0, 1.0)
        hp = raw - prev * 0.85
        prev = raw
        env = math.exp(-(24.0 if open_hat else 68.0) * t)
        buf[i] += hp * amp * env


def add_snare(buf, start_s, amp, rng):
    n0 = int(start_s * SR)
    nlen = int(0.11 * SR)
    n1 = min(len(buf), n0 + nlen)
    prev = 0.0
    for i in range(n0, n1):
        t = (i - n0) / SR
        raw = rng.uniform(-1.0, 1.0)
        bp = raw - prev * 0.55
        prev = raw
        body = math.sin(TWO_PI * 190.0 * t) * 0.4
        env = math.exp(-26.0 * t)
        buf[i] += (bp * 0.6 + body) * amp * env


def add_synth_pad(buf, start_s, dur_s, freq, amp, beat_s, warm=False):
    n0 = int(start_s * SR)
    nlen = int(dur_s * SR)
    n1 = min(len(buf), n0 + nlen)
    att = max(1, int(0.06 * SR))
    rel = max(1, int(0.12 * SR))
    for i in range(n0, n1):
        k = i - n0
        t = k / SR
        env = 1.0
        if k < att:
            env = k / att
        elif k > nlen - rel:
            env = max(0.0, (nlen - k) / rel)
        # Sidechain pump suave en cada negra
        bp = (t % beat_s) / beat_s
        sc = 0.58 + 0.42 * min(1.0, bp * 2.4)
        ph = TWO_PI * freq * t
        ph2 = TWO_PI * (freq * 1.004) * t
        if warm:
            val = (math.sin(ph) * 0.55 + math.sin(ph2) * 0.35 + math.sin(ph * 2.0) * 0.10)
        else:
            # Saw filtrado suave por armónicos
            val = (
                math.sin(ph) * 0.48
                + math.sin(ph * 2.0) * 0.22
                + math.sin(ph * 3.0) * 0.11
                + math.sin(ph2) * 0.26
            )
        buf[i] += val * amp * env * sc


def add_lead(buf, start_s, dur_s, freq, amp, mode="pluck"):
    n0 = int(start_s * SR)
    nlen = int(dur_s * SR)
    n1 = min(len(buf), n0 + nlen)
    att = max(1, int(0.006 * SR))
    for i in range(n0, n1):
        k = i - n0
        t = k / SR
        env = (k / att) if k < att else math.exp(-(5.5 / dur_s) * t)
        ph = TWO_PI * freq * t
        if mode == "chip":
            # Onda cuadrada filtrada suave (3 armónicos impares)
            val = math.sin(ph) * 0.65 + math.sin(ph * 3.0) * 0.22 + math.sin(ph * 5.0) * 0.10
        elif mode == "lofi":
            val = math.sin(ph) * 0.80 + math.sin(ph * 2.0) * 0.16 * math.exp(-7.0 * t)
        else:
            val = math.sin(ph) * 0.62 + math.sin(ph * 2.0) * 0.26 * math.exp(-4.0 * t) + math.sin(ph * 3.0) * 0.12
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
        val = math.sin(ph) * 0.82 + math.sin(ph * 2.0) * 0.18 * math.exp(-6.0 * t)
        buf[i] += val * amp * env


def render_track(raw_name, style, bpm, root_midi, prog, seed):
    rng = random.Random(seed)
    n_total = int(DURATION_SEC * SR)
    buf = [0.0] * n_total
    beat_s = 60.0 / bpm
    bar_s = beat_s * 4.0
    n_bars = int(DURATION_SEC / bar_s) + 1

    is_chip = "Chiptune" in style
    is_lofi = "Lo-fi" in style
    is_minimal = "minimal" in style
    lead_mode = "chip" if is_chip else ("lofi" if is_lofi else "pluck")

    def deg_midi(deg, oct_shift=0):
        o, r = divmod(deg, len(MAJOR_SCALE))
        return root_midi + (o + oct_shift) * 12 + MAJOR_SCALE[r]

    pento = [0, 1, 2, 4, 5, 7, 8]
    motif = []
    cur = rng.choice([2, 3, 4])
    for step in range(8):
        if step in (2, 6) and rng.random() < (0.5 if is_lofi else 0.25):
            motif.append(None)
        else:
            cur = max(0, min(len(pento) - 1, cur + rng.choice([-2, -1, 1, 1, 2])))
            motif.append(pento[cur])

    for bar in range(n_bars):
        t_bar = bar * bar_s
        if t_bar >= DURATION_SEC:
            break
        deg = prog[bar % len(prog)]
        # Acordes synth cálidos con sidechain
        for cm in (deg_midi(deg, 0), deg_midi(deg + 2, 0), deg_midi(deg + 4, 0)):
            add_synth_pad(buf, t_bar, bar_s * 0.99, midi_to_hz(cm), 0.055 if not is_lofi else 0.068, beat_s, warm=is_lofi or is_minimal)

        # Batería electrónica limpia
        for b in range(4):
            tb = t_bar + b * beat_s
            if tb >= DURATION_SEC:
                break
            if is_lofi:
                if b in (0, 2):
                    add_kick(buf, tb, 0.28)
                if b in (1, 3):
                    add_snare(buf, tb, 0.085, rng)
            else:
                add_kick(buf, tb, 0.25 if not is_minimal else 0.20)
                if b in (1, 3):
                    add_snare(buf, tb, 0.095 if not is_minimal else 0.055, rng)
            # Offbeat hi-hat
            add_hat(buf, tb + beat_s * 0.5, 0.032 if not is_minimal else 0.022, rng, open_hat=(b == 3 and not is_lofi))
            # Bass line en pulso/corchea
            add_bass(buf, tb, beat_s * 0.72, midi_to_hz(deg_midi(deg, -2)), 0.19)
            if not is_lofi:
                add_bass(buf, tb + beat_s * 0.5, beat_s * 0.38, midi_to_hz(deg_midi(deg + (4 if b % 2 else 0), -2)), 0.11)

        # Arpegio electrónico alegre
        arp = [deg_midi(deg, 1), deg_midi(deg + 2, 1), deg_midi(deg + 4, 1), deg_midi(deg + 2, 1)]
        for eighth in range(8):
            ta = t_bar + eighth * (beat_s * 0.5)
            if ta >= DURATION_SEC:
                break
            if is_lofi and eighth % 2 == 1:
                continue
            add_lead(buf, ta, beat_s * 0.42, midi_to_hz(arp[eighth % 4]), 0.068 if is_chip else 0.055, mode=lead_mode)

        # Melodía principal a partir del compás 2
        if bar >= 1:
            shift = 0 if (bar // 4) % 2 == 0 else 1
            for b in range(4):
                tm = t_bar + b * beat_s
                if tm >= DURATION_SEC:
                    break
                md = motif[(bar % 2) * 4 + b]
                if md is not None:
                    add_lead(buf, tm, beat_s * 0.85, midi_to_hz(deg_midi(md + shift, 1)), 0.135 if is_chip else 0.12, mode=lead_mode)

    # Eco rítmico de corchea con puntillo / corchea
    d_idx = int(beat_s * 0.5 * SR)
    for i in range(d_idx, n_total):
        buf[i] += buf[i - d_idx] * 0.24

    # Fade-in 0.8 s y fade-out 1.8 s para bucle limpio
    fi = int(0.8 * SR)
    fo = int(1.8 * SR)
    for i in range(min(fi, n_total)):
        buf[i] *= i / float(fi)
    for i in range(min(fo, n_total)):
        buf[n_total - 1 - i] *= i / float(fo)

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
        ["ffmpeg", "-y", "-hide_banner", "-loglevel", "error", "-i", wav_path, "-c:a", "libvorbis", "-b:a", "56k", "-ac", "1", "-ar", str(SR), ogg_path],
        check=True,
    )
    os.remove(wav_path)
    sz = os.path.getsize(ogg_path)
    sha = hashlib.sha256(open(ogg_path, "rb").read()).hexdigest()
    return sz, sha


if __name__ == "__main__":
    os.makedirs(OUT_DIR, exist_ok=True)
    total = 0
    for raw_name, title, style, bpm, root, prog, seed in TRACKS:
        sz, sha = render_track(raw_name, style, bpm, root, prog, seed)
        total += sz
        print(f"{raw_name}.ogg | {title} | {style} · {bpm} BPM | {sz} B ({sz/1024:.1f} KiB) | {sha[:16]}")
    print(f"TOTAL_BYTES={total} ({total/1024/1024:.2f} MiB)")
