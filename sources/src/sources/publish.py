"""Arma el archivo que descargan la app y la web, sin publicar nunca una lista dudosa."""

import csv
import io
from dataclasses import dataclass
from datetime import date

VERSION = 1
# Menos que esto no es una edición nueva: es una lectura incompleta.
MINIMUM = {"medicines": 300, "safetyReports": 80}
LARGEST_DROP = 0.15


@dataclass(frozen=True)
class Reading:
    source: dict[str, str]
    items: list[dict]


def compose(
    medicines: Reading | Exception, reports: Reading | Exception, previous: dict | None, today: date
) -> tuple[dict, list[str]]:
    """Une las dos lecturas. La que falló se queda con su última versión buena y con la fecha de entonces."""
    published: dict = {"version": VERSION, "checkedOn": today.isoformat()}
    problems = []
    for key, reading in (("medicines", medicines), ("safetyReports", reports)):
        last = (previous or {}).get(key)
        problem = _problem(key, reading, last)
        if problem is None and isinstance(reading, Reading):
            published[key] = {"source": reading.source, "readOn": today.isoformat(), "items": reading.items}
            continue
        problems.append(f"{key}: {problem}")
        if last:
            published[key] = last
    return published, problems


def _problem(key: str, reading: Reading | Exception, last: dict | None) -> str | None:
    if isinstance(reading, Exception):
        return str(reading) or type(reading).__name__
    count = len(reading.items)
    if count < MINIMUM[key]:
        return f"solo se leyeron {count}"
    before = len(last["items"]) if last else 0
    if count < before * (1 - LARGEST_DROP):
        return f"se leyeron {count} y la vez anterior {before}"
    return None


def merge_baseline(current: str, official: list[dict]) -> str:
    """Actualiza la lista que viaja dentro de la app. Lo que no está en el cuadro nacional se conserva con su origen."""
    rows = {row["atc"]: row for row in csv.DictReader(io.StringIO(current))}
    for item in official:
        known = rows.get(item["atc"], {}).get("strengths", "").split(";")
        strengths = dict.fromkeys(s for s in (*item["strengths"], *known) if s)
        rows[item["atc"]] = {
            "atc": item["atc"],
            "name": item["name"],
            "strengths": ";".join(strengths),
            "source": "cnmb",
        }
    out = io.StringIO()
    writer = csv.DictWriter(out, ["atc", "name", "strengths", "source"], lineterminator="\n")
    writer.writeheader()
    writer.writerows(rows[atc] for atc in sorted(rows))
    return out.getvalue()
