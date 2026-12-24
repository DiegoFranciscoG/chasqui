import json
import struct
from pathlib import Path

import numpy as np
import pytest

from rxmodel.export import quantize, write_model
from rxmodel.model import MAX_FEATURES, decode, encode, forward, spans
from rxmodel.synth import LAYOUTS, dataset, split_drugs
from rxmodel.tokens import BUCKETS, TAGS, features, fnv1a, tokenize

ROOT = Path(__file__).parents[1]


def read_model(path: Path) -> dict[str, np.ndarray]:
    """Lee el archivo como lo hace la app, sin usar el código que lo escribió."""
    blob = path.read_bytes()
    assert blob[:4] == b"RXM1"
    at, out = 5, {}
    for _ in range(blob[4]):
        end = at + 1 + blob[at]
        name = blob[at + 1 : end].decode()
        rank = blob[end]
        *shape, scale = struct.unpack_from(f"<{rank}If", blob, end + 1)
        at = end + 1 + 4 * rank + 4
        size = int(np.prod(shape))
        out[name] = np.frombuffer(blob, np.int8, size, at).reshape(shape).astype(np.float32) * scale
        at += size
    assert at == len(blob)
    return out


@pytest.fixture(scope="module")
def shipped() -> dict[str, np.ndarray]:
    return read_model(ROOT / "weights/rxmodel.bin")


def test_words_numbers_and_signs_are_split():
    assert tokenize("Tomar 1 tab. c/8h\n0,5 mg") == ["Tomar", "1", "tab", ".", "c", "/", "8", "h", "\n", "0,5", "mg"]


def test_hash_is_the_published_fnv1a():
    # Valores de referencia de la especificación de FNV, para que Kotlin y Python caigan en la misma casilla.
    assert fnv1a("") == 0x811C9DC5
    assert fnv1a("a") == 0xE40C292C
    assert fnv1a("foobar") == 0xBF9CF968


def test_features_ignore_accents_and_stay_in_the_table():
    plain, accented = features(["losartan"], 0), features(["losartán"], 0)
    assert plain == accented
    assert all(0 <= f < BUCKETS for f in plain)
    assert len(plain) <= MAX_FEATURES


def test_reserved_names_never_reach_training():
    seen, unseen = split_drugs()
    assert not set(seen) & set(unseen)
    assert split_drugs() == (seen, unseen)


@pytest.mark.parametrize("layout", LAYOUTS)
def test_every_layout_labels_what_it_writes(layout):
    for example in dataset(60, 3, split_drugs()[0], 0.0, layouts=(layout,)):
        assert len(example.tokens) == len(example.tags)
        found = {entity for _, _, entity in spans(example.tags)}
        assert "DRUG" in found
        previous = "O"
        for tag in example.tags:
            assert not tag.startswith("I-") or previous[2:] == tag[2:]
            previous = tag


def test_same_seed_writes_the_same_prescriptions():
    drugs = split_drugs()[0]
    assert dataset(5, 9, drugs, 0.02) == dataset(5, 9, drugs, 0.02)


def test_decoder_never_continues_what_it_did_not_start():
    rng = np.random.default_rng(4)
    for _ in range(20):
        previous = "O"
        for tag in decode(rng.normal(size=(30, len(TAGS)))):
            assert not tag.startswith("I-") or previous[2:] == tag[2:]
            previous = tag


def test_the_file_keeps_the_quantized_weights(tmp_path):
    params = {"a": np.linspace(-1, 2, 12, dtype=np.float32).reshape(3, 4), "b": np.array([0.5, -0.25], np.float32)}
    path = tmp_path / "model.bin"
    assert write_model(quantize(params), path) == path.stat().st_size
    read = read_model(path)
    for name, value in quantize(params).items():
        np.testing.assert_allclose(read[name], value, atol=1e-6)


def test_the_shipped_model_gives_the_reference_answers(shipped):
    for case in json.loads((ROOT / "weights/golden.json").read_text(encoding="utf-8")):
        example = type("Case", (), {"tokens": case["tokens"], "tags": case["tags"]})
        ids, mask, _ = encode([example])
        logits = np.asarray(forward(shipped, ids, mask))[0, : len(case["tokens"])]
        np.testing.assert_allclose(logits[0], case["first_logits"], atol=2e-3)
        assert decode(logits) == case["tags"]


def test_the_shipped_model_is_as_good_as_the_report(shipped):
    report = json.loads((ROOT / "reports/metrics.json").read_text(encoding="utf-8"))
    examples = dataset(200, 3, split_drugs()[1], 0.0)
    ids, mask, _ = encode(examples)
    logits = np.asarray(forward(shipped, ids, mask))
    whole = sum(spans(decode(logits[i, : len(e.tokens)])) == spans(e.tags) for i, e in enumerate(examples)) / len(
        examples
    )
    assert whole == pytest.approx(report["nombres_nunca_vistos_sin_ruido"]["recetas_perfectas"], abs=0.05)
