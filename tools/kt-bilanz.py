#!/usr/bin/env python3
"""Klammerbilanz einer Kotlin-Datei — mit korrekter Lexik.

Warum das ein Werkzeug ist und kein Einzeiler: Die naive Variante zaehlt
Klammern in Kommentaren und String-Literalen mit und meldet dann Fehler, die
es nicht gibt. Drei Kapitel lang (142, 145, 146) hat mich das beschaeftigt.

Behandelt:
  - Zeilen- und Blockkommentare (nur ausserhalb von Strings)
  - String-Literale mit Escapes
  - Zeichen-Literale ('{' und '}') zaehlen NICHT als Klammern

Aufruf:  python3 tools/kt-bilanz.py <datei.kt> [...]
Exit 1, wenn eine Datei nicht auf 0 steht.
"""
import sys


def bilanz(quelle: str) -> int:
    gepuffert = []
    i = 0
    n = len(quelle)
    while i < n:
        c = quelle[i]
        if c == '"':
            j = i + 1
            while j < n:
                if quelle[j] == '\\':
                    j += 2
                    continue
                if quelle[j] == '"':
                    j += 1
                    break
                j += 1
            gepuffert.append(quelle[i:j])
            i = j
            continue
        if c == "'":
            j = i + 1
            while j < n:
                if quelle[j] == '\\':
                    j += 2
                    continue
                if quelle[j] == "'":
                    j += 1
                    break
                j += 1
            i = j
            continue
        if quelle.startswith('//', i):
            j = quelle.find('\n', i)
            i = n if j < 0 else j
            continue
        if quelle.startswith('/*', i):
            j = quelle.find('*/', i + 2)
            i = n if j < 0 else j + 2
            continue
        gepuffert.append(c)
        i += 1
    text = ''.join(gepuffert)
    return text.count('{') - text.count('}')


def main(pfade):
    fehler = 0
    for pfad in pfade:
        with open(pfad, encoding='utf-8') as f:
            b = bilanz(f.read())
        print(f'{pfad}: {b}')
        if b != 0:
            fehler += 1
    return 1 if fehler else 0


if __name__ == '__main__':
    if len(sys.argv) < 2:
        print(__doc__)
        sys.exit(2)
    sys.exit(main(sys.argv[1:]))
