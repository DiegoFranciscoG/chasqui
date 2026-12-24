import json
import sys
from pathlib import Path

import pytest

import sources.__main__ as program
from sources.publish import MINIMUM

PDF = "https://www.conasa.gob.ec/cuadro.pdf"
REPORT = "https://www.controlsanitario.gob.ec/wp-content/uploads/downloads/2026/05/OMEPRAZOL.pdf"
LIVE = "https://diegofranciscog.github.io/chasqui/catalogos/v1.json"


@pytest.fixture
def run(document: Path, tmp_path: Path, monkeypatch, capsys):
    """Corre el programa completo contra copias locales de las dos páginas."""
    web = {
        program.MEDICINES_PAGE: f'<a href="{PDF}"><b>Cuadro Nacional de Medicamentos Básicos</b></a>'.encode(),
        PDF: document.read_bytes(),
        program.REPORTS_PAGE: f'<ul><li><a href="{REPORT}">Reporte de Seguridad No. 119 – OMEPRAZOL</a></li></ul>'.encode(),
    }
    catalog = tmp_path / "medicines.csv"
    catalog.write_text("atc,name,strengths,source\nA02BA02,Ranitidina,150 mg,atc\n", encoding="utf-8")
    for key in MINIMUM:
        monkeypatch.setitem(MINIMUM, key, 1)

    def fetch(url: str) -> bytes:
        if url not in web:
            raise OSError("sin respuesta")
        return web[url]

    monkeypatch.setattr(program, "fetch", fetch)

    def go(*extra: str) -> tuple[int, dict, str]:
        out = tmp_path / "catalogos" / "v1.json"
        monkeypatch.setattr(sys, "argv", ["sources", "--out", str(out), "--catalog", str(catalog), *extra])
        code = program.main()
        return code, json.loads(out.read_text(encoding="utf-8")), capsys.readouterr().out

    go.web, go.catalog = web, catalog
    return go


def test_reads_both_pages_and_ties_the_report_to_the_medicine(run):
    code, published, _ = run()
    assert code == 0
    assert len(published["medicines"]["items"]) == 18
    assert published["medicines"]["source"]["url"] == PDF
    assert published["safetyReports"]["items"][0]["atc"] == ["A02BC01"]


def test_the_list_inside_the_app_changes_only_when_asked(run):
    run()
    assert "Omeprazol" not in run.catalog.read_text(encoding="utf-8")
    run("--update-catalog")
    assert "A02BC01,Omeprazol,20 mg;40 mg,cnmb" in run.catalog.read_text(encoding="utf-8")


def test_a_page_that_is_down_is_covered_by_the_published_version(run):
    _, before, _ = run()
    run.web[LIVE] = json.dumps(before).encode()
    del run.web[program.MEDICINES_PAGE]
    code, published, log = run("--previous", LIVE)
    assert code == 0
    assert published["medicines"] == before["medicines"]
    assert "::warning::medicines: sin respuesta" in log


def test_with_everything_down_the_run_fails(run):
    run.web.clear()
    assert run("--previous", LIVE)[0] == 1
