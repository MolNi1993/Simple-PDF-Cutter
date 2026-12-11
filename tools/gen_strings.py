#!/usr/bin/env python3
"""Erzeugt res/values*/strings.xml aus tools/strings/<sprache>.py und prüft Vollständigkeit
und Platzhalter (%1$s, %2$d …) gegen die deutsche Vorlage.
Aufruf: python3 tools/gen_strings.py <projektordner>"""
import importlib.util, os, re, sys

root = sys.argv[1] if len(sys.argv) > 1 else "."
here = os.path.join(root, "tools/strings")
LANGS = {  # Datei → Ressourcenordner
    "de": "values", "en": "values-en", "zh": "values-zh-rCN", "hi": "values-hi", "es": "values-es",
    "fr": "values-fr", "ar": "values-ar", "bn": "values-bn", "pt": "values-pt", "ru": "values-ru", "ur": "values-ur",
}
PH = re.compile(r"%\d+\$[sd]")

def load(code):
    spec = importlib.util.spec_from_file_location(code, os.path.join(here, code + ".py"))
    m = importlib.util.module_from_spec(spec); spec.loader.exec_module(m)
    return m.S

def esc(s):
    s = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
    s = s.replace("\\", "\\\\").replace("'", "\\'").replace('"', '\\"').replace("\n", "\\n")
    if s.startswith("@") or s.startswith("?"):
        s = "\\" + s
    return s

base = load("de")
errors = 0
for code, folder in LANGS.items():
    S = load(code)
    missing = [k for k in base if k not in S]
    extra = [k for k in S if k not in base]
    for k in missing: print(f"[{code}] fehlt: {k}"); errors += 1
    for k in extra: print(f"[{code}] überzählig: {k}"); errors += 1
    for k, v in S.items():
        if k in base and sorted(PH.findall(v)) != sorted(PH.findall(base[k])):
            print(f"[{code}] Platzhalter abweichend in {k}: {PH.findall(v)} vs {PH.findall(base[k])}"); errors += 1
        if re.search(r"%(?!\d+\$[sd])", v):
            print(f"[{code}] einzelnes % in {k}"); errors += 1
    out = ['<?xml version="1.0" encoding="utf-8"?>', "<resources>"]
    for k in base:
        if k in S:
            out.append(f'    <string name="{k}">{esc(S[k])}</string>')
    out.append("</resources>")
    d = os.path.join(root, "app/src/main/res", folder)
    os.makedirs(d, exist_ok=True)
    open(os.path.join(d, "strings.xml"), "w", encoding="utf-8").write("\n".join(out) + "\n")
print("Fehler:", errors)
sys.exit(1 if errors else 0)
