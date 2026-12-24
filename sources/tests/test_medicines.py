from pathlib import Path

import pytest

from sources.medicines import Medicine, find_document, read_medicines


@pytest.fixture
def medicines(document: Path) -> dict[str, Medicine]:
    found = read_medicines(document)
    assert len(found) == len({m.atc for m in found}), "cada código una sola vez"
    return {m.atc: m for m in found}


def test_reads_each_medicine_once_and_skips_groups(medicines):
    assert list(medicines) == ["A02AF01", "A02BC01", "A07CA", "B01AB01", "B01AC06", "C03AA03"]


def test_strengths_are_joined_with_the_oral_ones_first(medicines):
    assert medicines["A02BC01"].strengths == ["20 mg", "40 mg"]


def test_names_broken_by_the_column_width_are_mended(medicines):
    assert medicines["C03AA03"].name == "Hidroclorotiazida"
    assert medicines["B01AB01"].name == "Heparina (no fraccionada)"
    assert medicines["A02AF01"].name == "Magaldrato con simeticona (Hidróxido de Al y Mg)"


def test_numbers_use_the_same_notation_as_the_app(medicines):
    assert medicines["B01AB01"].strengths == ["5000 UI/ml"]
    assert medicines["C03AA03"].strengths == ["12.5 mg", "25 mg"]


def test_a_recipe_or_a_note_is_not_a_strength(medicines):
    assert medicines["A07CA"].strengths == []


def test_finds_the_current_document_in_the_official_page():
    page = """
      <a href="https://www.conasa.gob.ec/manual.pdf">Manual de procedimientos CONAMEI</a>
      <a href="https://www.conasa.gob.ec/2028/13/Cuadro%20Nacional.pdf"><svg></svg><span>Cuadro Nacional de
        Medicamentos Básicos</span><span>Décima Tercera Revisión</span></a>
    """
    found = find_document(page, "https://cnmb.gob.ec/es")
    assert found.url == "https://www.conasa.gob.ec/2028/13/Cuadro%20Nacional.pdf"
    assert found.name == "Cuadro Nacional de Medicamentos Básicos, Décima Tercera Revisión"


def test_a_link_outside_the_government_is_not_followed():
    page = '<a href="https://ejemplo.com/cuadro.pdf">Cuadro Nacional de Medicamentos Básicos</a>'
    with pytest.raises(LookupError):
        find_document(page, "https://cnmb.gob.ec/es")
