from sources.review import review

PUBLISHED = {
    "medicines": {
        "items": [
            {"atc": "N02BB02", "name": "Metamizol", "strengths": ["500 mg"]},
            {"atc": "J01FA10", "name": "Azitromicina", "strengths": []},
        ]
    },
    "safetyReports": {
        "items": [
            {
                "number": 7,
                "title": "Riesgo de agranulocitosis",
                "date": "2026-03-02",
                "url": "https://a.gob.ec/7.pdf",
                "atc": ["N02BB02", "A10BJ"],
            },
            {
                "number": None,
                "title": "Vacunas",
                "date": "2025-01",
                "url": "https://a.gob.ec/n.pdf",
                "atc": [],
                "general": True,
            },
        ]
    },
}


def test_each_report_says_which_medicines_it_was_matched_to():
    lines = review(PUBLISHED)

    assert "7 | 2026-03-02 | N02BB02 Metamizol, A10BJ | Riesgo de agranulocitosis | https://a.gob.ec/7.pdf" in lines
    assert "nota | 2025-01 | en duda | Vacunas | https://a.gob.ec/n.pdf" in lines


def test_every_medicine_is_listed_with_its_strengths():
    lines = review(PUBLISHED)

    assert "N02BB02 | Metamizol | 500 mg" in lines
    assert "J01FA10 | Azitromicina | " in lines


def test_a_list_that_could_not_be_read_is_skipped():
    assert review({"medicines": PUBLISHED["medicines"]})[0] == "medicines: 2"
