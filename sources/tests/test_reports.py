from sources.medicines import Medicine
from sources.reports import Report, read_reports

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
    assert reports()[118].atc == ["A10BJ", "A10BX16"]
    assert reports()[11].atc == ["A10BK"]
    assert reports()[57].atc == ["L01EF"]


def one(title: str, file: str = "2026/06/X.pdf", prefix: str = "Reporte de Seguridad No. 900") -> Report:
    known = [
        Medicine("M01AB05", "Diclofenaco", []),
        Medicine("S01BC03", "Diclofenaco", []),
        Medicine("D01AC01", "Clotrimazol", []),
        Medicine("H02AB01", "Betametasona", []),
        Medicine("D07AC01", "Betametasona", []),
        Medicine("B05CB10", "Combinaciones (lactato de Ringer)", []),
        Medicine("N02BE01", "Paracetamol", []),
        Medicine("L01FD01", "Trastuzumab", []),
        Medicine("L01FD03", "Trastuzumab emtansina", []),
        Medicine("J05AE03", "Ritonavir", []),
        Medicine("H03AA01", "Levotiroxina sódica", []),
        Medicine("N05AN01", "Litio, carbonato", []),
    ]
    return read_reports(f'<li><a href="{BASE}/{file}">{prefix} – {title}</a></li>', known)[0]


def test_a_generic_word_in_the_title_is_not_a_medicine():
    assert one("PARACETAMOL (COMBINACIONES DE UN SOLO COMPONENTE Y DOSIS FIJAS)").atc == ["N02BE01"]


def test_the_route_in_the_title_decides_between_a_pill_and_a_cream():
    assert one("DICLOFENACO (FORMULACIONES SISTÉMICAS)").atc == ["M01AB05"]
    assert one("BETAMETASONA DE USO TÓPICO").atc == ["D07AC01"]


def test_without_a_route_drops_and_creams_are_left_out():
    assert one("DICLOFENACO").atc == ["M01AB05"]
    assert one("CLOTRIMAZOL").atc == ["D01AC01"], "solo existe en crema"


def test_a_longer_name_is_not_its_first_word():
    assert one("TRASTUZUMAB EMTANSINA").atc == ["L01FD03"]


def test_the_salt_is_not_needed_to_recognize_a_medicine():
    assert one("LEVOTIROXINA").atc == ["H03AA01"]
    assert one("LITIO").atc == ["N05AN01"]


def test_a_cream_that_is_not_in_the_list_is_not_replaced_by_the_pill():
    report = one("PARACETAMOL DE USO TÓPICO")
    assert report.atc == []
    assert report.general


def test_a_mixture_does_not_speak_about_each_ingredient():
    report = one("USO INDISCRIMINADO DE LA COMBINACIÓN DE MEDICAMENTOS CON BETAMETASONA Y CLOTRIMAZOL DE USO TÓPICO")
    assert report.atc == []
    assert report.general


def test_a_note_is_tied_to_a_medicine_only_after_reading_it():
    note = one("ATAZANAVIR – RITONAVIR", prefix="Nota Informativa")
    assert note.atc == []
    assert note.general
    colchicine = "Nota-Informativa-ANSM-comunica-en-el-tratamiento-con-colchicina-para-la-gota-una-nueva-dosis-mas-baja-y-un-mensaje-de-advertencia-en-las-cajas.pdf"
    read = one("ANSM COMUNICA EN EL TRATAMIENTO CON COLCHICINA", f"2024/01/{colchicine}", "Nota Informativa")
    assert read.atc == ["M04AC01"]
    assert not read.general


def test_reports_already_read_use_the_medicines_the_document_names():
    decongestants = one("DESCONGESTIONANTES NASALES TÓPICOS", prefix="Reporte de Seguridad No. 116")
    assert decongestants.atc == ["R01AA05", "R01AA07"]
    progestogens = one("ALGUNOS PROGESTÁGENOS", prefix="Reporte de Seguridad No. 117").atc
    assert "G03DB01" not in progestogens, "el documento no atribuye el riesgo a la didrogesterona"
    assert "G03AC09" in progestogens


def test_a_report_about_an_unknown_medicine_stays_without_code():
    page = f'<li><a href="{BASE}/2025/07/FINASTERIDA.pdf">Reporte de Seguridad No. 104 – FINASTERIDA</a></li>'
    assert read_reports(page, MEDICINES)[0].atc == []
    assert not read_reports(page, MEDICINES)[0].general, "quien la escribió a mano la reconoce por el nombre"
