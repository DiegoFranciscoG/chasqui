"""Pone lo leído en líneas de texto, para compararlo a mano con el documento oficial antes de publicarlo."""


def review(published: dict) -> list[str]:
    medicines = published.get("medicines", {}).get("items", [])
    reports = published.get("safetyReports", {}).get("items", [])
    names = {m["atc"]: m["name"] for m in medicines}
    lines = []
    if medicines:
        lines.append(f"medicines: {len(medicines)}")
        lines += [" | ".join((m["atc"], m["name"], "; ".join(m["strengths"]))) for m in medicines]
    if reports:
        lines.append(f"safetyReports: {len(reports)}")
        for r in reports:
            matched = ", ".join(f"{atc} {names.get(atc, '')}".strip() for atc in r["atc"]) or (
                "en duda" if r.get("general") else "ninguna"
            )
            lines.append(" | ".join((str(r["number"] or "nota"), r["date"], matched, r["title"], r["url"])))
    return lines
