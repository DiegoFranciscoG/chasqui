"""Reportes de seguridad de ARCSA: número, asunto, fecha y las medicinas a las que se refieren."""

import re
from collections.abc import Iterable
from dataclasses import dataclass

from .html import Item, items
from .medicines import Medicine
from .text import GOVERNMENT, fold, squeeze

PREFIX = re.compile(
    r"(Reporte de Seguridad\s*N\s*[°o]?\s*\.?\s*(?P<number>\d+)|Nota Informativa)[\s:–-]*", re.IGNORECASE
)
DAY = re.compile(r"(\d{2})-(\d{2})-(20\d{2})(?=\D*\.pdf$)", re.IGNORECASE)
MONTH = re.compile(r"/(20\d{2})/(\d{2})/")
ACRONYMS = (
    "GLP-1",
    "SGLT2",
    "COVID-19",
    "ANSM",
    "EMA",
    "AstraZeneca",
    "Duchenne",
    "CDK4",
    "JAK",
    "AINE",
    "AINEs",
    "ARA",
    "II",
    "FDA",
    "TRH",
    "NOIANA",
    "HEA",
    "Kounis",
)

# Los reportes sobre una familia no nombran cada medicina. La OMS agrupa esas familias en ATC.
FAMILIES = {
    "agonistas del receptor glp-1": ["A10BJ"],
    "aine": ["M01A"],
    "aines": ["M01A"],
    "antagonistas del receptor de angiotensina ii": ["C09C", "C09D"],
    "anticoagulantes orales directos": ["B01AE07", "B01AF"],
    "contraste yodados": ["V08A"],
    "corticosteroides topicos": ["D07"],
    "cotrimoxazol": ["J01EE01"],
    "estatinas": ["C10AA", "C10B"],
    "fluoroquinolonas": ["J01MA"],
    "inhibidores de bomba de protones": ["A02BC"],
    "inhibidores de cdk4": ["L01EF"],
    "inhibidores de jak": ["L04AF"],
    "inhibidores de la sglt2": ["A10BK"],
    "inhibidores de sglt2": ["A10BK"],
    "opioides": ["N02A"],
    "quinolonas": ["J01MA"],
    "terapia de reemplazo hormonal": ["G03C", "G03F"],
    "valproato": ["N03AG01"],
}

# Reportes leídos uno por uno, porque su título abarca más o menos medicinas que el documento.
# Los que no llevan número se reconocen por el nombre del archivo.
REVIEWED: dict[int | str, list[str]] = {
    118: ["A10BJ", "A10BX16"],
    117: ["G03AC06", "G03AC09", "G03DA02", "G03DB03", "G03DB04", "G03DB06", "G03DB07", "G03HA01"],
    116: ["R01AA05", "R01AA07"],
    115: ["L01EL01", "L01EL02", "L01EL03"],
    88: ["D10AD04", "D10BA01"],
    "Nota-Informativa-ANSM-comunica-en-el-tratamiento-con-colchicina-para-la-gota-una-nueva-dosis-mas-baja-"
    "y-un-mensaje-de-advertencia-en-las-cajas.pdf": ["M04AC01"],
}

# Cremas, gotas para los ojos o la nariz y óvulos: comparten nombre con pastillas a las que el reporte no se refiere.
LOCAL = ("D", "G01", "R01", "S")
LOCAL_USE = re.compile(r"\b(topic|nasal|oftalmic|vaginal|cutane)")
MIXTURE = re.compile(r"\bcombinacion de\b")
GENERIC = {"combinaciones"}
SALT = re.compile(r"(, (carbonato|acetato)| (sodic|potasic)[oa])$")


@dataclass(frozen=True)
class Report:
    number: int | None
    title: str
    date: str
    url: str
    atc: list[str]
    # No se sabe a qué medicina corresponde: se publica en la lista y no se pone junto a ninguna.
    general: bool = False


def read_reports(page: str, medicines: Iterable[Medicine]) -> list[Report]:
    index = _index(medicines)
    found = [report for item in items(page)[1:] if (report := _report(item, index))]
    unique = {(report.number, report.url): report for report in found}
    return sorted(unique.values(), key=lambda r: (r.date, r.number or 0), reverse=True)


def _report(item: Item, index: dict[str, list[str]]) -> Report | None:
    prefix = PREFIX.search(squeeze(item.text))
    if not prefix or not item.links:
        return None
    subject = squeeze(item.text)[prefix.end() :]
    # A veces el prefijo enlaza a otro reporte: vale el enlace con más texto del asunto.
    link = max(item.links, key=lambda a: len(PREFIX.sub("", squeeze(a.text))))
    url = link.url.strip().replace("http://", "https://", 1)
    date = _date(url)
    if not subject or not date or not GOVERNMENT.match(url):
        return None
    number = int(prefix["number"]) if prefix["number"] else None
    codes = _codes(number or url.rsplit("/", 1)[-1], subject, index)
    return Report(number, _calm(subject), date, url, codes or [], general=codes is None)


def _date(url: str) -> str | None:
    if (day := DAY.search(url)) and int(day[2]) <= 12 and int(day[1]) <= 31:
        return f"{day[3]}-{day[2]}-{day[1]}"
    month = MONTH.search(url)
    return f"{month[1]}-{month[2]}" if month else None


def _calm(title: str) -> str:
    """Los títulos vienen en mayúsculas. Se pasan a oración y se devuelven las siglas."""
    text = title.lower()
    for acronym in ACRONYMS:
        text = re.sub(rf"(?<!\w){re.escape(acronym.lower())}(?!\w)", acronym, text)
    return text[:1].upper() + text[1:]


def _index(medicines: Iterable[Medicine]) -> dict[str, list[str]]:
    """Nombre sin tildes a códigos. Solo medicinas con código completo: los grupos traen nombres demasiado generales."""
    index: dict[str, list[str]] = {}
    for medicine in medicines:
        name = SALT.sub("", re.sub(r"\s*\(.*", "", fold(medicine.name)))
        if len(medicine.atc) == 7 and len(name) > 4 and name not in GENERIC:
            index.setdefault(name, []).append(medicine.atc)
    return index


def _codes(key: int | str, subject: str, index: dict[str, list[str]]) -> list[str] | None:
    """Medicinas a las que se refiere el reporte, o None si el título no alcanza para saberlo.

    Un aviso junto a la medicina equivocada puede hacer que alguien la deje. Ante la duda, no se pone.
    """
    if key in REVIEWED:
        return REVIEWED[key]
    text = fold(subject)
    if isinstance(key, str) or MIXTURE.search(text):
        return None
    names = index | FAMILIES
    spans = {m.span(): name for name in names for m in re.finditer(rf"(?<!\w){re.escape(name)}(?!\w)", text)}
    whole = [name for span, name in spans.items() if not any(_inside(span, other) for other in spans)]
    codes = {code for name in whole for code in names[name]}
    local = {code for code in codes if code.startswith(LOCAL)}
    if codes and LOCAL_USE.search(text):
        return sorted(local) or None
    return sorted(codes - local or local)


def _inside(span: tuple[int, int], other: tuple[int, int]) -> bool:
    return span != other and other[0] <= span[0] and span[1] <= other[1]
