from pathlib import Path

import pytest

from sources.medicines import Medicine, find_document, read_medicines


@pytest.fixture
def medicines(document: Path) -> dict[str, Medicine]:
    found = read_medicines(document)
    assert len(found) == len({m.atc for m in found}), "cada código una sola vez"
    return {m.atc: m for m in found}


def test_reads_each_medicine_once_and_skips_groups(medicines):
    first = ["A02AF01", "A02BC01", "A07CA", "A10AB01", "A11DB", "J07BD52", "G02AB03", "L04AC02", "J05AP51"]
    assert list(medicines) == [*first, "B01AB01", "B01AC06", "C03AA03"]


def test_strengths_are_joined_with_the_oral_ones_first(medicines):
    assert medicines["A02BC01"].strengths == ["20 mg", "40 mg"]


def test_names_broken_by_the_column_width_are_mended(medicines):
    assert medicines["C03AA03"].name == "Hidroclorotiazida"
    assert medicines["B01AB01"].name == "Heparina (no fraccionada)"
    assert medicines["A02AF01"].name == "Magaldrato con simeticona (Hidróxido de Al y Mg)"


def test_numbers_use_the_same_notation_as_the_app(medicines):
    assert medicines["B01AB01"].strengths == ["5000 UI/ml"]
    assert medicines["C03AA03"].strengths == ["12.5 mg", "25 mg"]
    assert medicines["G02AB03"].strengths == ["0.125 mg"], "un punto decimal no son miles"


def test_a_recipe_or_a_note_is_not_a_strength(medicines):
    assert medicines["A07CA"].strengths == []


def test_an_insulin_is_never_offered_in_milligrams(medicines):
    assert medicines["A10AB01"].strengths == ["100 UI/ml"], "la fila sin código sigue a la anterior"


def test_a_strength_with_a_broken_unit_is_left_out(medicines):
    assert medicines["L04AC02"].strengths == ["20 mg"]
    assert medicines["J05AP51"].strengths == ["90 mg + 400 mg"]


def test_the_name_leaves_out_the_recipe_and_keeps_its_own_hyphens(medicines):
    assert medicines["A11DB"].name == "Complejo B"
    assert medicines["J07BD52"].name == "Vacuna triple viral (parotiditis-sarampión-rubéola)"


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
