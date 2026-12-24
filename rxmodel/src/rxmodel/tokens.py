"""Separación en palabras y rasgos. `RxFeatures.kt` repite esta lógica: si cambia una, cambia la otra."""

import re
import unicodedata

ENTITIES = ("DRUG", "STRENGTH", "FORM", "QUANTITY", "TAKE", "FREQUENCY", "DURATION", "ROUTE")
TAGS = ("O", *(f"{prefix}-{name}" for name in ENTITIES for prefix in ("B", "I")))
TAG_ID = {tag: i for i, tag in enumerate(TAGS)}

BUCKETS = 4096
_TOKEN = re.compile(r"\d+(?:[.,]\d+)?|[^\W\d_]+|\n|[^\s\w]|_")
_ACCENTS = str.maketrans("áàäâéèëêíìïîóòöôúùüûñ", "aaaaeeeeiiiioooouuuun")


def tokenize(text: str) -> list[str]:
    return _TOKEN.findall(unicodedata.normalize("NFC", text))


def fold(word: str) -> str:
    return word.lower().translate(_ACCENTS)


def fnv1a(text: str) -> int:
    value = 0x811C9DC5
    for byte in text.encode():
        value = ((value ^ byte) * 0x01000193) & 0xFFFFFFFF
    return value


def features(tokens: list[str], index: int) -> list[int]:
    """Casillas de la tabla de vectores que describen una palabra: sus letras y su forma."""
    word = tokens[index]
    if word == "\n":
        names = ["#newline"]
    elif word[0].isdigit():
        whole = word.replace(",", ".").split(".")[0]
        size = "small" if len(whole) == 1 else f"digits{min(len(whole), 5)}"
        names = ["#number", f"#{size}", *(["#decimal"] if len(whole) != len(word) else [])]
        if len(word) <= 2:
            names.append(f"={word}")
    elif not word[0].isalpha():
        names = ["#symbol", f"={word}"]
    else:
        plain = f"<{fold(word)}>"
        names = [f"={plain}"]
        names += [plain[i : i + n] for n in (2, 3, 4) for i in range(len(plain) - n + 1)]
        names.append(f"#length{min(len(word), 8)}")
        if word.isupper():
            names.append("#upper")
        elif word[0].isupper():
            names.append("#capital")
    if index == 0 or tokens[index - 1] == "\n":
        names.append("#line-start")
    return [fnv1a(name) % BUCKETS for name in names]
