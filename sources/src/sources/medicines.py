"""Cuadro Nacional de Medicamentos Básicos: encuentra el documento vigente y saca de él código, nombre y concentraciones."""

import re
import sys
from collections import Counter
from dataclasses import dataclass
from pathlib import Path
from urllib.parse import urljoin

import pdfplumber

from .html import items
from .text import GOVERNMENT, fold, squeeze

ATC = re.compile(r"[A-Z]\d{2}[A-Z]{2}(\d{2})?")
# Una concentración corta y con número sirve como sugerencia. Una receta de sales o una nota, no.
STRENGTH = re.compile(r"[\d(][^•]{0,38}")
# El documento trae erratas como «10 m». Una unidad que no está aquí no se sugiere a nadie.
WORDS = {"mg", "mcg", "g", "ml", "mEq", "UI", "U", "dosis", "hora", "varillas", "de", "que", "equivale", "a"}
LOOSE = re.compile(r"\b(?:mg|mcg|g|ml|UI|U) \d")
INSULIN = "A10A"
# La app tiene su propia lista de vacunas, con el nombre que trae el carné.
VACCINES = "J07"
USES = {
    "oftalmic": " (para los ojos)",
    "cutane": " (para la piel)",
    "vaginal": " (vaginal)",
    "nasal": " (nasal)",
}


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
    forms: dict[str, set[str]] = {}
    strengths: dict[str, list[tuple[bool, str]]] = {}
    with pdfplumber.open(path) as pdf:
        for page in pdf.pages:
            for table in page.extract_tables():
                for atc, name, form, strength in _medicine_rows(table):
                    names.setdefault(atc, name)
                    forms.setdefault(atc, set()).add(fold(form))
                    found = strengths.setdefault(atc, [])
                    if strength:
                        found.append(("oral" not in fold(form), strength))
            page.close()
    repeated = Counter(names.values())
    return [
        Medicine(
            atc,
            name + (_use(forms[atc]) if repeated[name] > 1 else ""),
            list(dict.fromkeys(text for _, text in sorted(strengths[atc], key=lambda s: s[0]))),
        )
        for atc, name in names.items()
    ]


def _use(forms: set[str]) -> str:
    """La crema y la pastilla se llaman igual en el documento, y quien busca necesita distinguirlas."""
    return next((label for word, label in USES.items() if all(word in form for form in forms)), "")


def _medicine_rows(table: list[list[str | None]]):
    last = ("", "")
    for cells in table:
        atc, name, form, strength = (*(cell or "" for cell in cells[:4]), "", "", "", "")[:4]
        atc = re.sub(r"\s", "", atc)
        if not squeeze(form):
            # Las filas de grupo solo traen código y nombre.
            last = ("", "")
            continue
        if not atc and not name.strip():
            # Celdas unidas: otra presentación de la medicina de arriba.
            atc, name = last
        if atc.startswith(VACCINES):
            last = (atc, name)
        elif ATC.fullmatch(atc):
            last = (atc, name)
            yield atc, _name(name), squeeze(form), _strength(atc, strength)
        elif re.search(r"\d", strength):
            print(f"fila sin leer: {atc} {squeeze(name)} {squeeze(form)} {squeeze(strength)}", file=sys.stderr)


def _name(text: str) -> str:
    """Une las palabras que el ancho de la columna partió con guion y deja fuera la receta de los complejos."""
    text = re.sub(
        r"(\S*[a-záéíóúñ])-\n(?=[a-záéíóúñ])", lambda m: m[1] + ("-" if "-" in m[1] else ""), text, flags=re.IGNORECASE
    )
    return squeeze(re.split(r":?\s*(?:•|\(cid:127\))|\bNOTA\b", text)[0]).rstrip(" .:")


def _strength(atc: str, text: str) -> str:
    text = squeeze(re.split(r"\bnota\b", text, flags=re.IGNORECASE)[0])
    # 5.000 son cinco mil y 1'000.000 un millón, pero 0.125 no es ciento veinticinco.
    text = re.sub(r"(?<![\d.,])[1-9]\d{0,2}(?:['’.]\d{3})+(?!\d)", lambda m: re.sub(r"\D", "", m[0]), text)
    text = re.sub(r"(?<=\d),(?=\d)", ".", text).replace("mL", "ml").replace("Ul", "UI").replace("mg de +", "mg +")
    text = re.sub(r"(\d\.\d*?[1-9])0+(?!\d)", r"\1", text)
    text = re.sub(r"(?<=\d) ?%", " %", text)
    known = set(re.findall(r"[^\W\d_]+", text)) <= WORDS
    loose = LOOSE.search(text)
    if not STRENGTH.fullmatch(text) or not known or loose or (atc.startswith(INSULIN) and "UI" not in text):
        return ""
    return text
