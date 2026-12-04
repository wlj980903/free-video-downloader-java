#!/usr/bin/env python3
"""Optional faster-whisper sidecar for the Java meeting pipeline.

Does not modify the original Python backend tree. Requires:
  pip install faster-whisper

Usage:
  python faster_whisper_transcribe.py --wav audio.wav --out segments.json
"""
from __future__ import annotations

import argparse
import json
import os
import sys
import wave

os.environ.setdefault("HF_ENDPOINT", "https://hf-mirror.com")


def load_wav(path: str):
    import numpy as np

    with wave.open(path, "rb") as handle:
        channels = handle.getnchannels()
        rate = handle.getframerate()
        width = handle.getsampwidth()
        frames = handle.readframes(handle.getnframes())
    if channels != 1 or rate != 16000 or width != 2:
        raise RuntimeError("音频格式不正确，需要 16kHz 单声道 PCM wav")
    return np.frombuffer(frames, dtype=np.int16).astype(np.float32) / 32768.0


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--wav", required=True)
    parser.add_argument("--out", required=True)
    parser.add_argument("--model", default="small")
    args = parser.parse_args()

    try:
        from faster_whisper import WhisperModel
    except ImportError:
        print("缺少 faster-whisper：请执行 pip install faster-whisper", file=sys.stderr)
        return 2

    model_dir = os.path.join(os.path.dirname(__file__), "..", "data", "models")
    os.makedirs(model_dir, exist_ok=True)
    audio = load_wav(args.wav)
    model = WhisperModel(
        args.model,
        device="cpu",
        compute_type="int8",
        download_root=model_dir,
    )
    segments_iter, _info = model.transcribe(
        audio,
        language="zh",
        vad_filter=True,
        beam_size=1,
        best_of=1,
        condition_on_previous_text=False,
        initial_prompt="以下是一段中文会议录音。",
    )
    results = []
    for seg in segments_iter:
        text = (seg.text or "").strip()
        if not text:
            continue
        results.append({
            "start": round(seg.start, 2),
            "end": round(seg.end, 2),
            "text": text,
        })

    with open(args.out, "w", encoding="utf-8") as f:
        json.dump({"segments": results}, f, ensure_ascii=False)
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
