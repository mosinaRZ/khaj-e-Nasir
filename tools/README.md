# tools

Offline sanity checks that need only Python 3 (useful when no Go toolchain is at hand):
`python3 tools/check_go.py` (imports, identifiers, duplicates, comments, file size) and `python3 tools/check_unused_vars.py` (heuristic).
They do not replace `go vet` and `go test`.
