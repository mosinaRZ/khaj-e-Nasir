#!/usr/bin/env python3
"""Static sanity checks for the Go sources (no Go toolchain needed).

Checks: unused/missing imports, references to non-existent exported
identifiers of internal packages, duplicate declarations, missing English
function comments, balanced brackets and file size (no heavy files).
Run:  python3 tools/check_go.py
"""
import os, re, sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
MODULE = "khajenasir-man"
MAX_LINES = 300
STD_ALIAS = {"net/http": "http", "crypto/rand": "rand", "math/rand": "rand", "math/big": "big", "encoding/json": "json",
             "encoding/hex": "hex", "encoding/base64": "base64", "encoding/csv": "csv", "crypto/sha256": "sha256",
             "crypto/hmac": "hmac", "crypto/subtle": "subtle", "log/slog": "slog", "os/signal": "signal",
             "runtime/debug": "debug", "path/filepath": "filepath", "html": "html"}

def strip(src):
    """Remove comments and string/char literals (keeps newlines)."""
    out, i, n = [], 0, len(src)
    while i < n:
        c = src[i]
        if src.startswith("//", i):
            j = src.find("\n", i); j = n if j < 0 else j
            i = j
        elif src.startswith("/*", i):
            j = src.find("*/", i + 2); j = n if j < 0 else j + 2
            out.append("\n" * src.count("\n", i, j)); i = j
        elif c == '"':
            j = i + 1
            while j < n and src[j] != '"':
                j += 2 if src[j] == "\\" else 1
            out.append('""'); i = j + 1
        elif c == "`":
            j = src.find("`", i + 1); j = n if j < 0 else j
            out.append('``' + "\n" * src.count("\n", i, j)); i = j + 1
        elif c == "'":
            j = i + 1
            while j < n and src[j] != "'":
                j += 2 if src[j] == "\\" else 1
            out.append("''"); i = j + 1
        else:
            out.append(c); i += 1
    return "".join(out)

def parse_imports(src):
    imps = []
    for m in re.finditer(r'^import\s*\((.*?)^\)', src, re.S | re.M):
        for line in m.group(1).splitlines():
            mm = re.match(r'\s*(?:(\w+|_|\.)\s+)?"([^"]+)"', line)
            if mm: imps.append((mm.group(1), mm.group(2)))
    for mm in re.finditer(r'^import\s+(?:(\w+|_|\.)\s+)?"([^"]+)"', src, re.M):
        imps.append((mm.group(1), mm.group(2)))
    return imps

def ident_of(alias, path):
    if alias: return alias
    return STD_ALIAS.get(path, path.rsplit("/", 1)[-1])

def exports_of(src):
    """Top-level exported identifiers of one file."""
    names, block = set(), None
    for line in strip(src).splitlines():
        if block:
            if line.startswith(")"): block = None; continue
            m = re.match(r'\t([A-Z]\w*)', line)
            if m: names.add(m.group(1))
            if block == "type":
                pass
            continue
        m = re.match(r'(const|var|type)\s*\($', line)
        if m: block = m.group(1); continue
        m = re.match(r'(?:func|type|const|var)\s+([A-Z]\w*)', line)
        if m: names.add(m.group(1))
    return names

def main():
    files = []
    for d, _, fs in os.walk(ROOT):
        for f in fs:
            if f.endswith(".go"): files.append(os.path.join(d, f))
    errors = []
    pkg_exports, pkg_dirs = {}, {}
    for p in files:
        if p.endswith("_test.go"): continue
        src = open(p, encoding="utf-8").read()
        d = os.path.dirname(p)
        pkg_exports.setdefault(d, set()).update(exports_of(src))
    all_idents = set()
    for p in files:
        for a, path in parse_imports(open(p, encoding="utf-8").read()):
            all_idents.add(ident_of(a, path))
    known = {i for i in all_idents if i not in ("_", ".")} | {"fmt", "strings", "time", "context", "errors", "os", "io", "sort", "strconv", "regexp", "bytes", "sync", "unicode"}
    decls = {}
    for p in files:
        rel = os.path.relpath(p, ROOT)
        raw = open(p, encoding="utf-8").read()
        code = strip(raw)
        lines = raw.splitlines()
        if len(lines) > MAX_LINES: errors.append(f"{rel}: {len(lines)} lines (> {MAX_LINES}) heavy file")
        for ch_o, ch_c in ("{}", "()", "[]"):
            if code.count(ch_o) != code.count(ch_c): errors.append(f"{rel}: unbalanced {ch_o}{ch_c} ({code.count(ch_o)} vs {code.count(ch_c)})")
        imps = parse_imports(raw)
        body = re.sub(r'^import\s*\(.*?^\)', '', code, flags=re.S | re.M)
        body = re.sub(r'^import\s+.*$', '', body, flags=re.M)
        imported = {}
        for a, path in imps:
            if a == "_": continue
            ident = ident_of(a, path)
            imported[ident] = path
            if not re.search(r'(?<![\w.])' + re.escape(ident) + r'\.', body):
                errors.append(f"{rel}: unused import {path}")
        for m in set(re.findall(r'(?<![\w.])(\w+)\.[A-Za-z_]', body)):
            if m in known and m not in imported:
                # allow local variable shadows: only flag when used like Pkg.Exported or pkg.func
                errors.append(f"{rel}: '{m}.' used but not imported")
        for ident, path in imported.items():
            if path.startswith(MODULE + "/"):
                d = os.path.join(ROOT, path[len(MODULE) + 1:])
                ex = pkg_exports.get(d, set())
                for name in set(re.findall(r'(?<![\w.])' + re.escape(ident) + r'\.([A-Za-z_]\w*)', body)):
                    if name[0].isupper() and name not in ex:
                        errors.append(f"{rel}: {ident}.{name} does not exist in {path}")
        pkgdir = os.path.dirname(p)
        for i, line in enumerate(code.splitlines()):
            m = re.match(r'func\s+(?:\((\w+)\s+\*?(\w+)(?:\[[^\]]*\])?\)\s+)?(\w+)', line)
            if not m: continue
            recv, name = m.group(2), m.group(3)
            if not p.endswith("_test.go") or True:
                key = (pkgdir, recv, name)
                if name not in ("init", "main") or recv:
                    if key in decls and not p.endswith("_test.go"):
                        errors.append(f"{rel}:{i+1}: redeclared {recv + '.' if recv else ''}{name} (also in {decls[key]})")
                    decls[key] = rel
            j = i - 1
            while j >= 0 and lines[j].strip() == "": j -= 1
            if j < 0 or not lines[j].strip().startswith("//"):
                errors.append(f"{rel}:{i+1}: func {name} has no comment")
    for e in sorted(set(errors)): print(e)
    print(f"checked {len(files)} files, {len(set(errors))} problem(s)")
    return 1 if errors else 0

if __name__ == "__main__":
    sys.exit(main())
