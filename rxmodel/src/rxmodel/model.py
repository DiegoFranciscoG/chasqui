"""Red convolucional de unos 240 mil parámetros: vectores de letras, tres convoluciones y una capa de salida."""

import jax
import jax.numpy as jnp
import numpy as np

from .tokens import BUCKETS, TAG_ID, TAGS, features

EMBED = 48
HIDDEN = 64
MAX_TOKENS = 256
MAX_FEATURES = 40
#: (ancho, dilatación) de cada convolución. En conjunto cada palabra ve 8 vecinas a cada lado.
CONVOLUTIONS = ((5, 1), (3, 2), (3, 4))

Params = dict[str, jax.Array]


def init(key: jax.Array) -> Params:
    keys = jax.random.split(key, 5)
    params = {"embed": jax.random.normal(keys[0], (BUCKETS, EMBED)) * 0.1}
    channels = EMBED
    for i, (width, _) in enumerate(CONVOLUTIONS):
        scale = (2 / (width * channels)) ** 0.5
        params[f"conv{i}_w"] = jax.random.normal(keys[i + 1], (width, channels, HIDDEN)) * scale
        params[f"conv{i}_b"] = jnp.zeros(HIDDEN)
        channels = HIDDEN
    params["out_w"] = jax.random.normal(keys[4], (HIDDEN, len(TAGS))) * 0.05
    params["out_b"] = jnp.zeros(len(TAGS))
    return params


def forward(params: Params, ids: jax.Array, mask: jax.Array, drop: jax.Array | None = None) -> jax.Array:
    """`ids` es [lote, palabra, rasgo] con -1 de relleno; devuelve [lote, palabra, etiqueta]."""
    present = (ids >= 0)[..., None]
    vectors = jnp.where(present, params["embed"][jnp.maximum(ids, 0)], 0.0)
    x = vectors.sum(axis=2) / jnp.maximum(present.sum(axis=2), 1)
    if drop is not None:
        x = x * jax.random.bernoulli(drop, 0.85, x.shape) / 0.85
    for i, (_, dilation) in enumerate(CONVOLUTIONS):
        x = x * mask[..., None]
        y = jax.lax.conv_general_dilated(
            x, params[f"conv{i}_w"], (1,), "SAME", rhs_dilation=(dilation,), dimension_numbers=("NWC", "WIO", "NWC")
        )
        y = jax.nn.relu(y + params[f"conv{i}_b"])
        x = y if i == 0 else x + y
    return x @ params["out_w"] + params["out_b"]


def encode(examples) -> tuple[np.ndarray, np.ndarray, np.ndarray]:
    """Convierte ejemplos en matrices de tamaño fijo: rasgos, máscara de palabras y etiquetas."""
    ids = np.full((len(examples), MAX_TOKENS, MAX_FEATURES), -1, np.int32)
    mask = np.zeros((len(examples), MAX_TOKENS), np.float32)
    tags = np.zeros((len(examples), MAX_TOKENS), np.int32)
    for row, example in enumerate(examples):
        for col in range(min(len(example.tokens), MAX_TOKENS)):
            found = features(example.tokens, col)[:MAX_FEATURES]
            ids[row, col, : len(found)] = found
            mask[row, col] = 1
            tags[row, col] = TAG_ID[example.tags[col]]
    return ids, mask, tags


def decode(logits: np.ndarray) -> list[str]:
    """Viterbi con una sola regla: `I-X` solo puede seguir a `B-X` o a `I-X`."""
    count = len(TAGS)
    allowed = np.array([
        [not t.startswith("I-") or p[2:] == t[2:] for t in TAGS] for p in TAGS
    ])  # fmt: skip
    score = np.where([t.startswith("I-") for t in TAGS], -np.inf, logits[0])
    back = np.zeros((len(logits), count), np.int32)
    for i in range(1, len(logits)):
        options = np.where(allowed, score[:, None], -np.inf)
        back[i] = options.argmax(axis=0)
        score = options.max(axis=0) + logits[i]
    best = int(score.argmax())
    path = [best]
    for i in range(len(logits) - 1, 0, -1):
        best = int(back[i, best])
        path.append(best)
    return [TAGS[i] for i in reversed(path)]


def spans(tags: list[str]) -> set[tuple[int, int, str]]:
    """Tramos (inicio, fin, entidad) que forman las etiquetas."""
    found: set[tuple[int, int, str]] = set()
    start = 0
    for i, tag in enumerate([*tags, "O"]):
        inside = tag.startswith("I-") and i > 0 and tags[i - 1][2:] == tag[2:]
        if not inside:
            if i > 0 and tags[i - 1] != "O":
                found.add((start, i, tags[i - 1][2:]))
            start = i
    return found
