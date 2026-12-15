#!/usr/bin/env python3
"""Voz para los videos de TikTok, generada en el equipo con una voz neuronal Piper (sherpa-onnx).

    python3 voz.py <carpeta-del-modelo> <frases.json> <carpeta-salida> [fps]

frases.json es una lista de textos, uno por escena. Por cada frase deja <carpeta-salida>/frase-N.wav y escribe en la
salida estandar un JSON con la duracion de cada frase y, por cuadro, si la boca va abierta (1) o cerrada (0) segun el
volumen de la voz. No envia nada a internet.

Requiere: pip install "sherpa-onnx<2" soundfile numpy, y un modelo vits-piper descomprimido (onnx, tokens.txt y
espeak-ng-data), por ejemplo los de https://github.com/k2-fsa/sherpa-onnx/releases/tag/tts-models
"""
import glob
import json
import os
import sys

import numpy as np
import sherpa_onnx
import soundfile as sf


def load(model_dir):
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
    return sherpa_onnx.OfflineTts(config)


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


def main():
    if len(sys.argv) < 4:
        raise SystemExit(__doc__)
    model_dir, lines_file, out_dir = sys.argv[1], sys.argv[2], sys.argv[3]
    fps = int(sys.argv[4]) if len(sys.argv) > 4 else 30
    with open(lines_file, encoding='utf-8') as fh:
        lines = json.load(fh)
    tts = load(model_dir)
    os.makedirs(out_dir, exist_ok=True)
    result = []
    for index, text in enumerate(lines):
        audio = tts.generate(text, sid=0, speed=1.1)
        samples = np.asarray(audio.samples, dtype=np.float32)
        path = os.path.join(out_dir, f'frase-{index}.wav')
        sf.write(path, samples, audio.sample_rate)
        result.append({
            'file': path,
            'duration': len(samples) / audio.sample_rate,
            'mouth': mouth(samples, audio.sample_rate, fps),
        })
    json.dump(result, sys.stdout)


if __name__ == '__main__':
    main()
