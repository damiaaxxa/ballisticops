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


# ====================================================================== 0.5 air war

def _radial_engine(n, seed, f0=110.0):
    """Physically-flavoured radial piston engine + 3-blade propeller (0.5 patch, replaces the buzzy pulse train).
    Exhaust pops of 9 cylinders (each with its own strength, timing jitter, the odd weak firing) ring through the
    resonances of the exhaust stacks; the propeller adds its blade-passing thrum and a chopped air noise; the engine
    speed wanders a little all the time. Returns the dry mix."""
    r = np.random.default_rng(seed)
    t = np.arange(n) / SR
    # engine speed never sits still: slow drift + small hunting
    speed = 1.0 + lowmod(n, 0.05, 0.6, 0.012, seed + 1) + lowmod(n, 1.5, 6, 0.004, seed + 2)
    phase = np.cumsum(f0 * speed) / SR          # firing events at integer phase
    exc = np.zeros(n)
    cyl = r.uniform(0.75, 1.2, 9)                # every cylinder is a bit different, the same every turn
    k = 0
    last = 0
    for i in range(1, n):
        if int(phase[i]) != last:
            last = int(phase[i])
            j = i + int(r.normal(0, 0.0007) * SR)
            if 0 < j < n - 200:
                a = cyl[k % 9] * r.lognormal(0, 0.18)
                if r.random() < 0.025:
                    a *= 0.35                    # weak firing: the radial's lope
                m = int(r.uniform(0.0012, 0.0028) * SR)
                exc[j:j + m] += a * r.standard_normal(m) * np.exp(-np.arange(m) / (m * 0.3))
                exc[j] += a * 3.0                # sharp pressure step
            k += 1
    # exhaust stacks and cowling: a few resonances
    body = np.zeros(n)
    for fc, q, g in [(95, 4, 1.0), (190, 5, 0.8), (410, 6, 0.55), (780, 5, 0.3), (1500, 4, 0.12)]:
        b, a_ = signal.iirpeak(fc, q, fs=SR)
        body += g * signal.lfilter(b, a_, exc)
    body = lp(body, 2600, 2)
    # propeller: blade-passing thrum (3 blades, 2 turns per 9 firings) and chopped air
    fb = f0 * speed * 2.0 / 9.0 * 3.0
    pb = 2 * np.pi * np.cumsum(fb) / SR
    thrum = sum(np.sin(h * pb + r.uniform(0, 6)) / h ** 1.3 for h in range(1, 7))
    thrum *= np.clip(1.0 + lowmod(n, 0.5, 4, 0.15, seed + 3), 0.4, 1.6)
    chop = bp(shaped_noise(n, [(150, -8), (500, 0), (1500, -6), (5000, -20)], seed + 4), 120, 3500)
    chop *= 0.55 + 0.45 * np.sin(pb) ** 2
    rumble = lp(shaped_noise(n, [(20, -4), (45, 0), (90, -3), (200, -14)], seed + 5), 160)
    whine = np.sin(2 * np.pi * np.cumsum(f0 * speed * 7.4) / SR) * 0.03
    x = body / (np.std(body) + 1e-9) * 1.0 + thrum / (np.std(thrum) + 1e-9) * 0.42 + chop * 0.28 + rumble * 0.4 + whine
    # a little space: early reflections off the airframe
    y = x.copy()
    for dly, g in [(0.017, 0.35), (0.031, 0.25), (0.052, 0.18), (0.083, 0.12)]:
        d = int(dly * SR)
        y[d:] += g * lp(x[:-d], 1800, 1)
    return y

def prop_engine():
    """Close-up layer of the bomber engine (heard from the cockpit and when it flies by)."""
    n = int(7.0 * SR)
    x = _radial_engine(n, 1400)
    x = hp(x, 28)
    write('prop_engine', make_loop(softclip(x / (3.0 * np.std(x)), 1.4), 0.9))

def prop_engine_far():
    """Far-away layer: what's left of a bomber stream a few hundred blocks off — a deep, beating drone."""
    n = int(8.0 * SR)
    x = _radial_engine(n, 1410, f0=104.0) + 0.8 * _radial_engine(n, 1420, f0=106.5)
    x = lp(x, 520, 3)
    x *= np.clip(1.0 + lowmod(n, 0.1, 0.8, 0.2, 1430), 0.4, 1.7)
    x = hp(x, 25)
    write('prop_engine_far', make_loop(softclip(x / (3.0 * np.std(x)), 1.1), 1.2))

def cockpit_wind():
    """Wind rushing past the canopy, with buffeting."""
    n = int(7.0 * SR)
    x = shaped_noise(n, [(30, -4), (90, 0), (300, -4), (900, -9), (3000, -15), (9000, -28)], 1500)
    x *= np.clip(1.0 + lowmod(n, 0.2, 2.0, 0.25, 1501) + lowmod(n, 5, 18, 0.06, 1502), 0.3, 1.8)
    write('cockpit_wind', make_loop(softclip(x / 4.0, 0.8), 1.0))

def bomb_whistle():
    """The falling-bomb whistle: an airy tone (the game slides it down) with vibrato and rushing air."""
    n = int(3.6 * SR)
    t = np.arange(n) / SR
    f = 1050.0 * (1.0 + 0.012 * np.sin(2 * np.pi * 5.5 * t) + lowmod(n, 0.5, 4, 0.004, 1601))
    ph = 2 * np.pi * np.cumsum(f) / SR
    tone = np.sin(ph) + 0.18 * np.sin(2 * ph + 0.3) + 0.06 * np.sin(3 * ph)
    tone *= np.clip(1.0 + lowmod(n, 2, 12, 0.12, 1602), 0.5, 1.5)
    air = bp(shaped_noise(n, [(300, -12), (1000, 0), (2500, -6), (8000, -20)], 1603), 700, 1600) * 0.35
    rush = shaped_noise(n, [(100, -10), (600, -4), (3000, -10), (10000, -24)], 1604) * 0.12
    write('bomb_whistle', make_loop(softclip(tone * 0.7 + air + rush, 1.0), 0.6))

def dive_siren():
    """Wind-driven dive siren (the 'Jericho trumpet'): a harsh rising wail."""
    n = int(4.0 * SR)
    t = np.arange(n) / SR
    f = 380.0 * (1.0 + 0.01 * np.sin(2 * np.pi * 3.1 * t) + lowmod(n, 0.3, 3, 0.006, 1701))
    ph = 2 * np.pi * np.cumsum(f) / SR
    saw = sum(np.sin(h * ph) / h ** 1.1 for h in range(1, 14))
    saw = bp(saw, 250, 4500)
    air = bp(shaped_noise(n, [(200, -10), (800, 0), (3000, -8)], 1702), 300, 2500) * 0.25
    write('dive_siren', make_loop(hp(softclip(saw * 0.9 + air, 1.6), 60), 0.6))

def bomb_release():
    """Shackles letting go: a metallic clunk, a latch click and the bomb sliding out."""
    n = int(1.3 * SR)
    t = np.arange(n) / SR
    clunk = bp(shaped_noise(n, [(80, 0), (400, -2), (2000, -14)], 1801), 60, 1800) * np.exp(-t / 0.08)
    ring = (np.sin(2 * np.pi * 620 * t) + 0.6 * np.sin(2 * np.pi * 1490 * t)) * np.exp(-t / 0.12) * 0.25
    click = np.zeros(n)
    i = int(0.11 * SR)
    m = int(0.01 * SR)
    click[i:i + m] = hp(np.random.default_rng(1802).standard_normal(m), 2000) * np.exp(-np.arange(m) / (m * 0.2))
    whoosh = bp(shaped_noise(n, [(200, -8), (900, 0), (4000, -12)], 1803), 200, 3000) * np.exp(-((t - 0.45) / 0.22) ** 2) * 0.5
    write('bomb_release', softclip(clunk + ring + click * 0.8 + whoosh, 1.2))

def flak_fire():
    """88 mm flak gun firing: a hard crack, the boom and a short echo."""
    n = int(2.4 * SR)
    t = np.arange(n) / SR
    crack = hp(shaped_noise(n, [(300, -12), (2000, 0), (9000, -6)], 1901), 400) * np.exp(-t / 0.012) * 1.6
    boom = lp(shaped_noise(n, [(25, 0), (80, 2), (250, -6), (1200, -20)], 1902), 900) * np.exp(-t / 0.22) * 1.4
    echo = lp(shaped_noise(n, [(40, -2), (200, 0), (800, -10), (3000, -24)], 1903), 1500) * \
        np.exp(-np.maximum(t - 0.25, 0) / 0.5) * (t > 0.2) * 0.35
    write('flak_fire', softclip(crack + boom + echo, 1.5))

def flak_burst():
    """A flak shell bursting high up: a sharp 'crump' and a long rolling tail."""
    n = int(3.2 * SR)
    t = np.arange(n) / SR
    snap = bp(shaped_noise(n, [(200, -6), (1500, 0), (6000, -10)], 2001), 150, 6000) * np.exp(-t / 0.02) * 1.3
    crump = lp(shaped_noise(n, [(30, 0), (100, 2), (400, -8), (1500, -24)], 2002), 1100) * np.exp(-t / 0.18) * 1.3
    roll = lp(shaped_noise(n, [(25, 0), (90, 0), (400, -12), (2000, -30)], 2003), 700) * \
        np.exp(-np.maximum(t - 0.15, 0) / 0.9) * 0.45 * np.clip(1.0 + lowmod(n, 0.8, 6, 0.3, 2004), 0.3, 2)
    write('flak_burst', softclip(snap + crump + roll, 1.4))


# ====================================================================== 0.5 patch: explosions heard from very far

def _rolls(n, r, t0, t1, count, width=(0.15, 0.6)):
    """Envelope of the irregular rolls of thunder-like rumble: gaussian bumps at random times."""
    t = np.arange(n) / SR
    e = np.zeros(n)
    for i in range(count):
        c = r.uniform(t0, t1)
        w = r.uniform(*width)
        e += r.uniform(0.4, 1.0) * np.exp(-((t - c) / w) ** 2)
    return e

def explosion_distant(seed=2100, name='explosion_distant'):
    """A big blast 600-1500 blocks away: the air has eaten the crack, what arrives is a heavy 'whump' and the
    boom rolling back from the land for several seconds, with a couple of echoes."""
    n = int(7.0 * SR)
    t = np.arange(n) / SR
    r = np.random.default_rng(seed)
    onset = 0.03
    att = np.clip((t - onset) / 0.025, 0, 1) ** 0.7 * np.exp(-np.maximum(t - onset, 0) / 0.22)
    whump = lp(shaped_noise(n, [(20, -2), (45, 0), (90, -1), (200, -7), (450, -16), (900, -30)], seed), 700) * att * 1.6
    thump = np.sin(2 * np.pi * 38 * t + 0.3) * np.exp(-np.maximum(t - onset, 0) / 0.35) * (t > onset) * 0.9
    roll_env = (_rolls(n, r, 0.35, 4.5, 7) * np.exp(-t / 2.2) + 0.25 * np.exp(-t / 1.6)) * (t > 0.2)
    rumble = lp(shaped_noise(n, [(18, -3), (40, 0), (90, -2), (220, -10), (500, -22)], seed + 1), 420) * roll_env * 0.75
    x = whump + thump + rumble
    for k in range(2):
        dly = r.uniform(0.7, 2.4)
        d = int(dly * SR)
        x[d:] += lp(whump[:-d], 220, 2) * r.uniform(0.1, 0.16)
    x = hp(x, 18)
    write(name, softclip(x / (np.max(np.abs(x)) + 1e-9) * 1.4, 1.3))

def explosion_very_far(seed=2200, name='explosion_very_far'):
    """A blast 1500-3000 blocks away: a soft, deep thud you feel more than hear, then a long low rumble."""
    n = int(8.0 * SR)
    t = np.arange(n) / SR
    r = np.random.default_rng(seed)
    onset = 0.05
    att = np.clip((t - onset) / 0.07, 0, 1) * np.exp(-np.maximum(t - onset, 0) / 0.4)
    thud = lp(shaped_noise(n, [(18, 0), (40, 2), (80, 0), (160, -8), (320, -22)], seed), 220, 3) * att * 1.4
    sub = np.sin(2 * np.pi * 31 * t) * att * 0.8
    roll_env = (_rolls(n, r, 0.5, 6.0, 6, (0.3, 0.9)) * np.exp(-t / 3.0) + 0.3 * np.exp(-t / 2.0)) * (t > 0.3)
    rumble = lp(shaped_noise(n, [(16, -2), (35, 0), (70, -2), (140, -10), (300, -26)], seed + 1), 180, 3) * roll_env * 0.8
    x = hp(thud + sub + rumble, 16)
    write(name, softclip(x / (np.max(np.abs(x)) + 1e-9) * 1.2, 1.1))

def far_explosions():
    explosion_distant(2100, 'explosion_distant')
    explosion_distant(2150, 'explosion_distant2')
    explosion_very_far(2200, 'explosion_very_far')
    explosion_very_far(2250, 'explosion_very_far2')

# ====================================================================== 0.6: fighter guns

def _shot(r, heavy=True):
    """One round of an aircraft machine gun heard close: the muzzle crack, the barrel blast and the bolt clack."""
    n = int(0.16 * SR)
    t = np.arange(n) / SR
    crack = hp(r.standard_normal(n), 1800) * np.exp(-t / 0.0022) * 1.4
    body = bp(r.standard_normal(n), 180 if heavy else 260, 3200) * np.exp(-t / (0.018 if heavy else 0.012)) * 1.3
    thump = np.sin(2 * np.pi * (70 if heavy else 95) * t) * np.exp(-t / 0.028) * (0.9 if heavy else 0.5)
    clack = bp(r.standard_normal(n), 2500, 6000) * np.exp(-np.maximum(t - 0.004, 0) / 0.004) * (t > 0.004) * 0.35
    return crack + body + thump + clack


def _volley_loop(seed, guns, rate, length, heavy, jitter=0.004):
    """Several guns firing unsynchronised, laid on a circular buffer so the loop has no seam."""
    r = np.random.default_rng(seed)
    n = int(length * SR)
    x = np.zeros(n)
    for g in range(guns):
        per = length / round(rate * length)
        phase = r.uniform(0, per)
        k = 0
        while True:
            t0 = phase + k * per + r.uniform(-jitter, jitter)
            if t0 >= length: break
            s = _shot(r, heavy) * r.uniform(0.75, 1.0) * (1.0 if g < 2 else 0.8)
            i = int(t0 * SR) % n
            m = len(s)
            end = i + m
            if end <= n:
                x[i:end] += s
            else:
                x[i:] += s[:n - i]
                x[:end - n] += s[n - i:]
            k += 1
    return x


def gun_fire():
    """Wing machine guns of a WWII fighter, close: a hard, ripping rattle (1.2 s seamless loop)."""
    x = _volley_loop(3001, 6, 12.5, 1.2, True)
    # the airframe hums with the recoil
    n = len(x)
    t = np.arange(n) / SR
    hum = lp(shaped_noise(n, [(40, 0), (120, 0), (400, -10), (1500, -26)], 3002), 600) * 0.25
    write('gun_fire', softclip(norm(x + hum) * 1.6, 1.4))


def gun_far():
    """The same guns a few hundred blocks away: a dull, fast 'thud-thud' rattle with a short echo."""
    x = _volley_loop(3101, 6, 12.5, 1.2, True, jitter=0.006)
    x = lp(x, 900, 3)
    n = len(x)
    # short echo from the ground, circular
    ir_n = int(0.35 * SR)
    ir = np.random.default_rng(3102).standard_normal(ir_n) * np.exp(-np.arange(ir_n) / SR / 0.09) * 0.03
    ir[0] = 1.0
    X = np.fft.rfft(x)
    I = np.fft.rfft(np.pad(ir, (0, n - ir_n)))
    y = np.fft.irfft(X * I, n)
    y = lp(hp(y, 40), 700, 2)
    write('gun_far', softclip(norm(y) * 1.4, 1.2))


def gun_overheat():
    """Barrels too hot: a hiss of cooling metal and a dry clank of the jammed bolts."""
    n = int(1.6 * SR)
    t = np.arange(n) / SR
    hiss = hp(shaped_noise(n, [(1000, -12), (4000, 0), (9000, -2), (15000, -10)], 3201), 1500) * \
        np.clip(t / 0.05, 0, 1) * np.exp(-t / 0.6) * 0.5
    r = np.random.default_rng(3202)
    clank = np.zeros(n)
    for t0 in (0.02, 0.09):
        i = int(t0 * SR)
        m = int(0.25 * SR)
        tt = np.arange(m) / SR
        ring = sum(np.sin(2 * np.pi * f * tt + r.uniform(0, 6)) * a for f, a in ((1840, 1.0), (2730, 0.6), (4110, 0.35)))
        clank[i:i + m] += ring * np.exp(-tt / 0.05) * 0.5 + bp(r.standard_normal(m), 800, 5000) * np.exp(-tt / 0.006)
    write('gun_overheat', softclip(hiss + clank, 1.2))


def bullet_hit():
    """A heavy bullet striking stone or metal: a sharp snap and a short ricochet whine."""
    for k in range(3):
        r = np.random.default_rng(3300 + k)
        n = int(0.5 * SR)
        t = np.arange(n) / SR
        snap = hp(r.standard_normal(n), 1200) * np.exp(-t / 0.004) * 1.2
        thud = bp(r.standard_normal(n), 150, 1500) * np.exp(-t / 0.02) * 0.8
        x = snap + thud
        if k > 0:
            f0 = r.uniform(1800, 2600)
            f = f0 * (1.0 - 0.35 * t / 0.4)
            ph = 2 * np.pi * np.cumsum(f) / SR
            whine = np.sin(ph) * np.clip((t - 0.01) / 0.02, 0, 1) * np.exp(-np.maximum(t - 0.03, 0) / 0.12) * 0.35 * (t > 0.01)
            x = x + whine
        write('bullet_hit%s' % ('' if k == 0 else str(k + 1)), softclip(x, 1.2))


def guns():
    gun_fire()
    gun_far()
    gun_overheat()
    bullet_hit()


# ====================================================================== 0.6: radar sounds

def siren_far():
    """The air-raid siren a few hundred blocks away: the highs are gone, a soft echo smears it, the wail rolls."""
    from scipy.io import wavfile
    src = '/home/claude/work/proyecto/src/main/resources/assets/ballisticops/sounds/siren.ogg'
    subprocess.run(['ffmpeg', '-v', 'error', '-y', '-i', src, '-ac', '1', '-ar', str(SR), '/tmp/siren_src.wav'], check=True)
    sr, x = wavfile.read('/tmp/siren_src.wav')
    x = x.astype(float) / 32768.0
    n = len(x)
    y = lp(x, 1400, 4)
    y = hp(y, 90)
    # echoes from the land around
    r = np.random.default_rng(4101)
    out = y.copy()
    for k in range(5):
        d = int(r.uniform(0.18, 0.9) * SR)
        out[d:] += lp(y[:-d], 900, 2) * r.uniform(0.12, 0.25)
    # slow swell of the wind
    out *= 1.0 + 0.15 * lowmod(n, 0.2, 1.0, 1.0, 4102)
    write('siren_far', softclip(norm(out) * 1.1, 1.0))


def radio_squelch():
    """Field radio: a short burst of static and the click of the squelch opening."""
    n = int(0.32 * SR)
    t = np.arange(n) / SR
    r = np.random.default_rng(4201)
    static = bp(r.standard_normal(n), 900, 4200) * np.clip(t / 0.01, 0, 1) * np.exp(-np.maximum(t - 0.12, 0) / 0.05) * 0.6
    click = np.zeros(n)
    click[int(0.005 * SR):int(0.005 * SR) + 40] = np.hanning(40) * 1.2
    write('radio_squelch', softclip(static + click, 1.2))


def radar_sfx():
    siren_far()
    radio_squelch()


# ====================================================================== 0.6: rocket motors and silo machinery

def _throb(n, seed, f_lo=8.0, f_hi=26.0):
    """Irregular 'chainsaw' throb of a big motor plume (10-25 Hz), always positive, mean about 1."""
    r = np.random.default_rng(seed)
    x = np.abs(bp(r.standard_normal(n), f_lo, f_hi, 2))
    x = lp(x, f_hi, 2)
    return x / (np.mean(x) + 1e-12)


def rocket_core2(n, seed, crack_rate=2400, crack_gain=0.65, hiss_gain=0.12, growl_gain=0.7):
    """Rocket motor heard close: broadband roar, a gritty low growl that throbs, dense shock crackle
    (bunched with the throb) and a tearing sizzle on top."""
    roar = shaped_noise(n, ROAR, seed)
    m = 1.0 + lowmod(n, 0.25, 2.5, 0.16, seed + 1) + lowmod(n, 4, 14, 0.06, seed + 2)
    roar *= np.clip(m, 0.4, 1.8)
    th = _throb(n, seed + 3)
    growl = bp(shaped_noise(n, [(30, -6), (70, 0), (150, -2), (300, -10), (800, -30)], seed + 4), 40, 320)
    growl *= np.clip(0.35 + 0.65 * th, 0.1, 3.0)
    cr = crackle(n, crack_rate, seed + 5, big=0.06)
    cr *= np.clip(0.5 + 0.5 * th, 0.15, 2.5) * np.clip(1.0 + lowmod(n, 0.4, 3, 0.3, seed + 6), 0.25, 1.8)
    hiss = bp(shaped_noise(n, [(500, -20), (2500, 0), (6000, -4), (14000, -18)], seed + 7), 1500, 9000)
    sizzle = bp(shaped_noise(n, [(2000, -6), (5000, 0), (9000, -6)], seed + 8), 2500, 9000) * np.clip(th - 0.6, 0, 3)
    x = roar + growl_gain * growl + crack_gain * cr + hiss_gain * hiss + 0.12 * sizzle
    return softclip(x / 6.0, 0.65)


def _ground_echo(x, seed, taps=((0.21, 0.32), (0.43, 0.22), (0.77, 0.16), (1.18, 0.1))):
    r = np.random.default_rng(seed)
    y = x.copy()
    for d_s, g in taps:
        d = int(d_s * r.uniform(0.9, 1.1) * SR)
        y[d:] += lp(x[:-d], 1800, 2) * g
    return y


def rocket_loop2():
    n = int(13.0 * SR)
    x = rocket_core2(n, 5100)
    write('rocket_loop', make_loop(x, 1.0))


def liftoff_roar2():
    """The whole lift-off heard from the pad: the plume slams on, the ground shakes, then the missile climbs away
    and the sound rolls off, with echoes coming back from the land."""
    n = int(12.0 * SR)
    t = np.arange(n) / SR
    x = rocket_core2(n, 5200, crack_rate=2800, crack_gain=0.8, hiss_gain=0.14, growl_gain=0.9)
    sub = lp(shaped_noise(n, [(15, 0), (30, 2), (60, 0), (120, -10), (300, -30)], 5201), 110, 4)
    sub *= np.clip(0.6 + 0.4 * _throb(n, 5202, 4, 12), 0.2, 2.0)
    x = x + 0.6 * sub
    # climbing away: the highs go first, then everything fades into a far rumble
    w = np.clip(1.0 - np.exp(-np.maximum(t - 3.0, 0) / 2.5), 0, 0.97)
    far = lp(x, 700, 2) * 1.4
    x = (1 - w) * x + w * far
    e = np.minimum(1.0, (t / 0.3) ** 0.7) * np.where(t < 5.0, 1.0, np.exp(-(t - 5.0) / 3.2))
    x = _ground_echo(x * e, 5203)
    write('liftoff_roar', x)


def launch_ignition2():
    """Ignition: igniter crack, the chamber lighting with a heavy thump and a sputter, the roar coming up."""
    n = int(5.0 * SR)
    t = np.arange(n) / SR
    crack = hp(shaped_noise(n, [(100, -20), (2000, 0), (8000, -3), (16000, -10)], 5300), 300) * np.exp(-t / 0.03)
    thump = lp(shaped_noise(n, [(18, -4), (50, 0), (160, -6), (800, -30)], 5301), 220, 4) * np.exp(-t / 0.3) * 2.6
    sputter = crackle(n, 90, 5302, hp=300, big=0.3) * np.exp(-t / 0.35) * np.clip(t / 0.04, 0, 1) * 0.8
    roar = rocket_core2(n, 5303, crack_rate=2600, crack_gain=0.75, hiss_gain=0.14)
    on = np.clip((t - 0.08) / 0.55, 0, 1) ** 0.8 * np.exp(-np.maximum(t - 2.8, 0) / 1.1)
    x = 0.55 * crack + 0.6 * thump + 0.5 * sputter + 1.7 * roar * on
    write('launch_ignition', _ground_echo(x, 5304))


def rocket_far2():
    """A missile motor several hundred blocks away: deep rolling rumble with the odd crackle that still carries."""
    n = int(15.0 * SR)
    x = shaped_noise(n, FAR, 5400)
    x *= np.clip(1.0 + lowmod(n, 0.15, 1.6, 0.35, 5401) + lowmod(n, 2, 6, 0.08, 5402), 0.2, 2.0)
    pops = lp(crackle(n, 70, 5403, hp=80, big=0.12), 900, 3) * 0.45
    x = x + pops
    write('rocket_far', make_loop(softclip(_ground_echo(x, 5404) / 3.2, 1.1), 1.5))


def hatch_machine(close=False):
    """Silo doors on hydraulics: the motor starts with a clunk, pumps whine up, gears chatter, the steel
    leaves groan as they swing, and the locks bang home at the end (about 5 seconds)."""
    n = int(5.6 * SR)
    t = np.arange(n) / SR
    r = np.random.default_rng(5500 + (1 if close else 0))
    f0 = 70 + 40 * np.clip(t / 0.8, 0, 1) - (8 * np.clip((t - 4.2) / 0.8, 0, 1))
    ph = 2 * np.pi * np.cumsum(f0) / SR
    whine = sum(np.sin(k * ph + r.uniform(0, 6)) / k ** 1.1 for k in range(1, 12)) * 0.22
    whine = bp(whine, 50, 4000)
    flow = bp(shaped_noise(n, [(100, -8), (600, 0), (2500, -12)], 5501), 120, 3000) * 0.22
    # gear chatter
    chatter = np.zeros(n)
    tt = 0.5
    while tt < 4.9:
        i = int(tt * SR)
        w = int(0.012 * SR)
        chatter[i:i + w] += bp(r.standard_normal(w), 1500, 6000) * np.exp(-np.arange(w) / (0.003 * SR)) * r.uniform(0.4, 1.0)
        tt += r.uniform(0.055, 0.08)
    # steel groans: slow resonant sweeps
    groan = np.zeros(n)
    for k in range(3):
        t0 = r.uniform(0.9, 3.8)
        d = r.uniform(0.6, 1.2)
        m = (t > t0) & (t < t0 + d)
        tf = (t[m] - t0) / d
        f = r.uniform(140, 260) * (1 + 0.25 * np.sin(np.pi * tf))
        g = np.sin(2 * np.pi * np.cumsum(f) / SR) * np.sin(np.pi * tf) ** 2
        groan[m] += bp(g + 0.3 * r.standard_normal(m.sum()), 100, 1200) * 0.5
    e = np.clip((t - 0.15) / 0.3, 0, 1) * np.where(t < 4.9, 1.0, np.exp(-(t - 4.9) / 0.12))
    x = (whine + flow + 0.5 * chatter + groan) * e
    # start clunk and the locks at the end
    for tc, gain in ((0.05, 1.2), (5.0, 1.6), (5.12, 0.9)):
        k = int(tc * SR)
        w = int(0.4 * SR)
        hit = lp(shaped_noise(w, [(30, -4), (90, 0), (400, -8), (2500, -22)], 5510 + k % 91), 1500)
        ring = sum(np.sin(2 * np.pi * f * np.arange(w) / SR) * a for f, a in ((310, 0.3), (705, 0.2), (1260, 0.1)))
        x[k:k + w] += (hit + ring) * np.exp(-np.arange(w) / (0.07 * SR)) * gain
    write('hatch_machine_close' if close else 'hatch_machine', _ground_echo(x, 5520, ((0.12, 0.25), (0.31, 0.15))))


def launch_sfx():
    rocket_loop2()
    liftoff_roar2()
    launch_ignition2()
    rocket_far2()
    hatch_machine(False)
    hatch_machine(True)


if __name__ == '__main__':
    which = sys.argv[1:] or ['rocket_loop', 'rocket_far', 'liftoff_roar', 'launch_ignition', 'sonic_boom', 'flyby_whoosh',
                             'relay_sequence', 'hydraulics', 'vapor_vent']
    for w in which:
        globals()[w]()
