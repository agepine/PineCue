"""Replay local speech through the two candidate streaming recognizers."""
import argparse
from pathlib import Path
from time import perf_counter, sleep
import wave

import numpy as np
import sherpa_onnx


def replay(model, recording, output, live):
    def file(pattern):
        path, = model.glob(pattern)
        return str(path)

    start = perf_counter()
    rec = sherpa_onnx.OnlineRecognizer.from_transducer(
        tokens=file("tokens.txt"), encoder=file("encoder*.onnx"),
        decoder=file("decoder*.onnx"), joiner=file("joiner*.onnx"),
        enable_endpoint_detection=True, rule2_min_trailing_silence=0.8,
        rule3_min_utterance_length=20, num_threads=2)
    stream = rec.create_stream()
    load = perf_counter() - start
    with wave.open(str(recording), "rb") as wav:
        if wav.getparams()[:3] != (1, 2, 16000):
            raise ValueError("请使用 16 kHz 单声道 PCM16 WAV")
        audio = np.frombuffer(wav.readframes(wav.getnframes()), dtype="<i2").astype("float32") / 32768
    if not len(audio):
        raise ValueError("空音频")
    # Flush the model's right context at EOF without using future audio.
    padded = np.pad(audio, (0, 16000))
    segment = 0
    previous = ""
    first = None
    started = perf_counter()
    cost = 0.0
    with output.open("x", encoding="utf8") as out:
        for i in range(0, len(padded), 1600):
            chunk = padded[i:i+1600]
            end = (i + len(chunk)) / 16000
            if live:
                sleep(max(0, started + end - perf_counter()))
            t = perf_counter()
            stream.accept_waveform(16000, chunk)
            if i + len(chunk) == len(padded):
                stream.input_finished()
            while rec.is_ready(stream):
                rec.decode_stream(stream)
            text = rec.get_result(stream).strip()
            final = rec.is_endpoint(stream) or i + len(chunk) == len(padded)
            if text != previous or final:
                if first is None and text:
                    first = round(end * 1000)
                print(round(end * 1000), round((perf_counter()-started)*1000),
                      segment, int(final), text, sep="\t", file=out)
                previous = text
            if final:
                rec.reset(stream)
                segment += 1
                previous = ""
            cost += perf_counter()-t
    duration = len(audio) / 16000
    print(f"{model.name} {recording.name} load={load:.3f}s audio={duration:.2f}s "
          f"RTF={cost/duration:.3f} first_audio_ms={first}")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("model", type=Path)
    parser.add_argument("wav", type=Path)
    parser.add_argument("events", type=Path, help="新建本机 TSV，包含识别文本")
    parser.add_argument("--live", action="store_true", help="按原速分块送入")
    args = parser.parse_args()
    replay(args.model, args.wav, args.events, args.live)
