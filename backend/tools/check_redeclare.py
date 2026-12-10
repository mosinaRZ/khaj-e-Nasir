#!/usr/bin/env python3
"""Heuristic check for ':=' statements that declare no new variable in the same scope."""
import os, re, sys
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from check_go import strip, ROOT

problems = 0
for d, _, fs in os.walk(ROOT):
    for f in fs:
        if not f.endswith(".go"): continue
        p = os.path.join(d, f)
        lines = strip(open(p, encoding="utf-8").read()).splitlines()
        stack = [set()]
        for ln, line in enumerate(lines, 1):
            s = line.strip()
            # function signature: seed parameter names
            fm = re.match(r'func\s*(?:\([^)]*\)\s*)?\w*\s*\(([^)]*)\)', s)
            closing = len(s) - len(s.lstrip("}"))
            for _ in range(closing):
                if len(stack) > 1: stack.pop()
            m = re.match(r'([A-Za-z_]\w*(?:\s*,\s*[A-Za-z_]\w*)*)\s*:=', s)
            if m and not re.match(r'(if|for|switch|else)\b', s):
                names = [n for n in re.split(r'\s*,\s*', m.group(1)) if n != "_"]
                if names and all(n in stack[-1] for n in names):
                    print(f"{os.path.relpath(p, ROOT)}:{ln}: ':=' declares no new variable ({', '.join(names)})")
                    problems += 1
                stack[-1].update(names)
            opens = s.count("{") - (closing and 0)
            opens = s.count("{") - s.count("}") + closing  # net braces excluding the leading closers
            newscope = s.count("{") > 0 and not s.endswith("}")
            if re.search(r'\{\s*$', s):
                stack.append(set())
                if fm:
                    for part in fm.group(1).split(","):
                        toks = part.strip().split()
                        if toks: stack[-1].add(toks[0])
print(f"{problems} potential redeclaration(s)")
