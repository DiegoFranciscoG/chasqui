import json
from datetime import date

import pytest

from sources.publish import Reading, compose, merge_baseline

TODAY = date(2026, 12, 28)
MEDICINES = {"name": "Cuadro Nacional", "url": "https://www.conasa.gob.ec/c.pdf"}
REPORTS = {"name": "ARCSA", "url": "https://www.controlsanitario.gob.ec/reportes-de-farmacovigilancia/"}


def medicines(count: int, source: dict | None = None) -> Reading:
    return Reading(
        source or MEDICINES,
        [{"atc": f"A01AA{i % 100:02}", "name": f"Medicina {i}", "strengths": []} for i in range(count)],
    )


def reports(count: int) -> Reading:
    return Reading(
        REPORTS,
        [
            {"number": i, "title": f"Reporte {i}", "date": "2026-01", "url": REPORTS["url"], "atc": []}
            for i in range(count)
        ],
    )


def previous(medicine_count: int = 512, report_count: int = 118) -> dict:
    return compose(medicines(medicine_count), reports(report_count), None, date(2026, 12, 21))[0]


def test_a_good_reading_carries_its_source_and_date():
    published, problems = compose(medicines(512), reports(118), None, TODAY)
    assert problems == []
    assert published["version"] == 1
    assert published["checkedOn"] == "2026-12-28"
    assert published["medicines"]["source"] == MEDICINES
    assert published["medicines"]["readOn"] == "2026-12-28"
    assert len(published["safetyReports"]["items"]) == 118


def test_a_source_that_is_down_keeps_the_last_good_list_with_its_own_date():
    published, problems = compose(LookupError("sin respuesta"), reports(119), previous(), TODAY)
    assert published["medicines"]["readOn"] == "2026-12-21"
    assert published["safetyReports"]["readOn"] == "2026-12-28"
    assert len(published["medicines"]["items"]) == 512
    assert problems == ["medicines: sin respuesta"]


@pytest.mark.parametrize("count", [0, 60, 299])
def test_a_list_that_is_too_short_is_not_published(count):
    published, problems = compose(medicines(count), reports(118), None, TODAY)
    assert "medicines" not in published
    assert len(problems) == 1


def test_a_sudden_drop_is_treated_as_a_broken_reading():
    published, problems = compose(medicines(400), reports(118), previous(), TODAY)
    assert published["medicines"]["readOn"] == "2026-12-21"
    assert "400" in problems[0] and "512" in problems[0]


def test_without_sources_nor_previous_there_is_nothing_to_publish():
    published, problems = compose(OSError("a"), OSError("b"), None, TODAY)
    assert set(published) == {"version", "checkedOn"}
    assert len(problems) == 2


def test_the_output_is_plain_json():
    assert json.loads(json.dumps(previous()))["medicines"]["items"][0]["atc"] == "A01AA00"


def test_the_list_inside_the_app_takes_the_official_names_and_keeps_the_common_ones():
    current = "atc,name,strengths,source\nA02BA02,Ranitidina,150 mg;300 mg,atc\nC09CA01,Losartan,50 mg,sercop\n"
    official = [
        {"atc": "C09CA01", "name": "Losartán", "strengths": ["50 mg", "100 mg"]},
        {"atc": "A11BA", "name": "Vitaminas, combinaciones", "strengths": []},
    ]
    assert merge_baseline(current, official) == (
        "atc,name,strengths,source\n"
        "A02BA02,Ranitidina,150 mg;300 mg,atc\n"
        'A11BA,"Vitaminas, combinaciones",,cnmb\n'
        "C09CA01,Losartán,50 mg;100 mg,cnmb\n"
    )
