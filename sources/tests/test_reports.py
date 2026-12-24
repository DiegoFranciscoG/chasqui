from sources.medicines import Medicine
from sources.reports import read_reports

# Recortes de la página de ARCSA tal como está armada: enlaces partidos, repetidos y con el prefijo apuntando a otro reporte.
BASE = "https://www.controlsanitario.gob.ec/wp-content/uploads/downloads"
PAGE = f"""
<h1>2026</h1>
<table><tr><td></td><td><ul><li><ul><li><strong><a href="{BASE}/2026/06/REPORTE-DE-SEGURIDAD-No.-113-METOPROLOL.pdf">Reporte de
  Seguridad No. 113 – MODIFICACIÓN DE LA INFORMACIÓN DE SEGURIDAD DE MEDICAMENTOS QUE CONTIENEN METOPROLOL</a></strong></li></ul></li></ul></td></tr>
<tr><td><ul><li><a href="{BASE}/2026/11/REPORTE-DE-SEGURIDAD-GLP1-17-11-2026.pdf">Reporte de Seguridad No. 118 – ACTUALIZACIÓN DE LA INFORMACIÓN DE SEGURIDAD
  DE LOS MEDICAMENTOS AGONISTAS DEL RECEPTOR GLP-1</a></li></ul><p>&nbsp;</p></td></tr></table>
<h1>2021</h1>
<ul>
  <li><strong><a href="{BASE}/2021/08/REPORTE-DE-SEGURIDAD-No.-056-ESTATINAS.pdf">Reporte de Seguridad N° 57 </a><a
    href="{BASE}/2021/08/REPORTE-DE-SEGURIDAD-No.-057-INHIBIDORES-DE-CDK4-6-31-08-2021.pdf">INHIBIDORES DE CDK4 6 – ABEMACICLIB, PALBOCICLIB</a></strong></li>
  <li><a href="{BASE}/2021/11/REPORTE-DE-SEGURIDAD-No.-064-BENDAMUSTINA-LEVACT.pdf">Reporte de Seguridad N° 64 BENDAMUSTINA (LEVACT)</a><a
    href="{BASE}/2021/11/REPORTE-DE-SEGURIDAD-No.-063-BOSUTINIB-FOTOSENSIBILIDAD.pdf"></a></li>
</ul>
<h1>2017</h1>
<ul><li><strong><a href="http://www.controlsanitario.gob.ec/wp-content/uploads/downloads/2017/12/SGLT2.pdf">Reporte de Seguridad</a> <a
  href="http://www.controlsanitario.gob.ec/wp-content/uploads/downloads/2017/12/TOXINA-1.pdf">N° 1</a><a
  href="http://www.controlsanitario.gob.ec/wp-content/uploads/downloads/2017/12/SGLT2.pdf">1 ANTIDIABÉTICOS INHIBIDORES DE LA SGLT2</a></strong></li></ul>
<h1>2022</h1>
<ul><li><a href="{BASE}/2022/06/NOTA-INFORMATIVA-FARMACOVIGILANCIA-BUPIVACAINA.pdf">Nota Informativa – BUPIVACAÍNA</a></li>
<li><a href="https://twitter.com/Arcsa_Ec">Twitter</a></li><li><a href="{BASE}/2022/01/ORGANIGRAMA.pdf">Organigrama</a></li></ul>
"""
MEDICINES = [
    Medicine("C07AB02", "Metoprolol", []),
    Medicine("N01BB01", "Bupivacaína", []),
    Medicine("L01AA09", "Bendamustina", []),
    Medicine("A10BA02", "Metformina", []),
    Medicine("V03AB", "Oral", []),
]


def reports():
    return {(r.number or r.title): r for r in read_reports(PAGE, MEDICINES)}


def test_reads_reports_and_notes_and_nothing_else():
    assert set(reports()) == {118, 113, 64, 57, 11, "Bupivacaína"}


def test_newest_first():
    assert [r.number for r in read_reports(PAGE, MEDICINES)] == [118, 113, None, 64, 57, 11]


def test_the_link_is_the_one_under_the_subject_not_under_the_prefix():
    assert reports()[57].url.endswith("INHIBIDORES-DE-CDK4-6-31-08-2021.pdf")
    assert reports()[11].url.endswith("SGLT2.pdf")
    assert reports()[64].url.endswith("BENDAMUSTINA-LEVACT.pdf")


def test_old_links_are_upgraded_to_https():
    assert reports()[11].url.startswith("https://")


def test_the_date_is_as_precise_as_the_page_allows():
    assert reports()[118].date == "2026-11-17"
    assert reports()[113].date == "2026-06"


def test_titles_stop_shouting_but_keep_acronyms():
    assert (
        reports()[113].title == "Modificación de la información de seguridad de medicamentos que contienen metoprolol"
    )
    assert reports()[118].title.endswith("agonistas del receptor GLP-1")
    assert reports()[11].title == "Antidiabéticos inhibidores de la SGLT2"


def test_each_report_is_tied_to_its_medicine_or_its_group():
    assert reports()[113].atc == ["C07AB02"]
    assert reports()["Bupivacaína"].atc == ["N01BB01"]
    assert reports()[118].atc == ["A10BJ"]
    assert reports()[11].atc == ["A10BK"]
    assert reports()[57].atc == ["L01EF"]


def test_a_report_about_an_unknown_medicine_stays_without_code():
    page = f'<li><a href="{BASE}/2025/07/FINASTERIDA.pdf">Reporte de Seguridad No. 104 – FINASTERIDA</a></li>'
    assert read_reports(page, MEDICINES)[0].atc == []
