#!/usr/bin/env python3
"""Evaluate the pinned local encoder on authored notes; no APK, account or network inference."""
import hashlib
import json
import os
from pathlib import Path
import re
import sys
from tempfile import NamedTemporaryFile
import unicodedata
from urllib.request import urlopen

import numpy as np
import onnxruntime as ort
from tokenizers import BertWordPieceTokenizer

ROOT = Path(__file__).resolve().parents[1]
BASE = ("https://huggingface.co/sentence-transformers/distiluse-base-multilingual-cased-v2/"
        "resolve/bfe45d0732ca50787611c0fe107ba278c7f3f889/")
ASSETS = [
    ("onnx/model_qint8_arm64.onnx", "c78c64bb0446ceb7086d2de24c2f4297e7a909eb457b4f68e5fdb6ab19f285c0"),
    ("vocab.txt", "fe0fda7c425b48c516fc8f160d594c8022a0808447475c1a7c6d6479763f310c"),
    ("2_Dense/model.safetensors", "0a21b1ce908e772ebf09f93c20ca09524c32706e9918d9c0169a3f0663b191ed"),
]


def asset(cache, entry):
    name, checksum = entry
    path = cache / name.rsplit("/", 1)[-1]
    if not path.exists():
        with urlopen(BASE + name, timeout=45) as incoming, NamedTemporaryFile(dir=cache) as temporary:
            while chunk := incoming.read(256 * 1024):
                temporary.write(chunk)
            temporary.flush()
            with open(temporary.name, "rb") as stream:
                if hashlib.file_digest(stream, "sha256").hexdigest() != checksum:
                    raise ValueError(f"Unexpected hash for {name}")
            os.link(temporary.name, path)
    with path.open("rb") as stream:
        if hashlib.file_digest(stream, "sha256").hexdigest() != checksum:
            raise ValueError(f"Unexpected hash for {name}")
    return path


def terms(text):
    # Match the app's NFKC and Unicode letter/mark/number tokenization.
    value = unicodedata.normalize("NFKC", text).lower()
    return set("".join(c if unicodedata.category(c)[0] in "LMN" else " " for c in value).split())


def main():
    cache = Path(sys.argv[1])
    cache.mkdir(parents=True, exist_ok=True)
    encoder, vocabulary, dense = (asset(cache, item) for item in ASSETS)
    tokenizer = BertWordPieceTokenizer(str(vocabulary), lowercase=False, strip_accents=False)
    tokenizer.enable_truncation(max_length=128)
    dense_bytes = dense.read_bytes()
    offset = int.from_bytes(dense_bytes[:8], "little") + 8
    projection = np.frombuffer(dense_bytes, dtype="<f4", offset=offset)
    bias = projection[:512]
    weights = projection[512:].reshape(512, 768)
    options = ort.SessionOptions()
    options.intra_op_num_threads = 2
    options.inter_op_num_threads = 1
    model = ort.InferenceSession(str(encoder), sess_options=options, providers=["CPUExecutionProvider"])

    def embed(text):
        ids = np.array([tokenizer.encode(text).ids], dtype=np.int64)
        pooled = model.run(None, {"input_ids": ids, "attention_mask": np.ones_like(ids)})[0][0].mean(axis=0)
        vector = np.tanh(weights @ pooled + bias)
        return vector / np.linalg.norm(vector)

    fixtures = json.loads((ROOT / "tests/fixtures/nabdh_ai_retrieval.json").read_text())
    ids, notes = zip(*fixtures["notes"])
    note_terms = list(map(terms, notes))
    vectors = np.stack(list(map(embed, notes)))
    metrics = {}
    for kind, language, query, expected in fixtures["queries"]:
        words = terms(query)
        lexical = np.array([len(words & note) / len(words) for note in note_terms])
        cosine = vectors @ embed(query)
        scores = {
            "keyword": np.where(lexical > 0, lexical, -np.inf),
            "semantic": np.where(cosine >= .25, cosine, -np.inf),
            "hybrid": np.where((lexical > 0) | (cosine >= .25), .35 * lexical + .65 * cosine, -np.inf),
        }
        for mode, values in scores.items():
            ordered = [ids[i] for i in np.argsort(-values, kind="stable") if np.isfinite(values[i])]
            rank = ordered.index(expected) + 1 if expected in ordered else 0
            for group in (kind, kind + "/" + language):
                metrics.setdefault((group, mode), []).append(rank)
    for (group, mode), ranks in sorted(metrics.items()):
        print(f"{group:9} {mode:8} N={len(ranks):2} Recall@3={sum(0 < r <= 3 for r in ranks)/len(ranks):.2f} "
              f"MRR={sum(1/r for r in ranks if r)/len(ranks):.2f} Top1={ranks.count(1)/len(ranks):.2f}")
    cross = metrics["cross", "hybrid"]
    cross_keyword = metrics["cross", "keyword"]
    exact = metrics["exact", "hybrid"]
    assert sum(0 < r <= 3 for r in cross) >= 9, "cross-language hybrid Recall@3 below 0.75"
    assert sum(0 < r <= 3 for r in cross) >= 3 + sum(0 < r <= 3 for r in cross_keyword), "hybrid must improve Recall@3 by 0.25"
    assert exact.count(1) >= 5, "exact hybrid Top1 below 5/6"
    print("PASS: held-out retrieval smoke thresholds (this does not certify Android performance or language coverage)")


if __name__ == "__main__":
    main()
