#!/usr/bin/env python3
"""
Procedural sound-effect generator for the SpeedForce mod.

Synthesizes every sound in assets/speedforce/sounds/ from scratch (filtered
noise, crackle trains, harmonic sweeps, sub-bass, synthetic reverb) and writes
them as MONO 44.1 kHz Ogg Vorbis, which is what Minecraft needs for
positional audio.

Usage:
    python tools/gen_sounds.py [OUT_DIR] [--seed N] [--only name1,name2]

Requires numpy, scipy and soundfile (whose Windows/macOS/Linux wheels bundle
libsndfile with Vorbis support). Every sound uses its own RNG derived from the
base seed, so the output is reproducible and changing one sound does not
change the others.
"""
import argparse
import os
import sys

import numpy as np
from numpy.fft import irfft, rfft, rfftfreq
from scipy import signal
from scipy.ndimage import maximum_filter1d, minimum_filter1d, uniform_filter1d

try:
    import soundfile as sf
except ImportError:  # pragma: no cover
    sys.exit("soundfile is required: pip install soundfile numpy scipy")

SR = 44100
DEFAULT_SEED = 20240611
TARGET_PEAK_DB = -1.0
VORBIS_COMPRESSION = 0.2   # soundfile: 0 = best quality, 1 = smallest (Vorbis q ~0.8 here)
DEFAULT_OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..",
                           "src", "main", "resources", "assets", "speedforce", "sounds")


# --------------------------------------------------------------------------
# Generic helpers
# --------------------------------------------------------------------------

def nsamp(dur):
    return int(round(dur * SR))


def tvec(n):
    return np.arange(n) / SR


def db_to_lin(db):
    return 10.0 ** (db / 20.0)


def lin_to_db(x):
    return 20.0 * np.log10(max(float(x), 1e-12))


def sos_filter(x, kind, freq, order=4, zero_phase=False):
    """Causal (or zero-phase) Butterworth filter. kind: lowpass/highpass/bandpass."""
    sos = signal.butter(order, freq, btype=kind, fs=SR, output="sos")
    return signal.sosfiltfilt(sos, x) if zero_phase else signal.sosfilt(sos, x)


def fft_filter(x, lo=None, hi=None, order=4):
    """Circular, zero-phase Butterworth-magnitude filter (used for seamless loops)."""
    n = len(x)
    f = rfftfreq(n, 1.0 / SR)
    h = np.ones_like(f)
    if hi is not None:
        h *= 1.0 / np.sqrt(1.0 + (f / hi) ** (2 * order))
    if lo is not None:
        fz = np.maximum(f, 1e-6)
        h *= 1.0 / np.sqrt(1.0 + (lo / fz) ** (2 * order))
        h[0] = 0.0
    return irfft(rfft(x) * h, n=n)


def fft_gauss_band(x, fc, bw):
    """Circular narrow gaussian band-pass (centre fc, std bw Hz)."""
    n = len(x)
    f = rfftfreq(n, 1.0 / SR)
    h = np.exp(-0.5 * ((f - fc) / bw) ** 2)
    return irfft(rfft(x) * h, n=n)


def unit(x):
    m = np.max(np.abs(x))
    return x / m if m > 0 else x


def unit_rms(x):
    r = np.sqrt(np.mean(x ** 2))
    return x / r if r > 0 else x


def smooth_noise(rng, n, cutoff, circular=False):
    """Slowly varying random control signal, unit RMS."""
    z = rng.standard_normal(n)
    if circular:
        z = fft_filter(z, hi=cutoff, order=2)
    else:
        z = sos_filter(z, "lowpass", cutoff, order=2, zero_phase=True)
    return unit_rms(z)


def fade(x, fin=0.003, fout=0.03):
    x = x.copy()
    a, b = nsamp(fin), nsamp(fout)
    if a > 0:
        x[:a] *= 0.5 - 0.5 * np.cos(np.linspace(0, np.pi, a))
    if b > 0:
        x[-b:] *= 0.5 + 0.5 * np.cos(np.linspace(0, np.pi, b))
    return x


def soft_clip(x, drive):
    """tanh saturation applied to a peak-normalized signal (adds punch/density)."""
    x = unit(x)
    return np.tanh(drive * x) / np.tanh(drive)


def limit(x, reduce_db, look_ms=1.5, release_ms=25.0, circular=False):
    """Zero-latency-free (offline, look-ahead) peak limiter.

    Pulls peaks down to (peak - reduce_db) with smooth gain so transients keep
    their shape but stop eating all the headroom (raises perceived loudness).
    """
    x = unit(x)
    mode = "wrap" if circular else "nearest"
    thr = db_to_lin(-reduce_db)
    L = max(3, nsamp(look_ms / 1000.0))
    env = maximum_filter1d(np.abs(x), size=2 * L + 1, mode=mode)
    g = np.minimum(1.0, thr / np.maximum(env, 1e-9))
    R = max(3, nsamp(release_ms / 1000.0))
    g = minimum_filter1d(g, size=R, mode=mode)
    g = uniform_filter1d(g, size=R, mode=mode)
    g = uniform_filter1d(g, size=L, mode=mode)
    return x * g


def normalize(x, peak_db=-1.0):
    return unit(x) * db_to_lin(peak_db)


def place(dst, src, start, circular=False):
    """Add src into dst at sample index start (wrapping if circular)."""
    idx = start + np.arange(len(src))
    if circular:
        np.add.at(dst, idx % len(dst), src)
    else:
        ok = (idx >= 0) & (idx < len(dst))
        dst[idx[ok]] += src[ok]
    return dst


# --------------------------------------------------------------------------
# Synthesis building blocks
# --------------------------------------------------------------------------

def harm_tone(rng, f, amps, phase_jitter=True):
    """Band-limited harmonic tone following instantaneous frequency array f."""
    ph = 2.0 * np.pi * np.cumsum(f) / SR
    out = np.zeros_like(f)
    nyq_guard = 0.45 * SR
    for k, a in enumerate(amps, 1):
        mask = np.clip((nyq_guard - k * f) / 1500.0, 0.0, 1.0)
        p0 = rng.uniform(0, 2 * np.pi) if phase_jitter else 0.0
        out += a * mask * np.sin(k * ph + p0)
    return out


def saw_amps(nh, roll=1.0):
    return [1.0 / k ** roll for k in range(1, nh + 1)]


def sweep_band(rng, x, centers, bw_oct=0.5, nperseg=1024):
    """Time-varying band-pass via STFT masking. centers: per-sample Hz array."""
    n = len(x)
    hop = nperseg // 4
    f, tt, Z = signal.stft(x, fs=SR, nperseg=nperseg, noverlap=nperseg - hop)
    fc = np.interp(tt, tvec(n), centers)
    fz = np.maximum(f, 1.0)[:, None]
    mask = np.exp(-0.5 * (np.log2(fz / fc[None, :]) / bw_oct) ** 2)
    _, y = signal.istft(Z * mask, fs=SR, nperseg=nperseg, noverlap=nperseg - hop)
    y = y[:n]
    if len(y) < n:
        y = np.pad(y, (0, n - len(y)))
    return y


def click(rng, dur_ms, tau_ms, edge=3.0):
    """One sharp micro-click: decaying noise burst with a hard leading edge."""
    L = max(4, int(dur_ms * 1e-3 * SR))
    tt = np.arange(L)
    b = rng.standard_normal(L) * np.exp(-tt / (tau_ms * 1e-3 * SR))
    b[0] += edge * rng.choice([-1, 1])
    b[1] -= 0.5 * edge * np.sign(b[0])
    return b


def crackle_train(rng, n, rate, amp_env=None, dmin=0.5, dmax=6.0, circular=False,
                  cluster_prob=0.25):
    """Poisson train of electric micro-clicks. rate: scalar or per-sample (events/s)."""
    rate = np.broadcast_to(np.asarray(rate, dtype=float), (n,))
    amp_env = np.ones(n) if amp_env is None else np.broadcast_to(amp_env, (n,))
    rmax = float(rate.max())
    out = np.zeros(n)
    if rmax <= 0:
        return out
    k = rng.poisson(rmax * n / SR)
    pos = np.sort(rng.integers(0, n, k))
    pos = pos[rng.random(len(pos)) < rate[pos] / rmax]
    for p in pos:
        a = amp_env[p] * min(rng.lognormal(0.0, 0.7), 6.0)
        d = rng.uniform(dmin, dmax)
        b = click(rng, d, d / 4.0) * a
        if rng.random() < cluster_prob:   # little stuttering arc: several clicks
            m = rng.integers(2, 6)
            for _ in range(m):
                off = int(rng.uniform(0.5, 12.0) * 1e-3 * SR)
                place(out, click(rng, d, d / 4.0) * a * rng.uniform(0.3, 0.8), p + off, circular)
        place(out, b, p, circular)
    return out


def arc_burst(rng, dur=0.06, buzz_hz=None, n_clicks=None, buzz_level=0.6):
    """A single electric arc: hard crack + stuttering clicks + raspy mains-like buzz."""
    n = nsamp(dur) + nsamp(0.01)
    t = tvec(n)
    out = np.zeros(n)
    # leading crack
    place(out, click(rng, 1.2, 0.35, edge=6.0) * 1.4, 0)
    crack = sos_filter(rng.standard_normal(n), "highpass", 1800, 2) * np.exp(-t / 0.006)
    out += 0.9 * crack
    # stuttering clicks, density decaying
    n_clicks = n_clicks if n_clicks is not None else int(rng.integers(4, 12))
    for _ in range(n_clicks):
        u = rng.random() ** 1.8
        p = int(u * dur * SR)
        place(out, click(rng, rng.uniform(0.4, 3.0), 0.5) * (1.0 - u) * rng.uniform(0.3, 1.0), p)
    # buzz: band-limited saw with noise FM, hard clipped -> raspy arc
    buzz_hz = buzz_hz if buzz_hz is not None else rng.uniform(90, 190)
    fm = 1.0 + 0.08 * smooth_noise(rng, n, 400)
    bz = harm_tone(rng, np.full(n, buzz_hz) * fm, saw_amps(25, 0.9))
    bz = np.clip(2.5 * unit(bz), -1, 1)
    benv = (1 - np.exp(-t / 0.002)) * np.exp(-t / (dur / 2.5))
    gate = (smooth_noise(rng, n, 120) > -0.3).astype(float)
    gate = sos_filter(gate, "lowpass", 600, 2, zero_phase=True)
    out += buzz_level * sos_filter(bz, "highpass", 150, 2) * benv * gate
    return out


def make_ir(rng, rt, damp_hz=5000, predelay=0.012, length=None, early=6):
    """Synthetic exponentially decaying noise impulse response with HF damping."""
    L = nsamp(length if length is not None else rt * 1.1)
    t = tvec(L)
    nz = rng.standard_normal(L)
    lo = sos_filter(nz, "lowpass", damp_hz, 2)
    hi = nz - lo
    ir = lo * np.exp(-6.91 * t / rt) + 0.5 * hi * np.exp(-6.91 * t / (rt * 0.3))
    ir *= 1.0 - np.exp(-t / 0.005)
    pd = nsamp(predelay)
    ir = np.concatenate([np.zeros(pd), ir])
    for _ in range(early):
        tap = int(pd * rng.uniform(0.4, 3.5))
        if tap < len(ir):
            ir[tap] += rng.uniform(-1, 1) * 8.0 * np.std(ir[pd:pd + nsamp(0.02)] + 1e-9)
    return ir / np.sqrt(np.sum(ir ** 2))


def reverb(rng, x, rt, wet, damp_hz=5000, predelay=0.012, circular=False):
    ir = make_ir(rng, rt, damp_hz, predelay)
    if circular:
        assert len(ir) < len(x)
        y = irfft(rfft(x) * rfft(ir, n=len(x)), n=len(x))
    else:
        y = signal.fftconvolve(x, ir)[:len(x)]
    return x + wet * y


def thunder_snap(rng, n, t0, tail_rt=0.45, size=1.0):
    """Sharp electric snap / thunderclap starting at t0 seconds."""
    i0 = nsamp(t0)
    m = n - i0
    t = tvec(m)
    s = np.zeros(m)
    # 1) ultra sharp leading transient
    place(s, click(rng, 2.0, 0.5, edge=10.0) * 2.0, 0)
    # 2) bright crack body
    crack = sos_filter(rng.standard_normal(m), "highpass", 700, 2)
    s += 1.6 * crack * np.exp(-t / 0.03)
    # 3) mid "tearing" body
    tear = sos_filter(rng.standard_normal(m), "bandpass", [250, 3500], 2)
    s += 1.0 * tear * (1 - np.exp(-t / 0.002)) * np.exp(-t / 0.06)
    # 4) dense crackle cluster with decaying density
    dens = 900.0 * np.exp(-t / 0.05)
    cr = crackle_train(rng, m, dens, amp_env=np.exp(-t / 0.09), dmin=0.3, dmax=3.0)
    s += 0.55 * sos_filter(cr, "highpass", 1200, 2)
    # 5) low thump (pitch drop) + rumble
    f = 40 + 140 * np.exp(-t / 0.05)
    thump = np.sin(2 * np.pi * np.cumsum(f) / SR)
    s += 1.3 * size * thump * (1 - np.exp(-t / 0.0015)) * np.exp(-t / 0.16)
    rumble = sos_filter(rng.standard_normal(m), "lowpass", 220, 3)
    rumble = unit_rms(rumble) * (1 + 0.5 * smooth_noise(rng, m, 12))
    s += 0.35 * size * rumble * (1 - np.exp(-t / 0.01)) * np.exp(-t / 0.18)
    s = reverb(rng, s, tail_rt, 0.55, damp_hz=3500, predelay=0.008)
    out = np.zeros(n)
    out[i0:] = s
    return out


# --------------------------------------------------------------------------
# Sounds
# --------------------------------------------------------------------------

def snd_activate(rng):
    dur, t_snap = 1.6, 1.22
    n = nsamp(dur)
    t = tvec(n)
    p = np.clip(t / t_snap, 0, 1)
    pre = (t < t_snap).astype(float)
    pre = sos_filter(pre, "lowpass", 300, 2, zero_phase=True)  # de-click the cutoff
    post = np.exp(-np.maximum(t - t_snap, 0) / 0.035) * (t >= t_snap)

    # rising whine (two detuned voices + sub-octave), with vibrato and noise FM
    f = 160.0 * (4200.0 / 160.0) ** (p ** 1.7)
    vib = 1 + 0.006 * p * np.sin(2 * np.pi * (5 + 6 * p) * t) + 0.004 * smooth_noise(rng, n, 60)
    w = harm_tone(rng, f * vib, [1, 0.55, 0.35, 0.22, 0.12, 0.08])
    w += 0.7 * harm_tone(rng, f * vib * 1.006, [1, 0.4, 0.2])
    w += 0.6 * harm_tone(rng, 0.5 * f * vib, saw_amps(12, 1.1))
    w_env = (0.06 + 0.94 * p ** 1.6) * pre + post * 0.8
    whine = unit(w) * w_env

    # electric buzz bed that intensifies (raspy, clipped saw)
    bf = 70 + 110 * p ** 1.5
    bz = harm_tone(rng, bf * (1 + 0.05 * smooth_noise(rng, n, 300)), saw_amps(30, 0.9))
    bz = np.clip(2.0 * unit(bz), -1, 1)
    buzz = sos_filter(bz, "highpass", 120, 2) * (p ** 1.5) * pre * 0.35

    # sparks: crackle density grows to a frenzy before the snap
    rate = (4 + 160 * p ** 2.5) * pre
    sparks = crackle_train(rng, n, rate, amp_env=0.3 + 0.7 * p, dmin=0.4, dmax=5)
    sparks = sos_filter(sparks, "highpass", 1500, 2)
    sparks += 0.25 * sos_filter(sparks, "bandpass", [2500, 6000], 2)

    # whoosh: noise band sweeping up
    centers = 220.0 * (7500.0 / 220.0) ** (p ** 1.4)
    wh = sweep_band(rng, rng.standard_normal(n), centers, bw_oct=0.7)
    wh_env = (p ** 1.8) * pre * (1 + 0.3 * smooth_noise(rng, n, 8))
    whoosh = unit(wh) * np.clip(wh_env, 0, None)

    # sub-bass swell
    sub = np.sin(2 * np.pi * np.cumsum(32 + 28 * p) / SR) * (p ** 2) * pre

    build = 0.55 * whine + 0.3 * buzz + 0.45 * unit(sparks) * 0.8 + 0.5 * whoosh + 0.45 * sub
    build = reverb(rng, build, 0.6, 0.25, damp_hz=6000)

    snap = thunder_snap(rng, n, t_snap, tail_rt=0.5, size=1.4)
    # tame the snap's single-sample spike so its body (not just one click)
    # carries the peak, then keep the build-up clearly below it
    snap = limit(snap, 9.0)
    out = 0.32 * unit(limit(build, 3.0)) + 1.0 * unit(snap)
    out = soft_clip(out, 1.6)
    return fade(out, 0.005, 0.12)


def snd_deactivate(rng):
    dur = 1.0
    n = nsamp(dur)
    t = tvec(n)
    p = np.clip(t / 0.85, 0, 1)

    # release zap at the start
    out = np.zeros(n)
    place(out, 0.7 * arc_burst(rng, 0.07, buzz_hz=150, n_clicks=8), nsamp(0.004))

    # descending whine, sputtering out
    f = 2600.0 * (110.0 / 2600.0) ** (p ** 0.8)
    f *= 1 + 0.01 * smooth_noise(rng, n, 30)
    w = harm_tone(rng, f, [1, 0.5, 0.3, 0.18, 0.1])
    w += 0.6 * harm_tone(rng, 0.5 * f * 1.004, saw_amps(10, 1.1))
    # sputter gate: dropouts become more frequent as power dies
    g_noise = smooth_noise(rng, n, 25)
    gate = (g_noise > (-1.2 + 1.8 * p)).astype(float)
    gate = sos_filter(gate, "lowpass", 200, 2, zero_phase=True)
    gate = 0.35 + 0.65 * gate
    env = (1 - np.exp(-t / 0.01)) * (1 - p) ** 1.6
    whine = unit(w) * env * gate

    # sputtering crackles (clumpy, decaying)
    clump = np.clip(smooth_noise(rng, n, 10) + 0.3, 0, None)
    rate = (90 * np.exp(-t / 0.3) + 6) * clump
    cr = crackle_train(rng, n, rate, amp_env=np.exp(-t / 0.45), dmin=0.4, dmax=5)
    cr = sos_filter(cr, "highpass", 1300, 2)

    # descending whoosh and low hum
    centers = 5500.0 * (250.0 / 5500.0) ** (p ** 0.7)
    wh = unit(sweep_band(rng, rng.standard_normal(n), centers, bw_oct=0.6))
    wh *= np.exp(-t / 0.3) * (1 - np.exp(-t / 0.01))
    hum = np.sin(2 * np.pi * np.cumsum(90 * (35 / 90) ** p) / SR) * (1 - p) ** 1.2

    mix = out + 0.6 * whine + 0.5 * unit(cr) + 0.35 * wh + 0.35 * hum
    mix = reverb(rng, mix, 0.55, 0.3, damp_hz=5000)
    mix = soft_clip(limit(mix, 7.0), 1.5)
    return fade(mix, 0.003, 0.15)


def _gear_shift(rng, up):
    dur = 0.45
    n = nsamp(dur)
    t = tvec(n)
    T = 0.30
    p = np.clip(t / T, 0, 1)
    q = p if up else 1 - p
    f = 300.0 * (3400.0 / 300.0) ** (q ** 1.2)
    f *= 1 + 0.03 * smooth_noise(rng, n, 300)          # noisy FM -> electric grit
    w = harm_tone(rng, f, [1, 0.6, 0.4, 0.25, 0.15, 0.1, 0.06])
    w += 0.5 * harm_tone(rng, f * 0.5 * 1.01, saw_amps(14, 1.0))
    if up:
        env = (1 - np.exp(-t / 0.012)) * (0.5 + 0.5 * p) * np.exp(-np.maximum(t - T, 0) / 0.035)
    else:
        env = (1 - np.exp(-t / 0.002)) * np.exp(-t / 0.16)
    whine = unit(w) * env

    centers = (500.0 * (8500.0 / 500.0) ** q)
    wh = unit(sweep_band(rng, rng.standard_normal(n), centers, bw_oct=0.55))
    wh_env = np.sin(np.pi * np.clip(t / (T + 0.05), 0, 1)) ** 1.5
    whoosh = wh * wh_env

    rate = 220 * (p if up else (1 - p)) + 20
    cr = crackle_train(rng, n, rate, amp_env=env + 0.1, dmin=0.3, dmax=3)
    cr = sos_filter(cr, "highpass", 2000, 2)

    zap = np.zeros(n)
    zt = 0.27 if up else 0.004
    place(zap, arc_burst(rng, 0.05, buzz_hz=170 if up else 110, n_clicks=7), nsamp(zt))

    mix = 0.6 * whine + 0.45 * whoosh + 0.35 * unit(cr) + 0.7 * unit(zap)
    mix = reverb(rng, mix, 0.3, 0.25, damp_hz=6000)
    mix = soft_clip(limit(mix, 4.0), 1.6)
    return fade(mix, 0.003, 0.06)


def snd_level_up(rng):
    return _gear_shift(rng, True)


def snd_level_down(rng):
    return _gear_shift(rng, False)


def snd_run_loop(rng):
    """3.0 s seamless loop: everything is periodic over N samples."""
    N = nsamp(3.0)
    n = np.arange(N)
    t = n / SR
    cyc = lambda k: 2 * np.pi * k * n / N  # phase with k whole cycles over loop

    # electric hum: 120 Hz (360 cycles) + 120.33 Hz (361) beating, periodic PM
    hum = np.zeros(N)
    pm = 0.25 * np.sin(cyc(2)) + 0.15 * np.sin(cyc(5))
    for k in range(1, 32):
        a = 1.0 / k ** 1.15
        hum += a * np.sin(k * (cyc(360) + pm) + rng.uniform(0, 2 * np.pi))
        hum += 0.6 * a * np.sin(k * cyc(361) + rng.uniform(0, 2 * np.pi))
    hum = np.tanh(1.8 * unit(hum))
    hum = fft_filter(hum, lo=90, hi=6000, order=2)
    hum *= 1 + 0.15 * np.sin(cyc(3)) + 0.1 * smooth_noise(rng, N, 6, circular=True)

    # high-frequency sizzle with fast flutter
    sizzle = fft_filter(rng.standard_normal(N), lo=2500, hi=12000, order=3)
    flutter = np.exp(0.7 * smooth_noise(rng, N, 25, circular=True))
    sizzle = unit_rms(sizzle) * flutter

    # constant crackle bed
    bed = crackle_train(rng, N, 70, dmin=0.3, dmax=3.0, circular=True, cluster_prob=0.3)
    bed = fft_filter(bed, lo=1500, order=2)

    # random arc pops (kept away from the loop boundary)
    pops = np.zeros(N)
    times = np.sort(rng.uniform(0.18, 2.72, 8))
    for pt in times:
        a = rng.uniform(0.45, 1.0)
        place(pops, a * arc_burst(rng, rng.uniform(0.03, 0.08)), nsamp(pt), circular=True)
    pops = fft_filter(pops, lo=120, order=2)

    # low energy rumble
    rum = fft_filter(rng.standard_normal(N), lo=30, hi=140, order=3)
    rum = unit_rms(rum) * (1 + 0.3 * np.sin(cyc(2) + 1.0))
    sub = np.sin(cyc(180))  # 60 Hz

    mix = (0.55 * unit_rms(hum) + 0.30 * sizzle + 0.35 * unit_rms(bed) +
           0.25 * rum + 0.15 * sub)
    mix = mix / np.max(np.abs(mix)) * 0.55
    mix += 0.75 * unit(pops)
    mix = reverb(rng, mix, 0.35, 0.3, damp_hz=5000, circular=True)
    mix = soft_clip(limit(mix, 6.0, circular=True), 1.4)
    return mix  # no fades: loop is circular by construction


def snd_wind_loop(rng):
    N = nsamp(3.0)
    n = np.arange(N)
    cyc = lambda k: 2 * np.pi * k * n / N
    base = rng.standard_normal(N)

    # moving spectral body: overlapping bands with periodic gain LFOs
    centers = [180, 340, 650, 1200, 2200, 3900, 6800]
    weights = [1.0, 1.0, 0.9, 0.75, 0.55, 0.38, 0.25]
    ks = [1, 2, 1, 3, 2, 1, 2]
    body = np.zeros(N)
    for c, wgt, k in zip(centers, weights, ks):
        b = fft_filter(base, lo=c / 1.45, hi=c * 1.45, order=2)
        g = 0.55 + 0.45 * np.sin(cyc(k) + rng.uniform(0, 2 * np.pi))
        body += wgt * unit_rms(b) * g
    turb = np.exp(0.35 * smooth_noise(rng, N, 4, circular=True))
    body *= turb

    # whistling resonances
    whistle = np.zeros(N)
    for fc, k in ((880, 1), (1550, 2), (2600, 3)):
        wv = fft_gauss_band(rng.standard_normal(N), fc, 35)
        g = np.clip(np.sin(cyc(k) + rng.uniform(0, 2 * np.pi)), 0, None) ** 2
        whistle += unit_rms(wv) * g

    # air tearing: fluttering high band
    tear = fft_filter(rng.standard_normal(N), lo=4500, hi=14000, order=2)
    tear = unit_rms(tear) * np.exp(0.6 * smooth_noise(rng, N, 18, circular=True))

    # low rumble (buffeting)
    rum = fft_filter(rng.standard_normal(N), lo=25, hi=110, order=3)
    rum = unit_rms(rum) * np.exp(0.4 * smooth_noise(rng, N, 1.5, circular=True))

    mix = 1.0 * unit_rms(body) + 0.12 * whistle + 0.22 * tear + 0.55 * rum
    mix = soft_clip(mix, 1.3)
    return mix


def snd_crackle1(rng):
    """Single sharp arc snap with ringing and a few after-clicks."""
    n = nsamp(0.30)
    t = tvec(n)
    out = np.zeros(n)
    i0 = nsamp(0.003)
    s = np.zeros(n - i0)
    ts = tvec(len(s))
    place(s, click(rng, 1.0, 0.25, edge=8.0) * 2.0, 0)
    crack = sos_filter(rng.standard_normal(len(s)), "highpass", 2000, 2) * np.exp(-ts / 0.007)
    b, a = signal.iirpeak(3300, 6, fs=SR)
    ring = signal.lfilter(b, a, crack) * 2.5
    s += 1.2 * crack + ring
    for dt, amp in ((0.028, 0.6), (0.047, 0.4), (0.083, 0.3), (0.12, 0.15)):
        place(s, click(rng, 2.0, 0.6, edge=4.0) * amp, nsamp(dt))
    s += 0.4 * np.sin(2 * np.pi * np.cumsum(90 + 200 * np.exp(-ts / 0.01)) / SR) * np.exp(-ts / 0.025)
    out[i0:] = s
    out = reverb(rng, out, 0.28, 0.35, damp_hz=6000, predelay=0.006)
    out = soft_clip(limit(out, 14.0), 1.8)
    return fade(out, 0.001, 0.05)


def snd_crackle2(rng):
    """Buzzy fluttering zap."""
    n = nsamp(0.26)
    t = tvec(n)
    out = np.zeros(n)
    i0 = nsamp(0.003)
    place(out, arc_burst(rng, 0.13, buzz_hz=135, n_clicks=10, buzz_level=1.2), i0)
    # extra rapid on/off flutter on a bright buzz
    m = n - i0
    tm = tvec(m)
    bz = harm_tone(rng, 270 * (1 + 0.06 * smooth_noise(rng, m, 500)), saw_amps(20, 0.8))
    bz = np.clip(3 * unit(bz), -1, 1)
    flut = (np.sin(2 * np.pi * 38 * tm + rng.uniform(0, 6)) + 0.6 * smooth_noise(rng, m, 150)) > 0
    flut = sos_filter(flut.astype(float), "lowpass", 900, 2, zero_phase=True)
    seg = sos_filter(bz, "highpass", 300, 2) * flut * np.exp(-tm / 0.05) * (1 - np.exp(-tm / 0.001))
    out[i0:] += 0.6 * seg
    out = reverb(rng, out, 0.22, 0.3, damp_hz=7000, predelay=0.005)
    out = soft_clip(limit(out, 7.0), 2.0)
    return fade(out, 0.001, 0.04)


def snd_crackle3(rng):
    """Crackling cluster with a low thump and sizzling tail."""
    n = nsamp(0.40)
    t = tvec(n)
    out = np.zeros(n)
    i0 = nsamp(0.003)
    m = n - i0
    tm = tvec(m)
    s = np.zeros(m)
    place(s, click(rng, 1.5, 0.4, edge=7.0) * 1.6, 0)
    dens = 700 * np.exp(-tm / 0.07)
    cr = crackle_train(rng, m, dens, amp_env=np.exp(-tm / 0.1), dmin=0.3, dmax=4.0, cluster_prob=0.4)
    s += 1.0 * sos_filter(cr, "highpass", 900, 2)
    s += 0.8 * np.sin(2 * np.pi * np.cumsum(55 + 110 * np.exp(-tm / 0.015)) / SR) * \
        (1 - np.exp(-tm / 0.001)) * np.exp(-tm / 0.04)
    siz = sos_filter(rng.standard_normal(m), "bandpass", [3000, 9000], 2)
    s += 0.35 * siz * np.exp(-tm / 0.06) * (1 + 0.8 * smooth_noise(rng, m, 60))
    out[i0:] = s
    out = reverb(rng, out, 0.32, 0.35, damp_hz=5500, predelay=0.007)
    out = soft_clip(limit(out, 8.0), 1.7)
    return fade(out, 0.001, 0.06)


def snd_sonic_boom(rng):
    dur = 2.0
    n = nsamp(dur)
    t = tvec(n)
    t0 = 0.02
    i0 = nsamp(t0)
    m = n - i0
    tm = tvec(m)
    s = np.zeros(m)

    # N-wave: the classic double "ba-BOOM" pressure signature
    D = 0.16
    nw = np.where(tm < D, 1 - 2 * tm / D, 0.0)
    nw = sos_filter(nw, "lowpass", 2500, 2)
    s += 1.0 * nw

    # sub thump (pitch drop) and a second body
    f = 26 + 60 * np.exp(-tm / 0.12)
    s += 1.5 * np.sin(2 * np.pi * np.cumsum(f) / SR) * (1 - np.exp(-tm / 0.003)) * np.exp(-tm / 0.38)
    f2 = 45 + 90 * np.exp(-tm / 0.06)
    s += 0.7 * np.sin(2 * np.pi * np.cumsum(f2) / SR) * (1 - np.exp(-tm / 0.002)) * np.exp(-tm / 0.15)

    # cracks at both N-wave edges
    for dt, amp in ((0.0, 1.6), (D, 1.1)):
        k = nsamp(dt)
        L = m - k
        tl = tvec(L)
        c = sos_filter(rng.standard_normal(L), "highpass", 500, 2) * np.exp(-tl / 0.012)
        c += sos_filter(rng.standard_normal(L), "bandpass", [150, 2000], 2) * np.exp(-tl / 0.04) * 0.8
        c[:2] += 4.0 * rng.choice([-1, 1])
        s[k:] += amp * c

    # rolling rumble tail with slow random swells
    rum = sos_filter(rng.standard_normal(m), "lowpass", 160, 3)
    rum = unit_rms(rum)
    roll = np.exp(0.6 * smooth_noise(rng, m, 3))
    s += 0.55 * rum * roll * (1 - np.exp(-tm / 0.04)) * np.exp(-tm / 0.6)
    mid = sos_filter(rng.standard_normal(m), "bandpass", [180, 700], 2)
    s += 0.25 * unit_rms(mid) * roll * (1 - np.exp(-tm / 0.03)) * np.exp(-tm / 0.3)

    # some debris crackle in the first half-second
    cr = crackle_train(rng, m, 120 * np.exp(-tm / 0.15), amp_env=np.exp(-tm / 0.2), dmin=0.5, dmax=4)
    s += 0.25 * sos_filter(cr, "highpass", 800, 2)

    s = reverb(rng, s, 1.7, 0.55, damp_hz=1600, predelay=0.03)
    out = np.zeros(n)
    out[i0:] = s
    out = soft_clip(limit(out, 3.0), 2.4)
    return fade(out, 0.002, 0.3)


def snd_stone_hum(rng):
    dur = 2.0
    n = nsamp(dur)
    t = tvec(n)
    env = (0.5 - 0.5 * np.cos(np.pi * np.clip(t / 0.45, 0, 1)))
    env *= np.where(t > 1.2, np.exp(-(t - 1.2) / 0.32), 1.0)

    # resonant body: A2 with beating detuned partial pairs
    f0 = 110.0
    vib = 1 + 0.002 * np.sin(2 * np.pi * 4.5 * t)
    body = np.zeros(n)
    for ratio, a in ((1, 1.0), (2, 0.6), (3, 0.38), (4, 0.25), (6, 0.12), (8, 0.06)):
        for det in (0.0, rng.uniform(0.3, 0.9)):
            ph = 2 * np.pi * np.cumsum(np.full(n, f0 * ratio + det) * vib) / SR
            body += a * np.sin(ph + rng.uniform(0, 2 * np.pi))
    # singing-bowl-like inharmonic partials
    for ratio, a in ((2.71, 0.18), (5.13, 0.1), (8.27, 0.05)):
        body += a * np.sin(2 * np.pi * f0 * ratio * t + rng.uniform(0, 6)) * np.exp(-t / 1.2)

    # shimmering high harmonic (A major triad, high), tremolo and slow swell
    shimmer = np.zeros(n)
    for fh, a in ((1760.0, 1.0), (2217.5, 0.6), (2637.0, 0.7), (3520.0, 0.35)):
        trem = 0.6 + 0.4 * np.sin(2 * np.pi * rng.uniform(5, 9) * t + rng.uniform(0, 6))
        sw = np.clip((t - 0.15) / 0.6, 0, 1) ** 1.5
        drift = 1 + 0.0015 * smooth_noise(rng, n, 3)
        shimmer += a * trem * sw * np.sin(2 * np.pi * np.cumsum(fh * drift) / SR + rng.uniform(0, 6))

    # sparkles: tiny high sine grains
    sparkle = np.zeros(n)
    for _ in range(40):
        st = rng.uniform(0.15, 1.5)
        gl = rng.uniform(0.03, 0.09)
        L = nsamp(gl)
        tg = tvec(L)
        g = np.sin(2 * np.pi * rng.uniform(3000, 7000) * tg) * np.sin(np.pi * tg / gl) ** 2
        place(sparkle, g * rng.uniform(0.2, 1.0), nsamp(st))

    # airy breath
    air = sos_filter(rng.standard_normal(n), "bandpass", [1800, 6000], 2)
    air = unit_rms(air) * (0.6 + 0.4 * smooth_noise(rng, n, 2))

    mix = (0.8 * unit(body) + 0.28 * unit(shimmer) + 0.08 * unit(sparkle) + 0.03 * air) * env
    mix = reverb(rng, mix, 2.2, 0.5, damp_hz=7000, predelay=0.02)
    mix = soft_clip(mix, 1.2)
    return fade(mix, 0.01, 0.2)


SOUNDS = [
    ("activate", snd_activate, False),
    ("deactivate", snd_deactivate, False),
    ("level_up", snd_level_up, False),
    ("level_down", snd_level_down, False),
    ("run_loop", snd_run_loop, True),
    ("wind_loop", snd_wind_loop, True),
    ("crackle1", snd_crackle1, False),
    ("crackle2", snd_crackle2, False),
    ("crackle3", snd_crackle3, False),
    ("sonic_boom", snd_sonic_boom, False),
    ("stone_hum", snd_stone_hum, False),
]


# --------------------------------------------------------------------------
# Verification
# --------------------------------------------------------------------------

def rms_db(x):
    return lin_to_db(np.sqrt(np.mean(x ** 2)))


def seam_report(x, win=0.05):
    w = nsamp(win)
    jump = abs(x[-1] - x[0])
    typ = np.median(np.abs(np.diff(x)))
    p99 = np.percentile(np.abs(np.diff(x)), 99)
    head, tail = rms_db(x[:w]), rms_db(x[-w:])
    seam = np.concatenate([x[-w // 2:], x[:w // 2]])
    # RMS of every 50 ms window across the file, for comparison
    hop = w // 2
    wins = [rms_db(x[i:i + w]) for i in range(0, len(x) - w, hop)]
    return (f"    seam |last-first| = {jump:.5f} (median |step| {typ:.5f}, p99 |step| {p99:.5f})\n"
            f"    RMS first 50ms {head:.2f} dB, last 50ms {tail:.2f} dB, "
            f"window straddling seam {rms_db(seam):.2f} dB "
            f"(all 50ms windows: {min(wins):.2f}..{max(wins):.2f} dB, mean {np.mean(wins):.2f})")


def verify(path, is_loop, pre=None):
    info = sf.info(path)
    x, sr = sf.read(path, dtype="float64", always_2d=True)
    ch = x.shape[1]
    x = x[:, 0]
    size = os.path.getsize(path)
    print(f"{os.path.basename(path):16s} {len(x) / sr:6.3f} s  {len(x):6d} smp  {sr} Hz  "
          f"{ch} ch  {info.format}/{info.subtype}  peak {lin_to_db(np.max(np.abs(x))):6.2f} dBFS  "
          f"RMS {rms_db(x):6.2f} dBFS  {size / 1024:6.1f} KiB")
    problems = []
    if sr != SR:
        problems.append("sample rate")
    if ch != 1:
        problems.append("not mono")
    if info.format != "OGG" or info.subtype != "VORBIS":
        problems.append("not ogg vorbis")
    if np.max(np.abs(x)) > 1.0:
        problems.append("clipping")
    if is_loop:
        if len(x) != nsamp(3.0):
            problems.append(f"loop length {len(x)} != {nsamp(3.0)}")
        if pre is not None:
            print("  pre-encode:")
            print(seam_report(pre))
        print("  decoded:")
        print(seam_report(x))
    return problems


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("out_dir", nargs="?", default=DEFAULT_OUT)
    ap.add_argument("--seed", type=int, default=DEFAULT_SEED)
    ap.add_argument("--only", default="", help="comma-separated subset of sound names")
    args = ap.parse_args()

    os.makedirs(args.out_dir, exist_ok=True)
    only = {s.strip() for s in args.only.split(",") if s.strip()}
    all_problems = {}
    for idx, (name, fn, is_loop) in enumerate(SOUNDS):
        if only and name not in only:
            continue
        rng = np.random.default_rng([args.seed, idx])
        x = normalize(fn(rng), TARGET_PEAK_DB).astype(np.float64)
        path = os.path.join(args.out_dir, name + ".ogg")
        # Vorbis smears/overshoots sharp transients, so calibrate the gain until
        # the *decoded* peak lands on the target.
        gain = 1.0
        for _ in range(6):
            sf.write(path, (x * gain).astype(np.float32), SR, format="OGG", subtype="VORBIS",
                     compression_level=VORBIS_COMPRESSION)
            dec, _ = sf.read(path, dtype="float64")
            err = TARGET_PEAK_DB - lin_to_db(np.max(np.abs(dec)))
            if abs(err) < 0.15:
                break
            gain *= db_to_lin(err)
        x = x * gain
        probs = verify(path, is_loop, pre=x if is_loop else None)
        if probs:
            all_problems[name] = probs
    if all_problems:
        print("PROBLEMS:", all_problems)
        sys.exit(1)
    print("All files OK.")


if __name__ == "__main__":
    main()
