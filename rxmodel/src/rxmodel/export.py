"""Guarda los pesos en 8 bits para que el modelo ocupe poco y se lea igual en Android, iOS y la web.

Formato, en little-endian: `RXM1`, número de matrices (u8) y por cada una: largo del nombre (u8), nombre,
número de dimensiones (u8), dimensiones (u32), escala (f32) y los valores (i8).
"""

import json
import struct
from pathlib import Path

import jax.numpy as jnp
import numpy as np

from .model import Params, decode, encode, forward

MAGIC = b"RXM1"


def _scale(values: np.ndarray) -> float:
    return float(np.float32(np.abs(values).max() / 127))


def quantize(params: Params) -> Params:
    """Redondea a 8 bits aquí mismo, para medir exactamente el modelo que se entrega."""
    out = {}
    for name, value in params.items():
        array = np.asarray(value, np.float32)
        scale = _scale(array)
        out[name] = jnp.asarray(np.clip(np.round(array / scale), -127, 127).astype(np.float32) * np.float32(scale))
    return out


def write_model(params: Params, path: Path) -> int:
    blob = bytearray(MAGIC + struct.pack("<B", len(params)))
    for name, value in sorted(params.items()):
        array = np.asarray(value, np.float32)
        scale = _scale(array)
        encoded = name.encode()
        blob += struct.pack("<B", len(encoded)) + encoded + struct.pack("<B", array.ndim)
        blob += struct.pack(f"<{array.ndim}I", *array.shape) + struct.pack("<f", scale)
        blob += np.clip(np.round(array / scale), -127, 127).astype(np.int8).tobytes()
    path.write_bytes(blob)
    return len(blob)


def golden(params: Params, examples, path: Path) -> None:
    """Respuestas de referencia para comprobar que Kotlin calcula lo mismo que Python."""
    cases = []
    for example in examples:
        ids, mask, _ = encode([example])
        logits = np.asarray(forward(params, ids, mask))[0, : len(example.tokens)]
        cases.append(
            {
                "tokens": example.tokens,
                "first_logits": [round(float(v), 4) for v in logits[0]],
                "tags": decode(logits),
            }
        )
    path.write_text(json.dumps(cases, ensure_ascii=False), encoding="utf-8")
