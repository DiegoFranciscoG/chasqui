"""Entrena, mide y exporta: `python -m rxmodel.train --out ../core/src/commonMain/resources`."""

import argparse
import json
import time
from pathlib import Path

import jax
import jax.numpy as jnp
import numpy as np
import optax

from .export import golden, quantize, write_model
from .model import MAX_TOKENS, decode, encode, forward, init, spans
from .synth import LAYOUTS, dataset, split_drugs, two_parts
from .tokens import ENTITIES


def batches(count: int, size: int, rng: np.random.Generator):
    order = rng.permutation(count)
    for start in range(0, count - size + 1, size):
        yield order[start : start + size]


def fit(examples, epochs: int, size: int = 64, seed: int = 0):
    ids, mask, tags = encode(examples)
    steps = epochs * (len(examples) // size)
    optimizer = optax.adamw(optax.warmup_cosine_decay_schedule(1e-4, 4e-3, steps // 20, steps, 2e-5), weight_decay=1e-3)

    def loss(params, ids, mask, tags, key):
        cost = optax.softmax_cross_entropy_with_integer_labels(forward(params, ids, mask, key), tags)
        return (cost * mask).sum() / mask.sum()

    @jax.jit
    def step(params, state, ids, mask, tags, key):
        value, grads = jax.value_and_grad(loss)(params, ids, mask, tags, key)
        updates, state = optimizer.update(grads, state, params)
        return optax.apply_updates(params, updates), state, value

    key = jax.random.key(seed)
    params = init(key)
    state = optimizer.init(params)
    rng = np.random.default_rng(seed)
    for epoch in range(epochs):
        started, values = time.time(), []
        for rows in batches(len(examples), size, rng):
            key, drop = jax.random.split(key)
            params, state, value = step(params, state, ids[rows], mask[rows], tags[rows], drop)
            values.append(value)
        print(
            f"época {epoch + 1}: pérdida {float(jnp.stack(values).mean()):.4f} en {time.time() - started:.0f} s",
            flush=True,
        )
    return params


def measure(params, examples) -> dict:
    """F1 por tramo exacto: si falta o sobra una palabra, cuenta como error."""
    hits, predicted, real = ({e: 0 for e in ENTITIES} for _ in range(3))
    run = jax.jit(forward)
    whole = 0
    for start in range(0, len(examples), 100):
        part = examples[start : start + 100]
        ids, mask, _ = encode(part)
        logits = np.asarray(run(params, ids, mask))
        for row, example in enumerate(part):
            length = min(len(example.tokens), MAX_TOKENS)
            guess, truth = spans(decode(logits[row, :length])), spans(example.tags[:length])
            whole += guess == truth
            for group, counter in ((guess & truth, hits), (guess, predicted), (truth, real)):
                for _, _, entity in group:
                    counter[entity] += 1

    def f1(hit: int, guess: int, truth: int) -> float:
        return round(2 * hit / max(guess + truth, 1), 4)

    return {
        "recetas": len(examples),
        "f1": f1(sum(hits.values()), sum(predicted.values()), sum(real.values())),
        "recetas_perfectas": round(whole / len(examples), 4),
        "por_dato": {e: f1(hits[e], predicted[e], real[e]) for e in ENTITIES},
    }


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--out", type=Path, required=True)
    parser.add_argument("--report", type=Path, default=Path("reports/metrics.json"))
    parser.add_argument("--count", type=int, default=16000)
    parser.add_argument("--epochs", type=int, default=8)
    args = parser.parse_args()

    seen, unseen = split_drugs()
    noise = 0.02
    params = quantize(fit(dataset(args.count, 1, seen, noise, invented=0.35), args.epochs))
    report = {
        "nombres_conocidos_sin_ruido": measure(params, dataset(800, 2, seen, 0.0)),
        "nombres_nunca_vistos_sin_ruido": measure(params, dataset(800, 3, unseen, 0.0)),
        "nombres_nunca_vistos_con_ruido": measure(params, dataset(800, 4, unseen, 0.04)),
    }
    without = [layout for layout in LAYOUTS if layout is not two_parts]
    held = fit(dataset(args.count // 2, 5, seen, noise, 0.35, without), max(args.epochs // 2, 2))
    report["formato_nunca_visto"] = measure(held, dataset(400, 6, unseen, 0.0, layouts=(two_parts,)))

    args.out.mkdir(parents=True, exist_ok=True)
    size = write_model(params, args.out / "rxmodel.bin")
    report["tamaño_bytes"] = size
    golden(params, dataset(12, 7, unseen, 0.04), args.out / "golden.json")
    args.report.parent.mkdir(parents=True, exist_ok=True)
    args.report.write_text(json.dumps(report, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print(json.dumps(report, ensure_ascii=False, indent=2))


if __name__ == "__main__":
    main()
