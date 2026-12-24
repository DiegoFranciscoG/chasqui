from pathlib import Path

import pytest
from reportlab.lib import colors
from reportlab.lib.pagesizes import A4, landscape
from reportlab.lib.styles import getSampleStyleSheet
from reportlab.platypus import PageBreak, Paragraph, SimpleDocTemplate, Table

HEADER = [
    [
        "CÓDIGO\nATC",
        "DENOMINACIÓN\nCOMÚN\nINTERNACIONAL",
        "FORMA\nFARMACÉUTICA",
        "CONCENTRACIÓN",
        "NIVEL\nPRESCRIPCIÓN",
        "NIVEL ATENCIÓN",
        "",
        "",
        "VÍA DE\nADMINISTRACIÓN",
    ],
    ["", "", "", "", "", "I", "II", "III", ""],
]


def row(atc: str, name: str, form: str, strength: str, route: str = "O") -> list[str]:
    return [atc, name, form, strength, "G", "X", "X", "X", route]


def group(atc: str, name: str) -> list[str]:
    return [atc, name, "", "", "", "", "", "", ""]


@pytest.fixture
def document(tmp_path: Path) -> Path:
    """Dos páginas con el mismo dibujo que el documento oficial: encabezado repetido, grupos y celdas partidas."""
    pages = [
        [
            group("A", "TRACTO ALIMENTARIO Y METABOLISMO"),
            group("A02", "AGENTES PARA EL TRATAMIENTO DE ALTERACIONES CAUSADAS POR ÁCIDOS"),
            row(
                "A02AF01",
                "Magaldrato con simeticona\n(Hidróxido de Al y Mg)",
                "Líquido oral",
                "(800 mg + 60\nmg)/10 mL",
            ),
            row("A02BC01", "Omeprazol", "Sólido parenteral", "40 mg", "P"),
            row("A02BC01", "Omeprazol", "Sólido oral", "20 mg"),
            row("A02BC01", "Omeprazol", "Sólido oral (polvo)", "20 mg"),
            row(
                "A07CA",
                "Sales de rehidratación\noral",
                "Sólido oral (polvo)",
                "• Glucosa: 13,5 - 20 g/L\n• Cloruro de sodio: 2,6 - 3,5 g/L\n• Cloruro de potasio: 1,5 g/L",
            ),
        ],
        [
            row("A10AB 01", "Insulina humana", "Sólido oral", "500 mg"),
            row("", "", "Líquido parenteral", "100 Ul/mL", "P"),
            row("A11DB", "Complejo B:\n• Tiamina\nNOTA: componentes mínimos", "Sólido oral", "100 mg\n100 mg\n1 mg"),
            row("J06AA09", "Suero de prueba\n(parotiditis-sarampión-\nrubéola)", "Sólido parenteral", ""),
            row("J07BD52", "Vacuna triple viral", "Sólido parenteral", ""),
            row("D01AC01", "Clotrimazol", "Semisólido cutáneo", "1%", "T"),
            row("G01AF02", "Clotrimazol", "Sólido vaginal", "500 mg", "V"),
            row("J01MA02", "Ciprofloxacina", "Sólido oral", "500 mg"),
            row("S01AE03", "Ciprofloxacina", "Líquido oftálmico", "0,30%", "OFT"),
            row("S01EE01", "Latanoprost", "Líquido oftálmico", "0,005%", "OFT"),
            row("J01FA02", "Espiramicina", "Sólido oral", "3'000.000 UI"),
            row("G02AB03", "Ergometrina", "Sólido oral", "0.125 mg"),
            row("L04AC02", "Basiliximab", "Sólido parenteral", "10 m", "P"),
            row("L04AC02", "Basiliximab", "Sólido parenteral", "20 mg", "P"),
            row("J05AP51", "Ledipasvir + sofosbuvir", "Sólido oral", "90 mg de + 400 mg"),
            row("B01AB01", "Heparina (no fraccio-\nnada)", "Líquido parenteral", "5.000 UI/mL", "P"),
            row("B01AC06", "Ácido acetilsalicílico", "Sólido oral", "100 mg"),
            row("C03AA03", "Hidroclo-\nrotiazida", "Sólido oral", "12,5 mg"),
            row("C03AA03", "Hidroclorotiazida", "Sólido oral", "25 mg\nNOTA: usar con control de potasio"),
        ],
    ]
    path = tmp_path / "cuadro.pdf"
    story: list = [
        Paragraph(
            "Cuadro Nacional de Medicamentos Básicos. A02BC01 aparece en este párrafo.", getSampleStyleSheet()["Normal"]
        ),
        PageBreak(),
    ]
    for body in pages:
        table = Table(HEADER + body, repeatRows=2)
        table.setStyle(
            [("GRID", (0, 0), (-1, -1), 0.5, colors.black), ("FONTSIZE", (0, 0), (-1, -1), 7), ("SPAN", (5, 0), (7, 0))]
        )
        story += [table, PageBreak()]
    SimpleDocTemplate(str(path), pagesize=landscape(A4)).build(story)
    return path
