"""Lee las dos fuentes oficiales y escribe el archivo que descargan la app y la web.

python -m sources --out catalogos/v1.json [--previous https://…/v1.json] [--update-catalog] [--review]
"""

import argparse
import csv
import json
import sys
import tempfile
import time
import urllib.error
import urllib.request
from collections.abc import Callable
from dataclasses import asdict
from datetime import UTC, datetime, timedelta
from pathlib import Path

from .medicines import Medicine, find_document, read_medicines
from .publish import Reading, compose, merge_baseline
from .reports import read_reports
from .review import review

MEDICINES_PAGE = "https://cnmb.gob.ec/es"
REPORTS_PAGE = "https://www.controlsanitario.gob.ec/reportes-de-farmacovigilancia/"
ECUADOR = timedelta(hours=-5)
LARGEST_FILE = 60_000_000


def fetch(url: str, attempts: int = 3) -> bytes:
    request = urllib.request.Request(url, headers={"User-Agent": "chasqui-catalogos/1.0"})
    for attempt in range(1, attempts + 1):
        try:
            with urllib.request.urlopen(request, timeout=60) as response:
                body = response.read(LARGEST_FILE + 1)
            if len(body) > LARGEST_FILE:
                raise ValueError(f"{url} pesa demasiado")
            return body
        except (urllib.error.URLError, TimeoutError, ConnectionError) as error:
            # Un 404 no se arregla insistiendo.
            if attempt == attempts or (isinstance(error, urllib.error.HTTPError) and error.code < 500):
                raise
            time.sleep(5 * attempt)
    raise AssertionError("sin intentos")


def medicines_from_web() -> Reading:
    document = find_document(fetch(MEDICINES_PAGE).decode("utf-8", "replace"), MEDICINES_PAGE)
    with tempfile.TemporaryDirectory() as folder:
        path = Path(folder, "cuadro.pdf")
        path.write_bytes(fetch(document.url))
        return Reading({"name": document.name, "url": document.url}, [asdict(m) for m in read_medicines(path)])


def reports_from_web(medicines: list[Medicine]) -> Reading:
    page = fetch(REPORTS_PAGE).decode("utf-8", "replace")
    source = {"name": "Reportes de seguridad de ARCSA", "url": REPORTS_PAGE}
    return Reading(source, [asdict(r) for r in read_reports(page, medicines)])


def attempt(read: Callable[[], Reading]) -> Reading | Exception:
    try:
        return read()
    except Exception as error:
        return error


def previous_version(url: str | None) -> dict | None:
    if not url:
        return None
    try:
        return json.loads(fetch(url))
    except (urllib.error.URLError, ValueError, OSError):
        return None


def known_medicines(reading: Reading | Exception, previous: dict | None, baseline: Path) -> list[Medicine]:
    """Nombres con los que se reconoce a qué medicina se refiere cada reporte."""
    with baseline.open(encoding="utf-8") as file:
        known = [Medicine(row["atc"], row["name"], []) for row in csv.DictReader(file)]
    items = reading.items if isinstance(reading, Reading) else (previous or {}).get("medicines", {}).get("items", [])
    return known + [Medicine(item["atc"], item["name"], []) for item in items]


def main() -> int:
    parser = argparse.ArgumentParser(prog="sources", description=__doc__)
    parser.add_argument("--out", type=Path, required=True)
    parser.add_argument("--previous", help="dirección de la versión publicada, por si una fuente no responde")
    parser.add_argument("--catalog", type=Path, default=Path("catalogs/medicines.csv"))
    parser.add_argument("--update-catalog", action="store_true", help="actualiza también la lista que viaja en la app")
    parser.add_argument("--review", action="store_true", help="escribe todo lo leído, para compararlo con el original")
    options = parser.parse_args()

    previous = previous_version(options.previous)
    medicines = attempt(medicines_from_web)
    reports = attempt(lambda: reports_from_web(known_medicines(medicines, previous, options.catalog)))
    today = (datetime.now(UTC) + ECUADOR).date()
    published, problems = compose(medicines, reports, previous, today)

    options.out.parent.mkdir(parents=True, exist_ok=True)
    options.out.write_text(json.dumps(published, ensure_ascii=False, separators=(",", ":")), encoding="utf-8")
    if options.update_catalog and "medicines" in published:
        text = merge_baseline(options.catalog.read_text(encoding="utf-8"), published["medicines"]["items"])
        options.catalog.write_text(text, encoding="utf-8")

    for key in ("medicines", "safetyReports"):
        if key in published:
            print(f"{key}: {len(published[key]['items'])}, leídos el {published[key]['readOn']}")
    if options.review:
        print("\n".join(review(published)))
    for problem in problems:
        print(f"::warning::{problem}")
    # Solo es un error quedarse sin ninguna lista: con una vieja la app sigue funcionando.
    return 0 if {"medicines", "safetyReports"} & set(published) else 1


if __name__ == "__main__":
    sys.exit(main())
