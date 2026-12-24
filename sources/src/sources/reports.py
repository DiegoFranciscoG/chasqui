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
    "algunos progestagenos": ["G03AC06", "G03DA02", "G03DB01", "G03DB03", "G03DB04", "G03DB06", "G03DB07", "G03HA01"],
    "antagonistas del receptor de angiotensina ii": ["C09C", "C09D"],
    "anticoagulantes orales directos": ["B01AE07", "B01AF"],
    "contraste yodados": ["V08A"],
    "corticosteroides topicos": ["D07"],
    "cotrimoxazol": ["J01EE01"],
    "descongestionantes nasales": ["R01AA"],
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


@dataclass(frozen=True)
class Report:
    number: int | None
    title: str
    date: str
    url: str
    atc: list[str]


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
    number = prefix["number"]
    return Report(int(number) if number else None, _calm(subject), date, url, _codes(subject, index))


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
        name = re.sub(r"\s*\(.*", "", fold(medicine.name))
        if len(medicine.atc) == 7 and len(name) > 4:
            index.setdefault(name, []).append(medicine.atc)
    return index


def _codes(subject: str, index: dict[str, list[str]]) -> list[str]:
    text = fold(subject)
    names = index | FAMILIES
    hits = [
        code for name, codes in names.items() if re.search(rf"(?<!\w){re.escape(name)}(?!\w)", text) for code in codes
    ]
    return sorted(set(hits))
