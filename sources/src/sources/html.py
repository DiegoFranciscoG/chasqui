"""Lector mínimo de enlaces. Las dos páginas oficiales solo se necesitan por sus enlaces."""

from dataclasses import dataclass, field
from html.parser import HTMLParser


@dataclass
class Link:
    url: str
    text: str = ""
    parts: list[str] = field(default_factory=list)


@dataclass
class Item:
    """Un elemento de lista, o la página entera para los enlaces sueltos."""

    links: list[Link] = field(default_factory=list)
    text: str = ""


class _Reader(HTMLParser):
    def __init__(self) -> None:
        super().__init__(convert_charrefs=True)
        self.items: list[Item] = [Item()]
        self.open: list[Item] = [self.items[0]]
        self.link: Link | None = None

    def handle_starttag(self, tag: str, attrs: list[tuple[str, str | None]]) -> None:
        if tag == "li":
            self.items.append(Item())
            self.open.append(self.items[-1])
        elif tag == "a":
            self.link = Link(dict(attrs).get("href") or "")
            self.open[-1].links.append(self.link)

    def handle_endtag(self, tag: str) -> None:
        if tag == "li" and len(self.open) > 1:
            self.open.pop()
        elif tag == "a":
            self.link = None

    def handle_data(self, data: str) -> None:
        self.open[-1].text += data
        if self.link is not None:
            self.link.text += data
            if data.strip():
                self.link.parts.append(data)


def items(page: str) -> list[Item]:
    reader = _Reader()
    reader.feed(page)
    reader.close()
    return reader.items
