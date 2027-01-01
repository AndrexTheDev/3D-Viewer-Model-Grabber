#!/usr/bin/env python3
"""Fasst JUnit-XML-Ergebnisse zusammen und gibt Fehlschläge aus.

Aufruf:  python3 tools/summarize-tests.py <test-results-verzeichnis>

Ausgabe:
  - Zeile "TOTAL=.. FAILS=.. ERRORS=.." auf stdout (für die CI)
  - je fehlgeschlagenem Test eine Zeile, GitHub-Annotation-kompatibel
"""
import sys
import os
import re
import xml.etree.ElementTree as ET


def escape(text: str) -> str:
    return (text or "").replace("%", "%25").replace("\r", " ").replace("\n", " ")[:400]


def main() -> int:
    root_dir = sys.argv[1] if len(sys.argv) > 1 else "app/build/test-results"
    total = fails = errors = 0
    details = []

    for dirpath, _dirnames, filenames in os.walk(root_dir):
        for name in filenames:
            if not name.endswith(".xml"):
                continue
            path = os.path.join(dirpath, name)
            try:
                tree = ET.parse(path).getroot()
            except Exception:
                continue

            for suite in tree.iter("testsuite"):
                total += int(suite.get("tests", 0) or 0)
                fails += int(suite.get("failures", 0) or 0)
                errors += int(suite.get("errors", 0) or 0)

            for case in tree.iter("testcase"):
                for bad in list(case.iter("failure")) + list(case.iter("error")):
                    stack = bad.text or ""
                    source = re.search(r"at (com\.threed\.[\w.$]+)\(([^():]+\.kt:\d+)\)", stack)
                    location = f" [{source.group(2)}]" if source else ""
                    details.append(
                        "{}.{}{}: {}".format(
                            case.get("classname", "?"),
                            case.get("name", "?"),
                            location,
                            escape(bad.get("message") or stack),
                        )
                    )

    print("TOTAL={} FAILS={} ERRORS={}".format(total, fails, errors))
    if details:
        print("::error::Fehlgeschlagene Tests: " + " | ".join(details[:15]))
    return 0


if __name__ == "__main__":
    sys.exit(main())
