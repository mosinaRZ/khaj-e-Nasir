#!/usr/bin/env python3
"""Heuristic check for declared-but-unused local variables in Go code."""
import os, re, sys
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from check_go import strip, ROOT

problems = 0
for d, _, fs in os.walk(ROOT):
    for f in fs:
        if not f.endswith(".go"): continue
        p = os.path.join(d, f)
        code = strip(open(p, encoding="utf-8").read())
        # split into top-level function bodies
        for m in re.finditer(r'^func .*?^\}', code, re.S | re.M):
            body = m.group(0)
            decl = set()
            for dm in re.finditer(r'^\s*(?:if |for |switch |else if )?([A-Za-z_]\w*(?:\s*,\s*[A-Za-z_]\w*)*)\s*:=', body, re.M):
                for name in re.split(r'\s*,\s*', dm.group(1)):
                    if name != "_": decl.add(name)
            for dm in re.finditer(r'\bvar\s+([A-Za-z_]\w*)\b', body):
                decl.add(dm.group(1))
            for name in decl:
                if len(re.findall(r'(?<![\w.])' + re.escape(name) + r'\b', body)) <= 1:
                    line = code[:m.start()].count("\n") + body[:body.find(name)].count("\n") + 1
                    print(f"{os.path.relpath(p, ROOT)}:{line}: variable '{name}' may be unused")
                    problems += 1
print(f"{problems} potential problem(s)")
