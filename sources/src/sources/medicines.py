"""Cuadro Nacional de Medicamentos Básicos: encuentra el documento vigente y saca de él código, nombre y concentraciones."""

import re
from dataclasses import dataclass
from pathlib import Path
from urllib.parse import urljoin

import pdfplumber

from .html import items
from .text import GOVERNMENT, fold, squeeze

ATC = re.compile(r"[A-Z]\d{2}[A-Z]{2}(\d{2})?")
# Una concentración corta y con número sirve como sugerencia. Una receta de sales o una nota, no.
STRENGTH = re.compile(r"[\d(][^•]{0,38}")


@dataclass(frozen=True)
class Medicine:
    atc: str
    name: str
    strengths: list[str]


@dataclass(frozen=True)
class Document:
    name: str
    url: str


def find_document(page: str, base: str) -> Document:
    """El enlace cambia de nombre con cada revisión, así que se busca por su texto en la página oficial."""
    for item in items(page):
        for link in item.links:
            url = urljoin(base, link.url)
            if "cuadro nacional de medicamentos" in fold(squeeze(link.text)) and url.lower().endswith(".pdf"):
                if not GOVERNMENT.match(url):
                    raise LookupError(f"El documento está fuera de un sitio oficial: {url}")
                return Document(", ".join(squeeze(part) for part in link.parts), url)
    raise LookupError("La página ya no enlaza el Cuadro Nacional de Medicamentos Básicos")


def read_medicines(path: Path) -> list[Medicine]:
    names: dict[str, str] = {}
    strengths: dict[str, list[tuple[bool, str]]] = {}
    with pdfplumber.open(path) as pdf:
        for page in pdf.pages:
            for table in page.extract_tables():
                for atc, name, form, strength in _medicine_rows(table):
                    names.setdefault(atc, name)
                    found = strengths.setdefault(atc, [])
                    if strength:
                        found.append(("oral" not in fold(form), strength))
            page.close()
    return [
        Medicine(atc, name, list(dict.fromkeys(text for _, text in sorted(strengths[atc], key=lambda s: s[0]))))
        for atc, name in names.items()
    ]


def _medicine_rows(table: list[list[str | None]]):
    for cells in table:
        atc, name, form, strength = (*(cell or "" for cell in cells[:4]), "", "", "", "")[:4]
        # Las filas de grupo solo traen código y nombre.
        if ATC.fullmatch(atc := atc.strip()) and squeeze(form):
            yield atc, _mend(name), squeeze(form), _strength(strength)


def _mend(text: str) -> str:
    """Une las palabras que el ancho de la columna partió con guion."""
    return squeeze(re.sub(r"(?<=[a-záéíóúñ])-\n(?=[a-záéíóúñ])", "", text))


def _strength(text: str) -> str:
    text = squeeze(re.split(r"\bnota\b", text, flags=re.IGNORECASE)[0])
    text = re.sub(r"(?<=\d)\.(?=\d{3}\b)", "", text)
    text = re.sub(r"(?<=\d),(?=\d)", ".", text).replace("mL", "ml")
    return text if STRENGTH.fullmatch(text) else ""
