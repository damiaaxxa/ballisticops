"""0.6: turn the raw Piper lines into the radar voices of the game.

male / female: console loudspeaker (band-limited, a little presence, compressed, short room echo);
neutral: the same words through a robotic 'computer' filter.
"""
import json, os, subprocess, sys
import numpy as np
from scipy.io import wavfile
from scipy.signal import butter, sosfilt, resample_poly

RAW = sys.argv[1] if len(sys.argv) > 1 else '/home/claude/work/voices_raw'
OUT = sys.argv[2] if len(sys.argv) > 2 else '/home/claude/work/proyecto/src/main/resources/assets/ballisticops/sounds/radar'
SR = 44100
LINES = ["detected", "launch", "impact30", "impact20", "impact10", "n5", "n4", "n3", "n2", "n1", "intercepted", "clear", "seq", "hatch", "liftoff", "abort"]


def load(path):
    sr, x = wavfile.read(path)
    x = x.astype(float) / 32768.0
    if x.ndim > 1: x = x.mean(axis=1)
    if sr != SR:
        g = np.gcd(sr, SR)
        x = resample_poly(x, SR // g, sr // g)
    return x


def trim(x, thr=0.012):
    env = np.convolve(np.abs(x), np.ones(441) / 441, mode='same')
    idx = np.where(env > thr)[0]
    if len(idx) == 0: return x
    a = max(0, idx[0] - 600)
    b = min(len(x), idx[-1] + 2200)
    y = x[a:b].copy()
    f = 300
    y[:f] *= np.linspace(0, 1, f)
    y[-f:] *= np.linspace(1, 0, f)
    return y


def bandpass(x, lo, hi, order=4):
    sos = butter(order, [lo, hi], btype='band', fs=SR, output='sos')
    return sosfilt(sos, x)


def compress(x, amount=3.0):
    return np.tanh(x * amount) / np.tanh(amount)


def room(x, wet=0.16):
    y = np.concatenate([x, np.zeros(int(0.25 * SR))])
    out = y.copy()
    rng = np.random.default_rng(5)
    for d_ms, g in ((23, 0.5), (37, 0.4), (55, 0.3), (81, 0.22), (120, 0.14), (170, 0.08)):
        d = int(d_ms / 1000 * SR)
        out[d:] += y[:-d] * g * wet * rng.uniform(0.8, 1.2)
    return out


def loudspeaker(x):
    y = bandpass(x, 240, 5600)
    y = y + 0.35 * bandpass(x, 1600, 3400, 2)
    y = y / (np.max(np.abs(y)) + 1e-9)
    y = compress(y, 2.6)
    return room(y)


def robot(x):
    n = 1024
    hop = 220      # 200 Hz monotone
    win = np.hanning(n)
    pad = np.concatenate([np.zeros(n), x, np.zeros(n)])
    out = np.zeros(len(pad) + n)
    norm = np.zeros(len(pad) + n)
    for i in range(0, len(pad) - n, hop):
        frame = pad[i:i + n] * win
        mag = np.abs(np.fft.rfft(frame))
        y = np.fft.irfft(mag, n)
        y = np.roll(y, n // 2) * win
        out[i:i + n] += y
        norm[i:i + n] += win ** 2
    out = out / np.maximum(norm, 1e-3)
    out = out[n:n + len(x)]
    # a little of the natural voice keeps it understandable
    mix = 0.75 * out / (np.max(np.abs(out)) + 1e-9) + 0.35 * x / (np.max(np.abs(x)) + 1e-9)
    y = bandpass(mix, 300, 5000)
    y = compress(y / (np.max(np.abs(y)) + 1e-9), 2.2)
    return room(y, 0.12)


def save(x, path):
    x = x / (np.max(np.abs(x)) + 1e-9) * 0.89
    tmp = '/tmp/_v.wav'
    wavfile.write(tmp, SR, (x * 32767).astype(np.int16))
    subprocess.run(['ffmpeg', '-v', 'error', '-y', '-i', tmp, '-c:a', 'libvorbis', '-q:a', '4', path], check=True)
    return len(x) / SR


def main():
    os.makedirs(OUT, exist_ok=True)
    longest = {l: 0.0 for l in LINES}
    for lang in ('en', 'es'):
        for line in LINES:
            male = trim(load(os.path.join(RAW, '%s_male_%s.wav' % (lang, line))))
            female = trim(load(os.path.join(RAW, '%s_female_%s.wav' % (lang, line))))
            for kind, x in (('male', loudspeaker(male)), ('female', loudspeaker(female)), ('neutral', robot(female))):
                d = save(x, os.path.join(OUT, 'radar_%s_%s_%s.ogg' % (lang, kind, line)))
                longest[line] = max(longest[line], d)
    ticks = [int(np.ceil(longest[l] * 20)) for l in LINES]
    print('durations (ticks):', ticks)
    json.dump(ticks, open('/tmp/voice_ticks.json', 'w'))


if __name__ == '__main__':
    main()
