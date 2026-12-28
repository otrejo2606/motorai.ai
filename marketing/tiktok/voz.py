#!/usr/bin/env python3
"""Voz para los videos de TikTok: generada en el equipo con una voz neuronal (Kokoro o Piper, via sherpa-onnx), o
tomada de una grabacion de la persona.

    python3 voz.py <carpeta-del-modelo> <frases.json> <carpeta-salida> [fps]
    python3 voz.py --grabacion <audio> <frases.json> <carpeta-salida> [fps]
    python3 voz.py --grabaciones <lista.json> <frases.json> <carpeta-salida> [fps]
    python3 voz.py --doblaje <audio> <tiempos.json> <carpeta-salida> [fps]

Con --doblaje, el audio es una sola toma grabada mirando el video ya hecho ("voz encima"). tiempos.json trae los
segundos de cada escena de ese video; el audio se limpia sin recortar nada (para no perder la sincronia) y se corta
justo en esos tiempos, una frase por escena con la duracion exacta de la escena.

Con --grabaciones, lista.json trae un audio por escena (lo que se graba en el backoffice). Cada uno se limpia igual y
solo se recorta el silencio del principio y del final: las pausas que la persona hace al hablar se respetan.

Con --grabacion, el audio (m4a, mp3, ogg, opus, wav...) trae el guion completo leido de corrido, con una pausa entre
escena y escena. Se limpia (filtro de graves, reduccion de ruido, volumen parejo) y se corta en las pausas mas largas,
una frase por escena.

frases.json es una lista de textos, uno por escena. Por cada frase deja <carpeta-salida>/frase-N.wav y escribe en la
salida estandar un JSON con la duracion de cada frase y, por cuadro, si la boca va abierta (1) o cerrada (0) segun el
volumen de la voz. No envia nada a internet.

La carpeta del modelo puede ser kokoro-multi-lang-v1_0 (voz em_alex por defecto; MOTORIA_KOKORO_VOICE la cambia por
ef_dora o em_santa) o un modelo vits-piper.

Requiere: pip install "sherpa-onnx<2" soundfile numpy, y el modelo descomprimido (onnx, tokens.txt y
espeak-ng-data), por ejemplo los de https://github.com/k2-fsa/sherpa-onnx/releases/tag/tts-models
"""
import glob
import json
import os
import sys

import subprocess
import tempfile

import numpy as np
import soundfile as sf


# Voces en espanol de Kokoro v1.0 (Apache 2.0) y su numero dentro de voices.bin.
KOKORO_VOICES = {'ef_dora': 28, 'em_alex': 29, 'em_santa': 53}


def kokoro_voice():
    name = os.environ.get('MOTORIA_KOKORO_VOICE', 'em_alex')
    if name not in KOKORO_VOICES:
        raise SystemExit(f'Voz Kokoro desconocida: {name}. Disponibles: {", ".join(sorted(KOKORO_VOICES))}')
    return KOKORO_VOICES[name]


def load(model_dir):
    """Devuelve (motor, numero de voz, velocidad). Kokoro si la carpeta trae voices.bin; si no, un modelo vits-piper."""
    import sherpa_onnx
    if os.path.exists(os.path.join(model_dir, 'voices.bin')):
        config = sherpa_onnx.OfflineTtsConfig(
            model=sherpa_onnx.OfflineTtsModelConfig(
                kokoro=sherpa_onnx.OfflineTtsKokoroModelConfig(
                    model=os.path.join(model_dir, 'model.onnx'),
                    voices=os.path.join(model_dir, 'voices.bin'),
                    tokens=os.path.join(model_dir, 'tokens.txt'),
                    data_dir=os.path.join(model_dir, 'espeak-ng-data'),
                    lang='es',
                ),
                num_threads=4,
            ),
        )
        return sherpa_onnx.OfflineTts(config), kokoro_voice(), 1.0
    onnx = [f for f in glob.glob(os.path.join(model_dir, '*.onnx'))]
    if len(onnx) != 1:
        raise SystemExit(f'Se esperaba un solo .onnx en {model_dir}')
    config = sherpa_onnx.OfflineTtsConfig(
        model=sherpa_onnx.OfflineTtsModelConfig(
            vits=sherpa_onnx.OfflineTtsVitsModelConfig(
                model=onnx[0],
                tokens=os.path.join(model_dir, 'tokens.txt'),
                data_dir=os.path.join(model_dir, 'espeak-ng-data'),
            ),
            num_threads=4,
        ),
    )
    return sherpa_onnx.OfflineTts(config), 0, 1.1


def mouth(samples, rate, fps):
    """1 si la boca va abierta en ese cuadro. Umbral relativo al volumen de la frase, con un leve cierre entre silabas."""
    step = rate / fps
    frames = int(np.ceil(len(samples) / step))
    rms = np.zeros(frames)
    for i in range(frames):
        chunk = samples[int(i * step):int((i + 1) * step)]
        rms[i] = float(np.sqrt(np.mean(np.square(chunk)))) if len(chunk) else 0.0
    threshold = max(0.02, 0.35 * float(np.percentile(rms, 90)))
    opened = (rms > threshold).astype(int)
    # Cierra la boca un cuadro de cada cuatro en los tramos largos, para que no se vea congelada.
    run = 0
    for i, value in enumerate(opened):
        run = run + 1 if value else 0
        if run and run % 4 == 0:
            opened[i] = 0
    return opened.tolist()


def synthesize(model_dir, lines):
    tts, sid, speed = load(model_dir)
    for text in lines:
        audio = tts.generate(text, sid=sid, speed=speed)
        yield np.asarray(audio.samples, dtype=np.float32), audio.sample_rate


def clean(audio_file, rate=44100):
    """Filtro de graves, reduccion de ruido y volumen parejo; devuelve muestras mono."""
    with tempfile.TemporaryDirectory() as tmp:
        out = os.path.join(tmp, 'limpia.wav')
        subprocess.run(['ffmpeg', '-y', '-loglevel', 'error', '-i', audio_file, '-ac', '1', '-ar', str(rate),
                        '-af', 'highpass=f=80,afftdn=nf=-25,loudnorm=I=-16:TP=-1.5', out], check=True)
        samples, rate = sf.read(out, dtype='float32')
    return samples, rate


def voiced_frames(samples, rate):
    window = int(rate * 0.02)
    frames = len(samples) // window
    rms = np.array([np.sqrt(np.mean(np.square(samples[i * window:(i + 1) * window]))) for i in range(frames)])
    threshold = max(0.01, 0.12 * float(np.percentile(rms, 90))) if frames else 1.0
    return rms > threshold, window


def recordings(files):
    """Un audio por escena: se recorta solo el silencio de los extremos (con 150 ms de aire)."""
    for audio_file in files:
        samples, rate = clean(audio_file)
        voiced, window = voiced_frames(samples, rate)
        if not voiced.any():
            raise SystemExit(f'La grabacion {os.path.basename(audio_file)} no tiene voz audible')
        pad = int(0.15 * rate)
        first = max(0, int(np.argmax(voiced)) * window - pad)
        last = min(len(samples), (len(voiced) - int(np.argmax(voiced[::-1]))) * window + pad)
        yield samples[first:last], rate


def recording(audio_file, count, rate=44100):
    """Corta la grabacion en `count` frases por las pausas mas largas."""
    with tempfile.TemporaryDirectory() as tmp:
        clean = os.path.join(tmp, 'limpia.wav')
        subprocess.run(['ffmpeg', '-y', '-loglevel', 'error', '-i', audio_file, '-ac', '1', '-ar', str(rate),
                        '-af', 'highpass=f=80,afftdn=nf=-25,loudnorm=I=-16:TP=-1.5', clean], check=True)
        samples, rate = sf.read(clean, dtype='float32')
    window = int(rate * 0.02)
    frames = len(samples) // window
    rms = np.array([np.sqrt(np.mean(np.square(samples[i * window:(i + 1) * window]))) for i in range(frames)])
    threshold = max(0.01, 0.12 * float(np.percentile(rms, 90)))
    voiced = rms > threshold
    if not voiced.any():
        raise SystemExit('La grabacion no tiene voz audible')
    first, last = int(np.argmax(voiced)), int(len(voiced) - np.argmax(voiced[::-1]))
    # Pausas: tramos sin voz dentro de la grabacion, de mas larga a mas corta.
    gaps = []
    i = first
    while i < last:
        if not voiced[i]:
            j = i
            while j < last and not voiced[j]:
                j += 1
            gaps.append((j - i, i, j))
            i = j
        else:
            i += 1
    gaps = sorted(sorted(gaps, reverse=True)[:count - 1], key=lambda g: g[1])
    if len(gaps) < count - 1:
        raise SystemExit(f'Se esperaban {count} frases separadas por pausas y encontre {len(gaps) + 1}')
    bounds = [first] + [x for _, a, b in gaps for x in (a, b)] + [last]
    pad = 3  # 60 ms de aire a cada lado
    for k in range(count):
        a, b = max(0, bounds[2 * k] - pad), min(frames, bounds[2 * k + 1] + pad)
        yield samples[a * window:b * window], rate


def overdub(audio_file, timeline):
    """Una toma sobre el video: se completa con silencio o se corta al largo del video y se parte por escena."""
    samples, rate = clean(audio_file)
    total = int(round(sum(timeline) * rate))
    if len(samples) < total:
        samples = np.concatenate([samples, np.zeros(total - len(samples), dtype=np.float32)])
    start = 0.0
    for seconds in timeline:
        a, b = int(round(start * rate)), int(round((start + seconds) * rate))
        yield samples[a:b], rate
        start += seconds


def main():
    args = sys.argv[1:]
    if len(args) < 3 or (args[0] in ('--grabacion', '--grabaciones', '--doblaje') and len(args) < 4):
        raise SystemExit(__doc__)
    source = None
    files = None
    if args[0] == '--grabacion':
        source = args[1]
        args = args[2:]
    elif args[0] == '--doblaje':
        source = args[1]
        with open(args[2], encoding='utf-8') as fh:
            timeline = [float(x) for x in json.load(fh)]
        out_dir = args[3]
        fps = int(args[4]) if len(args) > 4 else 30
        if not timeline or any(x <= 0 for x in timeline):
            raise SystemExit('tiempos.json debe traer los segundos de cada escena')
        os.makedirs(out_dir, exist_ok=True)
        result = []
        for index, (samples, rate) in enumerate(overdub(source, timeline)):
            path = os.path.join(out_dir, f'frase-{index}.wav')
            sf.write(path, samples, rate)
            result.append({'file': path, 'duration': len(samples) / rate, 'mouth': mouth(samples, rate, fps)})
        json.dump(result, sys.stdout)
        return
    elif args[0] == '--grabaciones':
        with open(args[1], encoding='utf-8') as fh:
            files = json.load(fh)
        args = args[2:]
    else:
        model_dir = args[0]
        args = args[1:]
    lines_file, out_dir = args[0], args[1]
    fps = int(args[2]) if len(args) > 2 else 30
    with open(lines_file, encoding='utf-8') as fh:
        lines = json.load(fh)
    os.makedirs(out_dir, exist_ok=True)
    if files is not None:
        if len(files) != len(lines):
            raise SystemExit(f'Se esperaban {len(lines)} grabaciones y llegaron {len(files)}')
        clips = recordings(files)
    elif source:
        clips = recording(source, len(lines))
    else:
        clips = synthesize(model_dir, lines)
    result = []
    for index, (samples, rate) in enumerate(clips):
        path = os.path.join(out_dir, f'frase-{index}.wav')
        sf.write(path, samples, rate)
        result.append({
            'file': path,
            'duration': len(samples) / rate,
            'mouth': mouth(samples, rate, fps),
        })
    json.dump(result, sys.stdout)


if __name__ == '__main__':
    main()
