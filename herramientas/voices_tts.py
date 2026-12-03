"""0.6: radar voice lines (English and Spanish, male and female) made with Piper TTS.

Runs on GitHub Actions (it needs internet to fetch the voices); the WAVs are post-processed into the game's
radio/loudspeaker sound by voices_post.py. Voices: Piper (MIT) with the voice models of rhasspy/piper-voices.
"""
import json, os, subprocess, sys, urllib.request, wave

OUT = sys.argv[1] if len(sys.argv) > 1 else 'voices_out'
BASE = 'https://huggingface.co/rhasspy/piper-voices/resolve/v1.0.0'

LINES = {
    'detected': ('Missile detected.', 'Misil detectado.'),
    'launch': ('Warning. Missile launch detected.', 'Atención. Lanzamiento de misil detectado.'),
    'impact30': ('Impact in thirty seconds.', 'Impacto en treinta segundos.'),
    'impact20': ('Impact in twenty seconds.', 'Impacto en veinte segundos.'),
    'impact10': ('Impact in ten seconds. Take cover!', 'Impacto en diez segundos. ¡Pónganse a cubierto!'),
    'n5': ('Five.', 'Cinco.'),
    'n4': ('Four.', 'Cuatro.'),
    'n3': ('Three.', 'Tres.'),
    'n2': ('Two.', 'Dos.'),
    'n1': ('One.', 'Uno.'),
    'intercepted': ('Missile intercepted.', 'Misil interceptado.'),
    'clear': ('All clear.', 'Fin de la alerta.'),
    # 0.6 launch pad
    'seq': ('Launch sequence initiated.', 'Secuencia de lanzamiento iniciada.'),
    'hatch': ('Silo doors opening.', 'Abriendo compuertas del silo.'),
    'liftoff': ('Ignition. Liftoff!', 'Ignición. ¡Despegue!'),
    'abort': ('Launch aborted.', 'Lanzamiento abortado.'),
}

# (language index, voice type) -> candidates (lang family, code, name, quality, speaker)
VOICES = {
    ('en', 'male'): [('en', 'en_US', 'hfc_male', 'medium', None), ('en', 'en_US', 'ryan', 'high', None),
                     ('en', 'en_GB', 'alan', 'medium', None)],
    ('en', 'female'): [('en', 'en_US', 'hfc_female', 'medium', None), ('en', 'en_US', 'amy', 'medium', None),
                       ('en', 'en_US', 'lessac', 'medium', None)],
    ('es', 'male'): [('es', 'es_MX', 'ald', 'medium', None), ('es', 'es_ES', 'davefx', 'medium', None),
                     ('es', 'es_ES', 'sharvard', 'medium', 0)],
    ('es', 'female'): [('es', 'es_AR', 'daniela', 'high', None), ('es', 'es_MX', 'claude', 'high', None),
                       ('es', 'es_ES', 'sharvard', 'medium', 1)],
}


def fetch(fam, code, name, q):
    base = '%s-%s-%s' % (code, name, q)
    model = os.path.join('models', base + '.onnx')
    os.makedirs('models', exist_ok=True)
    for suffix in ('.onnx', '.onnx.json'):
        url = '%s/%s/%s/%s/%s/%s%s' % (BASE, fam, code, name, q, base, suffix)
        dst = os.path.join('models', base + suffix)
        if not os.path.exists(dst):
            print('download', url, flush=True)
            urllib.request.urlretrieve(url, dst)
    # some voice configs write the phoneme type as "PhonemeType.ESPEAK"
    cfg_path = model + '.json'
    cfg = json.load(open(cfg_path, encoding='utf-8'))
    pt = cfg.get('phoneme_type')
    if isinstance(pt, str) and pt.startswith('PhonemeType.'):
        cfg['phoneme_type'] = pt.split('.', 1)[1].lower()
        json.dump(cfg, open(cfg_path, 'w', encoding='utf-8'), ensure_ascii=False)
    return model


def synth(model, text, out, speaker):
    from piper import PiperVoice
    voice = PiperVoice.load(model)
    with wave.open(out, 'wb') as wf:
        try:
            voice.synthesize(text, wf, speaker_id=speaker, length_scale=1.0)
        except TypeError:
            from piper import SynthesisConfig
            voice.synthesize_wav(text, wf, syn_config=SynthesisConfig(speaker_id=speaker, length_scale=1.0))


def main():
    os.makedirs(OUT, exist_ok=True)
    used = {}
    for (lang, kind), cands in VOICES.items():
        done = False
        for fam, code, name, q, spk in cands:
            try:
                model = fetch(fam, code, name, q)
                for key, (en, es) in LINES.items():
                    text = en if lang == 'en' else es
                    out = os.path.join(OUT, '%s_%s_%s.wav' % (lang, kind, key))
                    synth(model, text, out, spk)
                    print('wrote', out, flush=True)
                used['%s_%s' % (lang, kind)] = '%s-%s-%s' % (code, name, q) + ('' if spk is None else ' speaker %d' % spk)
                done = True
                break
            except Exception as e:
                print('  failed', code, name, q, repr(e), flush=True)
        if not done:
            raise SystemExit('no voice for %s %s' % (lang, kind))
    json.dump(used, open(os.path.join(OUT, 'voices_used.json'), 'w'), indent=2)


if __name__ == '__main__':
    main()
