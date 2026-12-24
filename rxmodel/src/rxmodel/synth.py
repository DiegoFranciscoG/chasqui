"""Genera recetas inventadas con sus etiquetas. No usa recetas reales: nadie dio permiso para eso.

Imita lo que se ve en consultorios de Ecuador: receta con indicaciones debajo, receta partida en dos
columnas, formulario por campos y notas abreviadas (`c/8h`, `VO`, `#21`), con los errores típicos de leer
una foto (letras cambiadas, tildes perdidas, espacios comidos).
"""

import random
from collections.abc import Callable
from dataclasses import dataclass
from pathlib import Path

from .tokens import tokenize

Piece = tuple[str, str]  # (texto, entidad u "O")

# Nombres con los que se entrenó el modelo. Van aparte de catalogs/, que cambia con cada edición oficial:
# con otra lista, las medidas publicadas en el README ya no se podrían repetir.
TRAINING_NAMES = Path(__file__).with_name("drugs.txt")

EXTRA_DRUGS = [
    "acemetacina",
    "aceclofenaco",
    "bromhexina",
    "clorfenamina",
    "dexketoprofeno",
    "etoricoxib",
    "famotidina",
    "fexofenadina",
    "glimepirida",
    "gliclazida",
    "hidroxicina",
    "irbesartán",
    "candesartán",
    "ketoconazol",
    "lansoprazol",
    "levocetirizina",
    "linagliptina",
    "mebendazol",
    "metocarbamol",
    "nebivolol",
    "nistatina",
    "olmesartán",
    "paroxetina",
    "rabeprazol",
    "secnidazol",
    "sitagliptina",
    "tizanidina",
    "trimebutina",
    "venlafaxina",
    "zolpidem",
    "duloxetina",
    "mirtazapina",
    "topiramato",
    "bilastina",
    "deflazacort",
    "dimenhidrinato",
    "nimodipina",
    "olanzapina",
    "oxcarbazepina",
    "propiltiouracilo",
    "sulfasalazina",
    "torasemida",
    "verapamilo",
    "dapagliflozina",
    "apixabán",
    "bumetanida",
    "cefadroxilo",
    "cefixima",
    "eritromicina",
    "itraconazol",
]

SYLLABLES = [
    "ba",
    "be",
    "bi",
    "bro",
    "ca",
    "ce",
    "cli",
    "co",
    "da",
    "de",
    "di",
    "dro",
    "fa",
    "fe",
    "flu",
    "ga",
    "gli",
    "lo",
    "la",
    "me",
    "mi",
    "mo",
    "na",
    "ne",
    "ni",
    "pra",
    "pro",
    "ri",
    "ro",
    "sa",
    "se",
    "si",
    "ta",
    "te",
    "ti",
    "to",
    "tri",
    "va",
    "ve",
    "xi",
    "za",
    "zo",
]
ENDINGS = [
    "ina",
    "ol",
    "azol",
    "pril",
    "sartán",
    "mida",
    "statina",
    "floxacina",
    "cilina",
    "micina",
    "prazol",
    "terol",
    "xeno",
    "fen",
    "dina",
    "cain",
    "vir",
]

FORMS = {
    "tableta": ["tabletas", "tableta", "tab", "tabs", "tab.", "TABLETAS", "comprimidos", "comp.", "Tabletas"],
    "cápsula": ["cápsulas", "cápsula", "caps", "caps.", "cap.", "CÁPSULAS", "Cápsulas"],
    "ml": ["jarabe", "suspensión", "susp.", "jbe.", "solución oral", "Jarabe", "SUSPENSIÓN"],
    "inhalación": ["inhalador", "aerosol", "inh.", "Inhalador"],
    "gota": ["gotas", "solución oftálmica", "gotas oftálmicas", "colirio"],
    "aplicación": ["crema", "ungüento", "gel", "Crema"],
    "ampolla": ["ampollas", "amp.", "ampolla"],
}
ROUTES = {
    "tableta": ["vía oral", "VO", "V.O.", "por vía oral", "oral", "Vía Oral"],
    "cápsula": ["vía oral", "VO", "V.O.", "por vía oral", "oral"],
    "ml": ["vía oral", "VO", "V.O.", "oral"],
    "inhalación": ["inhalatoria", "vía inhalatoria", "inhalado"],
    "gota": ["en cada ojo", "vía oftálmica", "en el ojo derecho", "oftálmica"],
    "aplicación": ["tópico", "vía tópica", "en la zona afectada", "tópica"],
    "ampolla": ["intramuscular", "IM", "I.M.", "vía intramuscular"],
}
STRENGTHS = {
    "tableta": ["5 mg", "10 mg", "20 mg", "25 mg", "40 mg", "50 mg", "75 mcg", "100 mg", "250 mg", "400 mg",
                "500 mg", "850 mg", "875/125 mg", "1 g", "0,5 mg", "2.5 mg", "800/160 mg", "100 mcg"],
    "cápsula": ["20 mg", "30 mg", "75 mg", "200 mg", "250 mg", "300 mg", "500 mg", "0.4 mg"],
    "ml": ["250 mg/5 ml", "160 mg/5 ml", "125 mg/5 ml", "200mg/5ml", "15 mg/5 ml", "100 mg/ml", "5mg/5ml"],
    "inhalación": ["100 mcg", "50 mcg", "250 mcg", "25/125 mcg", "18 mcg"],
    "gota": ["0,3 %", "0.5%", "0,005%", "1 %"],
    "aplicación": ["1 %", "1%", "2%", "0,1 %", "0.05 %"],
    "ampolla": ["75 mg", "30 mg/ml", "4 mg/ml", "1 g", "2 400 000 UI", "10 mg"],
}  # fmt: skip
COUNT_WORDS = {1: "una", 2: "dos", 3: "tres", 10: "diez", 14: "catorce", 20: "veinte", 21: "veintiuno", 30: "treinta"}

DOCTORS = ["Dr. Andrés Molina", "Dra. Paola Cárdenas", "Dr. L. Vintimilla", "Dra. María José Ochoa", "DR. JORGE PEÑA"]
SPECIALTIES = ["Medicina Interna", "Medicina Familiar", "Pediatría", "CARDIOLOGÍA", "Médico General", "Ginecología"]
PEOPLE = ["Rosa Quizhpe", "Luis Tenesaca", "ANA LOJA", "Carlos Guamán", "Marta Sinchi", "José Arpi", "Elena Zhunio"]
CITIES = ["Cuenca", "Quito", "Guayaquil", "Loja", "Azogues", "Ambato", "Machala"]
MONTHS = [
    "enero",
    "febrero",
    "marzo",
    "abril",
    "mayo",
    "junio",
    "julio",
    "agosto",
    "septiembre",
    "octubre",
    "noviembre",
    "diciembre",
]
ADVICE = [
    "Dieta baja en sal", "Tomar abundantes líquidos", "Reposo por 2 días", "Control en 15 días", "Evitar grasas",
    "Regresar si hay fiebre de 38.5", "Próxima cita: 30 días", "Traer exámenes de sangre", "Caminar 30 minutos al día",
    "No suspender el tratamiento", "Signos de alarma: dolor de pecho", "Dieta hiposódica", "Control de presión cada semana",
]  # fmt: skip
DIAGNOSES = ["I10 Hipertensión esencial", "J02.9 Faringitis aguda", "E11 Diabetes mellitus tipo 2", "K29 Gastritis",
             "N39.0 Infección de vías urinarias", "J45 Asma", "M54.5 Lumbago", "Faringoamigdalitis"]  # fmt: skip


@dataclass(frozen=True)
class Example:
    tokens: list[str]
    tags: list[str]


def catalog_drugs() -> list[str]:
    return TRAINING_NAMES.read_text(encoding="utf-8").splitlines()


def split_drugs(seed: int = 11) -> tuple[list[str], list[str]]:
    """Aparta una quinta parte de los nombres: el modelo no los ve al entrenar y sirven para medir."""
    names = sorted({*catalog_drugs(), *EXTRA_DRUGS})
    random.Random(seed).shuffle(names)
    cut = len(names) // 5
    return names[cut:], names[:cut]


class Writer:
    """Arma una receta con una fuente de azar propia, para que el mismo número dé siempre la misma receta."""

    def __init__(self, seed: int, drugs: list[str], noise: float = 0.0, invented: float = 0.0):
        self.rng = random.Random(seed)
        self.drugs = drugs
        self.noise = noise
        self.invented = invented

    def example(self, layout: Callable[["Writer"], list[Piece]]) -> Example:
        tokens: list[str] = []
        tags: list[str] = []
        for text, entity in layout(self):
            for i, token in enumerate(tokenize(self.damage(text))):
                tokens.append(token)
                outside = entity == "O" or token == "\n"
                tags.append("O" if outside else f"{'B' if i == 0 else 'I'}-{entity}")
        return Example(tokens, tags)

    def pick[T](self, options: list[T]) -> T:
        return self.rng.choice(options)

    def chance(self, probability: float) -> bool:
        return self.rng.random() < probability

    def damage(self, text: str) -> str:
        """Errores de lectura óptica: confusiones de letras, tildes perdidas y caracteres comidos."""
        if self.noise == 0:
            return text
        swaps = {"0": "O", "O": "0", "1": "l", "l": "1", "5": "S", "S": "5", "8": "B", "m": "rn", "i": "í", "n": "ri",
                 "e": "c", "a": "o", "u": "v", "á": "a", "é": "e", "í": "i", "ó": "o", "ú": "u", "g": "q"}  # fmt: skip
        out = []
        for char in text:
            if char != "\n" and self.chance(self.noise):
                kind = self.rng.random()
                if kind < 0.6:
                    out.append(swaps.get(char, char))
                elif kind < 0.8:
                    continue
                else:
                    out.append(char + self.pick([" ", ".", "'"]))
            else:
                out.append(char)
        return "".join(out)

    def drug(self) -> str:
        if self.chance(self.invented):
            count = self.rng.randint(1, 3)
            name = "".join(self.pick(SYLLABLES) for _ in range(count)) + self.pick(ENDINGS)
        else:
            name = self.pick(self.drugs)
        style = self.rng.random()
        return name.upper() if style < 0.3 else name.lower() if style < 0.45 else name[0].upper() + name[1:]

    def item(self) -> dict[str, str]:
        kind = self.rng.choices(list(FORMS), weights=[8, 4, 3, 1, 1, 1, 1])[0]
        number = self.pick([1, 1, 1, 1, 2, 5, 7.5, 10] if kind == "ml" else [1, 1, 1, 1, 2, 2, 3])
        return {
            "drug": self.drug(),
            "strength": self.squeeze(self.pick(STRENGTHS[kind])),
            "form": self.pick(FORMS[kind]),
            "route": self.pick(ROUTES[kind]),
            "take": self.take(kind, number),
            "frequency": self.frequency(),
            "duration": self.duration(),
            "quantity": self.quantity(),
        }

    def squeeze(self, text: str) -> str:
        return text.replace(" ", "") if self.chance(0.35) else text

    def take(self, kind: str, number: float) -> str:
        short = {"tableta": ["tab", "tab.", "tableta", "comprimido"], "cápsula": ["cap", "caps.", "cápsula"],
                 "ml": ["ml", "cc", "mL"], "inhalación": ["puff", "inhalación", "inhalaciones"], "gota": ["gota", "gotas"],
                 "aplicación": ["aplicación"], "ampolla": ["ampolla", "amp."]}  # fmt: skip
        amount = f"{number:g}".replace(".", self.pick([",", "."]))
        if number in COUNT_WORDS and self.chance(0.2):
            amount = COUNT_WORDS[int(number)]
        if kind == "tableta" and self.chance(0.07):
            amount = self.pick(["1/2", "media"])
        word = self.pick(short[kind])
        if number > 1 and word in ("tableta", "comprimido", "cápsula", "aplicación", "ampolla"):
            word = "aplicaciones" if word == "aplicación" else word + "s"
        return f"{amount} {word}"

    def frequency(self) -> str:
        hours = self.pick([4, 6, 8, 8, 12, 12, 24])
        return self.pick([
            f"cada {hours} horas", f"cada {hours} horas", f"c/{hours}h", f"c/ {hours} h", f"cada {hours}h", f"C/{hours} HORAS",
            f"cada {hours} hrs", "una vez al día", "dos veces al día", "tres veces al día", "2 veces al día", "3 veces por día",
            "cada noche", "cada mañana", "en la mañana", "en la noche", "al acostarse", "en ayunas", "cada día", "diario",
            "antes del desayuno", "después de cada comida", "con el desayuno y la merienda", "1-0-1", "1-0-0", "0-0-1", "1-1-1",
            "mañana y noche", "BID", "TID", "QD",
        ])  # fmt: skip

    def duration(self) -> str:
        days = self.pick([3, 5, 7, 7, 10, 14, 15, 21, 30, 30, 60, 90])
        return self.pick([
            f"por {days} días", f"por {days} días", f"x {days} días", f"x{days}d", f"durante {days} días", f"x {days} dias",
            f"{days} días", f"por {self.pick([1, 2, 3, 6])} meses", "por 1 mes", "por 2 semanas", "uso continuo", "permanente",
            "por tiempo indefinido", f"POR {days} DÍAS",
        ])  # fmt: skip

    def quantity(self) -> str:
        count = self.pick([1, 1, 2, 3, 10, 14, 20, 21, 28, 30, 60, 90])
        plain = [f"#{count}", f"# {count}", f"No. {count}", f"Nº {count}", f"N° {count}"]
        if count in COUNT_WORDS:
            plain += [f"#{count} ({COUNT_WORDS[count]})", f"{count} ({COUNT_WORDS[count]})"]
        return self.pick(plain)


def header(w: Writer) -> list[Piece]:
    if w.chance(0.25):
        return []
    lines = [
        w.pick(DOCTORS), w.pick(SPECIALTIES), f"Reg. {w.rng.randint(1000, 99999)}",
        f"{w.pick(CITIES)}, {w.rng.randint(1, 28)} de {w.pick(MONTHS)} de {w.rng.randint(2024, 2027)}",
        f"Fecha: {w.rng.randint(1, 28):02d}/{w.rng.randint(1, 12):02d}/{w.rng.randint(2024, 2027)}",
        f"Paciente: {w.pick(PEOPLE)}", f"Edad: {w.rng.randint(1, 90)} años", f"Peso: {w.rng.randint(8, 95)} kg",
        f"Dx: {w.pick(DIAGNOSES)}", f"CIE-10: {w.pick(DIAGNOSES)}", f"TA {w.rng.randint(100, 170)}/{w.rng.randint(60, 100)}",
        f"Tel. 07{w.rng.randint(1000000, 9999999)}", "RECETA MÉDICA", "Consultorio 204, Av. Solano 3-45",
        f"Alergias: {w.pick(['ninguna', 'no refiere', 'penicilina', 'niega'])}",
    ]  # fmt: skip
    w.rng.shuffle(lines)
    chosen = lines[: w.rng.randint(1, 8)] + (
        [w.pick(["Rp.", "Rp:", "RP", "Rx", "Prescripción:"])] if w.chance(0.6) else []
    )
    return [("\n".join(chosen) + "\n", "O")]


def footer(w: Writer) -> list[Piece]:
    lines = [w.pick(ADVICE) for _ in range(w.rng.randint(0, 3))]
    if w.chance(0.5):
        lines.append(w.pick(["Firma y sello", "Atentamente,", w.pick(DOCTORS), "Sello del médico"]))
    return [("\n" + "\n".join(lines), "O")] if lines else []


def bullet(w: Writer, number: int, style: int) -> list[Piece]:
    return [([f"{number}. ", f"{number}) ", "- ", "• ", "", ""][style], "O")]


def optional(w: Writer, probability: float, before: str, text: str, entity: str, after: str = "") -> list[Piece]:
    if not w.chance(probability):
        return []
    return [(before, "O"), (text, entity), *([(after, "O")] if after else [])]


def presentation(w: Writer, item: dict[str, str]) -> list[Piece]:
    pieces: list[Piece] = [(item["drug"], "DRUG")]
    if w.chance(0.15):
        pieces += [(" (", "O"), (item["strength"], "STRENGTH"), (")", "O")]
    else:
        pieces += optional(w, 0.93, " ", item["strength"], "STRENGTH")
    pieces += optional(w, 0.7, " ", item["form"], "FORM")
    return pieces


def directions(w: Writer, item: dict[str, str], verb: bool) -> list[Piece]:
    pieces: list[Piece] = [(w.pick(["Tomar ", "Tome ", "TOMAR ", "Aplicar ", "Dar ", "tomar "]), "O")] if verb else []
    pieces.append((item["take"], "TAKE"))
    route = optional(w, 0.45, " ", item["route"], "ROUTE")
    before = w.chance(0.6)
    pieces += route if before else []
    pieces += [(w.pick([" ", " ", ", "]), "O"), (item["frequency"], "FREQUENCY")]
    pieces += [] if before else route
    pieces += optional(w, 0.8, w.pick([" ", " ", ", "]), item["duration"], "DURATION")
    if w.chance(0.12):
        pieces.append(
            (w.pick([" si hay dolor", " si hay fiebre", " en caso de dolor", " PRN", " según necesidad"]), "O")
        )
    return pieces


def stacked(w: Writer) -> list[Piece]:
    """Medicina en una línea e indicación en la siguiente."""
    pieces = header(w)
    style = w.rng.randrange(6)
    for number in range(1, w.rng.randint(1, 5) + 1):
        item = w.item()
        pieces += bullet(w, number, style) + presentation(w, item)
        pieces += optional(w, 0.7, w.pick([" ", "  ", "\nCantidad: "]), item["quantity"], "QUANTITY")
        pieces += [("\n" + w.pick(["", "", "Indicaciones: ", "Ind: ", "   "]), "O")]
        pieces += directions(w, item, verb=w.chance(0.6)) + [("\n", "O")]
    return pieces + footer(w)


def inline(w: Writer) -> list[Piece]:
    """Todo en una línea, con abreviaturas."""
    pieces = header(w)
    style = w.rng.randrange(6)
    for number in range(1, w.rng.randint(1, 5) + 1):
        item = w.item()
        pieces += bullet(w, number, style) + presentation(w, item)
        pieces += optional(w, 0.35, " ", item["quantity"], "QUANTITY")
        pieces += (
            [(w.pick([" - ", ": ", ", ", " ", " → "]), "O")] + directions(w, item, verb=w.chance(0.3)) + [("\n", "O")]
        )
    return pieces + footer(w)


def form_fields(w: Writer) -> list[Piece]:
    """Formulario con un campo por línea, como el de la receta de un sistema informático."""
    pieces = header(w)
    labels = w.pick([
        ("Medicamento: ", "Concentración: ", "Forma farmacéutica: ", "Vía: ", "Dosis: ", "Frecuencia: ", "Duración: ", "Cantidad: "),
        ("DCI: ", "CONCENTRACIÓN: ", "FORMA: ", "VÍA DE ADMINISTRACIÓN: ", "DOSIS: ", "FRECUENCIA: ", "DURACIÓN: ", "CANTIDAD: "),
    ])  # fmt: skip
    keys = ("drug", "strength", "form", "route", "take", "frequency", "duration", "quantity")
    entities = ("DRUG", "STRENGTH", "FORM", "ROUTE", "TAKE", "FREQUENCY", "DURATION", "QUANTITY")
    for _ in range(w.rng.randint(1, 3)):
        item = w.item()
        for label, key, entity in zip(labels, keys, entities, strict=True):
            if key == "drug" or w.chance(0.9):
                pieces += [(label, "O"), (item[key], entity), (w.pick(["\n", "\n", "  "]), "O")]
        pieces += [("\n", "O")]
    return pieces + footer(w)


def two_parts(w: Writer) -> list[Piece]:
    """Receta partida: arriba lo que entrega la farmacia, abajo cómo tomarlo, repitiendo el nombre."""
    pieces = header(w)
    items = [w.item() for _ in range(w.rng.randint(1, 4))]
    style = w.rng.randrange(6)
    for number, item in enumerate(items, 1):
        pieces += bullet(w, number, style) + presentation(w, item)
        pieces += optional(w, 0.9, " ", item["quantity"], "QUANTITY") + [("\n", "O")]
    pieces += [(w.pick(["\nINDICACIONES\n", "\nIndicaciones:\n", "\nPrescripción\n"]), "O")]
    for number, item in enumerate(items, 1):
        pieces += bullet(w, number, style) + [(item["drug"], "DRUG"), (w.pick([": ", " ", "\n", ", "]), "O")]
        pieces += directions(w, item, verb=w.chance(0.5)) + [("\n", "O")]
    return pieces + footer(w)


LAYOUTS = (stacked, inline, form_fields, two_parts)


def dataset(
    count: int, seed: int, drugs: list[str], noise: float, invented: float = 0.0, layouts=LAYOUTS
) -> list[Example]:
    out = []
    for i in range(count):
        writer = Writer(seed * 1_000_003 + i, drugs, noise if i % 2 else 0.0, invented)
        out.append(writer.example(layouts[i % len(layouts)]))
    return out
