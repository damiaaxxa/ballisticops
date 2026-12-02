"""Procedural, realistic-ish sound synthesis for Ballistic Ops (mono 44.1 kHz)."""
import numpy as np, subprocess, os, sys
from scipy import signal
SR = 44100
OUT = '/home/claude/work/snd_out'
rng = np.random.default_rng(7)

def shaped_noise(n, points, seed=None):
    """White noise shaped by a magnitude curve given as [(freq, dB), ...] (log-interpolated)."""
    r = np.random.default_rng(seed) if seed is not None else rng
    x = r.standard_normal(n)
    X = np.fft.rfft(x)
    f = np.fft.rfftfreq(n, 1 / SR)
    fp = np.array([p[0] for p in points], float); gp = np.array([p[1] for p in points], float)
    lf = np.log10(np.maximum(f, 1.0))
    g = np.interp(lf, np.log10(fp), gp, left=gp[0] - 30, right=gp[-1] - 30)
    X *= 10 ** (g / 20)
    y = np.fft.irfft(X, n)
    return y / (np.std(y) + 1e-12)

def lowmod(n, fmin, fmax, depth, seed=None):
    """Slow random modulation signal (mean 0, std=depth) band-limited to fmin..fmax Hz."""
    r = np.random.default_rng(seed) if seed is not None else rng
    x = r.standard_normal(n)
    sos = signal.butter(2, [fmin, fmax], 'bandpass', fs=SR, output='sos')
    y = signal.sosfiltfilt(sos, x)
    return y / (np.std(y) + 1e-12) * depth

def crackle(n, rate, seed=None, hp=1200, big=0.03, skew=True):
    """Impulsive 'crackle' of a rocket plume: random sharp asymmetric pops with heavy-tailed amplitudes."""
    r = np.random.default_rng(seed) if seed is not None else rng
    y = np.zeros(n)
    t = 0.0
    while True:
        t += r.exponential(1.0 / rate)
        i = int(t * SR)
        if i >= n - 400: break
        amp = r.lognormal(0.0, 0.55) * (2.2 if r.random() < big else 1.0)
        w = int(r.uniform(0.0003, 0.0022) * SR) + 2
        k = np.arange(w)
        # steep rise, slower fall: a shock-steepened pop (positive skew)
        pulse = np.exp(-k / (w * 0.35)) - (0.55 if skew else 1.0) * np.exp(-k / (w * 0.9)) * (k > w * 0.15)
        y[i:i + w] += amp * pulse
    sos = signal.butter(2, hp, 'highpass', fs=SR, output='sos')
    y = signal.sosfilt(sos, y)
    return y / (np.std(y) + 1e-12)

def lp(x, fc, order=2):
    return signal.sosfilt(signal.butter(order, fc, 'lowpass', fs=SR, output='sos'), x)

def hp(x, fc, order=2):
    return signal.sosfilt(signal.butter(order, fc, 'highpass', fs=SR, output='sos'), x)

def bp(x, f1, f2, order=2):
    return signal.sosfilt(signal.butter(order, [f1, f2], 'bandpass', fs=SR, output='sos'), x)

def env_adsr(n, a, d_hold, r_tail, curve=2.0):
    t = np.arange(n) / SR
    e = np.ones(n)
    e[t < a] = (t[t < a] / a) ** 0.6
    tail_start = a + d_hold
    m = t > tail_start
    e[m] = np.exp(-(t[m] - tail_start) / r_tail)
    return e

def make_loop(x, fade_s=1.0):
    """Crossfade the end into the beginning so the loop has no seam."""
    f = int(fade_s * SR)
    body = x[:-f].copy()
    tail = x[-f:]
    w = np.linspace(0, np.pi / 2, f)
    body[:f] = body[:f] * np.sin(w) + tail * np.cos(w)
    return body

def softclip(x, drive=1.0):
    return np.tanh(x * drive) / np.tanh(drive)

def norm(x, peak=0.89):
    return x / (np.max(np.abs(x)) + 1e-12) * peak

def write(name, x, q=6):
    x = norm(x)
    wav = f'/tmp/{name}.wav'
    from scipy.io import wavfile
    wavfile.write(wav, SR, (x * 32767).astype(np.int16))
    subprocess.run(['ffmpeg', '-v', 'error', '-y', '-i', wav, '-ac', '1', '-c:a', 'libvorbis', '-q:a', str(q),
                    f'{OUT}/{name}.ogg'], check=True)
    os.remove(wav)
    print('wrote', name, f'{len(x)/SR:.2f}s')

# Spectrum of a real rocket motor heard from a few hundred metres (measured on the reference video):
ROAR = [(20, -18), (45, -3), (90, 3.5), (180, 4), (350, 1), (700, -3), (1400, -9), (2800, -18), (5600, -25), (11000, -35), (18000, -47)]
FAR = [(18, -18), (35, -4), (70, 0), (140, 0), (260, -4), (500, -14), (900, -26), (2000, -45), (6000, -70)]

def rocket_core(n, seed, crack_rate=1600, crack_gain=0.45, hiss_gain=0.10):
    roar = shaped_noise(n, ROAR, seed)
    # turbulent, never steady: slow surges + faster flutter
    m = 1.0 + lowmod(n, 0.25, 2.5, 0.18, seed + 1) + lowmod(n, 4, 14, 0.07, seed + 2)
    roar *= np.clip(m, 0.4, 1.8)
    hiss = bp(shaped_noise(n, [(500, -20), (2500, 0), (6000, -4), (14000, -18)], seed + 3), 1500, 9000)
    hiss *= np.clip(1.0 + lowmod(n, 1, 8, 0.3, seed + 4), 0.2, 2)
    cr = crackle(n, crack_rate, seed + 5)
    # crackle bursts come and go
    cr *= np.clip(1.0 + lowmod(n, 0.4, 3, 0.35, seed + 6), 0.25, 1.8)
    x = roar + hiss_gain * hiss + crack_gain * cr
    return softclip(x / 6.0, 0.6)

def rocket_loop():
    n = int(13.0 * SR)
    x = rocket_core(n, 100)
    write('rocket_loop', make_loop(x, 1.0))

def rocket_far():
    n = int(15.0 * SR)
    x = shaped_noise(n, FAR, 200)
    x *= np.clip(1.0 + lowmod(n, 0.15, 1.6, 0.35, 201) + lowmod(n, 2, 6, 0.08, 202), 0.2, 2.0)
    thumps = lp(crackle(n, 40, 203, hp=60, big=0.1), 420, 4) * 0.3
    x = x + thumps
    write('rocket_far', make_loop(softclip(x / 3.2, 1.1), 1.5))

def liftoff_roar():
    n = int(9.0 * SR)
    x = rocket_core(n, 300, crack_rate=2000, crack_gain=0.6, hiss_gain=0.12)
    sub = lp(shaped_noise(n, FAR, 301), 160, 4) * 0.45  # ground-shaking low end
    x = x + sub
    t = np.arange(n) / SR
    e = np.minimum(1.0, (t / 0.35) ** 0.7) * np.where(t < 4.0, 1.0, np.exp(-(t - 4.0) / 2.2))
    # the missile climbs away: high end fades first
    late = lp(x, 900, 2)
    w = np.clip((t - 2.5) / 4.0, 0, 1)
    x = (1 - w) * x + w * late * 1.3
    write('liftoff_roar', x * e)

def launch_ignition():
    n = int(5.0 * SR)
    t = np.arange(n) / SR
    # pyrotechnic igniter crack + chamber pressurising thump + roar onset
    crack = hp(shaped_noise(n, [(100, -20), (2000, 0), (8000, -3), (16000, -10)], 400), 300) * np.exp(-t / 0.035)
    thump = lp(shaped_noise(n, [(20, -6), (60, 0), (200, -6), (800, -30)], 401), 250, 4) * np.exp(-t / 0.25) * 2.2
    roar = rocket_core(n, 402, crack_rate=2200, crack_gain=0.7, hiss_gain=0.14)
    on = np.clip((t - 0.06) / 0.5, 0, 1) ** 0.8 * np.exp(-np.maximum(t - 2.6, 0) / 1.1)
    x = 0.55 * crack + 0.6 * thump + 1.6 * roar * on
    write('launch_ignition', x)

def n_wave(n0, dur, t0, n, rise=0.0006):
    """Idealised N-wave pressure signature of a sonic boom (two sharp shocks)."""
    t = np.arange(n) / SR - t0
    y = np.zeros(n)
    m = (t >= 0) & (t <= dur)
    y[m] = 1.0 - 2.0 * t[m] / dur
    # finite rise time of the shocks
    k = int(rise * SR) + 1
    y = np.convolve(y, np.ones(k) / k, mode='same')
    return y

def sonic_boom():
    n = int(4.5 * SR)
    t = np.arange(n) / SR
    y = n_wave(0, 0.11, 0.05, n) + 0.9 * n_wave(0, 0.11, 0.05 + 0.16, n)  # "ba-BOOM" (nose + tail shock)
    y = lp(y, 2500, 2) + 0.15 * hp(y, 2500)
    rumble = lp(shaped_noise(n, FAR, 500), 300, 4) * np.exp(-np.maximum(t - 0.25, 0) / 0.9) * (t > 0.06) * 0.35
    # ground and building reflections
    echo = np.zeros(n)
    for d, g in [(0.045, 0.5), (0.21, 0.25), (0.55, 0.12), (0.9, 0.06)]:
        k = int(d * SR)
        echo[k:] += g * lp(y, 900, 2)[:n - k]
    x = y * 1.4 + echo + rumble
    write('sonic_boom', x)

def flyby_whoosh():
    n = int(3.2 * SR)
    t = np.arange(n) / SR
    x = rocket_core(n, 600, crack_rate=2200, crack_gain=0.7, hiss_gain=0.3)
    tear = hp(shaped_noise(n, [(300, -12), (1500, -3), (4000, 0), (12000, -8)], 601), 700)
    e = np.exp(-((t - 0.9) / 0.45) ** 2) * (t < 0.9) + np.exp(-(t - 0.9) / 0.9) * (t >= 0.9)
    late = lp(x, 700)
    w = np.clip((t - 0.9) / 1.2, 0, 1)
    x = (1 - w) * (x + 0.8 * tear) + w * late * 1.2
    write('flyby_whoosh', x * e)

def relay_sequence():
    """Launch control: relays clacking, contactors and an electric hum spinning up."""
    n = int(3.0 * SR)
    t = np.arange(n) / SR
    x = np.zeros(n)
    times = [0.05, 0.12, 0.31, 0.38, 0.62, 0.95, 1.02, 1.4, 1.46, 1.9]
    for i, tc in enumerate(times):
        k = int(tc * SR)
        w = int(0.03 * SR)
        click = shaped_noise(w, [(400, -15), (2500, 0), (7000, -2), (15000, -12)], 700 + i) * np.exp(-np.arange(w) / (0.004 * SR))
        ring = np.sin(2 * np.pi * (1800 + 300 * (i % 3)) * np.arange(w) / SR) * np.exp(-np.arange(w) / (0.006 * SR)) * 0.4
        x[k:k + w] += (click + ring) * (1.0 if i % 2 == 0 else 0.6)
    hum_on = np.clip((t - 0.35) / 0.8, 0, 1)
    hum = (np.sin(2 * np.pi * 100 * t) + 0.5 * np.sin(2 * np.pi * 200 * t) + 0.25 * np.sin(2 * np.pi * 300 * t)) * 0.12 * hum_on
    hum += bp(shaped_noise(n, [(100, -10), (400, 0), (1000, -10)], 711), 80, 900) * 0.05 * hum_on
    x = x + hum * np.exp(-np.maximum(t - 2.4, 0) / 0.3)
    write('pad_relay', x)

def hydraulics():
    """Hydraulic pump whine with valve knocks and a heavy mechanical clunk at the end."""
    n = int(4.0 * SR)
    t = np.arange(n) / SR
    f0 = 85 + 35 * np.clip(t / 0.6, 0, 1)
    ph = 2 * np.pi * np.cumsum(f0) / SR
    whine = sum(np.sin(k * ph) / k for k in range(1, 9)) * 0.25
    whine = bp(whine, 60, 3000)
    flow = bp(shaped_noise(n, [(100, -8), (600, 0), (2000, -10)], 801), 120, 2500) * 0.25
    e = np.clip(t / 0.25, 0, 1) * np.where(t < 3.2, 1, np.exp(-(t - 3.2) / 0.15))
    x = (whine + flow) * e
    for tc, g in [(0.02, 0.6), (1.1, 0.25), (2.2, 0.25), (3.25, 1.0)]:
        k = int(tc * SR)
        w = int(0.25 * SR)
        knock = lp(shaped_noise(w, [(40, -6), (120, 0), (600, -8), (3000, -20)], 820 + k % 97), 1200) * np.exp(-np.arange(w) / (0.05 * SR))
        x[k:k + w] += knock * g * 2.0
    write('hydraulics', x)

def vapor_vent():
    """Propellant / pressurant venting: a valve opening into a loud hiss."""
    n = int(3.4 * SR)
    t = np.arange(n) / SR
    x = hp(shaped_noise(n, [(300, -18), (2000, -4), (6000, 0), (14000, -6)], 900), 400)
    x *= np.clip(1 + lowmod(n, 3, 12, 0.15, 901), 0.5, 1.6)
    e = np.clip(t / 0.08, 0, 1) * np.where(t < 2.6, 1, np.exp(-(t - 2.6) / 0.25))
    pop = lp(shaped_noise(n, [(60, 0), (300, -4), (1500, -20)], 902), 600) * np.exp(-t / 0.05) * 1.5
    write('vapor_vent', x * e + pop)

def booster_kick():
    """Small booster motor lighting under the missile: pop + punchy thump + a short, higher, hissier burn."""
    n = int(3.8 * SR)
    t = np.arange(n) / SR
    pop = hp(shaped_noise(n, [(200, -18), (2500, 0), (9000, -2), (16000, -9)], 1000), 500) * np.exp(-t / 0.02)
    thump = lp(shaped_noise(n, [(25, -6), (70, 0), (220, -5), (900, -30)], 1001), 280, 4) * np.exp(-t / 0.16) * 1.6
    burn = rocket_core(n, 1002, crack_rate=2600, crack_gain=0.5, hiss_gain=0.35)
    burn = hp(burn, 110, 2)
    on = np.clip((t - 0.03) / 0.18, 0, 1) * np.exp(-np.maximum(t - 1.2, 0) / 0.9)
    x = 0.7 * pop + 0.8 * thump + 1.1 * burn * on
    write('booster_kick', x)

def hyper_impact():
    """A missile slamming into the ground faster than sound: whip-crack, a huge concussive slam, crunching rubble."""
    n = int(6.0 * SR)
    t = np.arange(n) / SR
    crack = n_wave(0, 0.012, 0.0, n, rise=0.00015)
    crack = hp(crack, 120, 2) * 1.2
    slam = lp(shaped_noise(n, [(16, -4), (40, 0), (90, -1), (250, -8), (1000, -24)], 1100), 400, 4)
    slam *= np.exp(-np.maximum(t - 0.012, 0) / 0.32) * (t > 0.010) * 3.0
    body = shaped_noise(n, [(60, -6), (200, 0), (800, -2), (3000, -8), (9000, -20)], 1101)
    body *= np.exp(-np.maximum(t - 0.015, 0) / 0.18) * (t > 0.012) * 1.4
    rubble = hp(crackle(n, 900, 1102, hp=400, big=0.08), 300) * np.exp(-np.maximum(t - 0.05, 0) / 0.8) * (t > 0.04) * 0.6
    rumble = lp(shaped_noise(n, FAR, 1103), 220, 4) * np.exp(-np.maximum(t - 0.2, 0) / 1.6) * (t > 0.03) * 0.8
    x = crack + slam + body + rubble + rumble
    echo = np.zeros(n)
    for d, g in [(0.12, 0.35), (0.38, 0.2), (0.85, 0.1), (1.4, 0.05)]:
        k = int(d * SR)
        echo[k:] += g * lp(x, 1200, 2)[:n - k]
    write('hyper_impact', softclip((x + echo) / 2.2, 1.4))

def shrapnel():
    """Steel splinters: a burst of sharp whizzes passing by, a few metallic pings and ricochets."""
    n = int(2.6 * SR)
    t = np.arange(n) / SR
    r = np.random.default_rng(1200)
    x = np.zeros(n)
    for k in range(26):
        t0 = 0.02 + r.exponential(0.18)
        if t0 > 1.8:
            continue
        dur = 0.05 + r.random() * 0.12
        i0 = int(t0 * SR); m = int(dur * SR)
        if i0 + m >= n:
            continue
        tt = np.arange(m) / SR
        f0 = 2400 + r.random() * 2600; f1 = f0 * (0.45 + r.random() * 0.25)   # Doppler drop as it passes
        ph = 2 * np.pi * np.cumsum(np.linspace(f0, f1, m)) / SR
        env = np.sin(np.pi * tt / dur) ** 2
        whiz = (0.35 * np.sin(ph) + 0.65 * bp(r.standard_normal(m), f1 * 0.6, min(16000, f0 * 1.6))) * env
        x[i0:i0 + m] += whiz * (0.4 + r.random() * 0.6)
    for k in range(6):
        t0 = 0.15 + r.random() * 1.6
        i0 = int(t0 * SR); m = int(0.35 * SR)
        if i0 + m >= n:
            continue
        tt = np.arange(m) / SR
        f = 1800 + r.random() * 3000
        ping = (np.sin(2 * np.pi * f * tt) + 0.5 * np.sin(2 * np.pi * f * 2.76 * tt)) * np.exp(-tt / 0.06)
        x[i0:i0 + m] += ping * 0.35
    thud = lp(shaped_noise(n, [(40, 0), (200, -6), (1000, -24)], 1201), 400) * np.exp(-t / 0.15) * 0.6
    write('shrapnel', softclip((x + thud) / 1.6, 1.2))

def emp_burst():
    """Electromagnetic pulse: a loud electric snap, crackling arcs and a falling electronic whine."""
    n = int(3.2 * SR)
    t = np.arange(n) / SR
    r = np.random.default_rng(1300)
    snap = hp(shaped_noise(n, [(300, -10), (3000, 0), (12000, -2)], 1301), 200) * np.exp(-t / 0.03) * 1.4
    crack = crackle(n, 900, 1302, hp=1500, big=0.2) * np.exp(-t / 0.7) * 0.8
    f = 3200 * np.exp(-t / 0.9) + 120
    whine = np.sin(2 * np.pi * np.cumsum(f) / SR) * np.exp(-t / 1.1) * 0.35
    buzz = np.sign(np.sin(2 * np.pi * 50 * t)) * hp(r.standard_normal(n), 2000) * 0.0 + \
        lp(np.sign(np.sin(2 * np.pi * 100 * t)), 3000) * np.exp(-t / 0.5) * 0.25
    write('emp_burst', softclip(snap + crack + whine + buzz, 1.1))

if __name__ == '__main__':
    which = sys.argv[1:] or ['rocket_loop', 'rocket_far', 'liftoff_roar', 'launch_ignition', 'sonic_boom', 'flyby_whoosh',
                             'relay_sequence', 'hydraulics', 'vapor_vent']
    for w in which:
        globals()[w]()
