"""Limpieza de texto común a las dos fuentes."""

import re
import unicodedata

GOVERNMENT = re.compile(r"https?://([a-z0-9-]+\.)+gob\.ec/", re.IGNORECASE)


def squeeze(text: str) -> str:
    return re.sub(r"\s+", " ", text).strip()


def fold(text: str) -> str:
    """Minúsculas y sin tildes, para comparar."""
    plain = unicodedata.normalize("NFD", text.lower())
    return "".join(c for c in plain if not unicodedata.combining(c))
