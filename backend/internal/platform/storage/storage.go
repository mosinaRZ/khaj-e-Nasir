// Package storage provides safe local-disk file storage for uploads
// (assignment attachments, ad posters) and for reading recordings.
package storage

import (
	"errors"
	"io"
	"os"
	"path/filepath"
	"regexp"
	"strings"

	"khajenasir-man/internal/platform/apperr"
)

// Local stores files below a root directory.
type Local struct{ Root string }

// unsafeNameRe matches characters that are not allowed in stored file names.
var unsafeNameRe = regexp.MustCompile(`[^a-zA-Z0-9._-]+`)

// New creates a Local store rooted at dir (created on demand).
func New(dir string) *Local { return &Local{Root: dir} }

// SafeName returns a file name with only safe characters.
func SafeName(name string) string {
	name = filepath.Base(name)
	name = unsafeNameRe.ReplaceAllString(name, "_")
	if name == "" || name == "." || name == ".." {
		return "file"
	}
	return name
}

// Abs resolves a relative path inside the root, rejecting traversal attempts.
func (l *Local) Abs(rel string) (string, error) {
	root := filepath.Clean(l.Root)
	full := filepath.Join(root, filepath.FromSlash(rel))
	if full != root && !strings.HasPrefix(full, root+string(os.PathSeparator)) {
		return "", apperr.BadRequest("invalid file path")
	}
	return full, nil
}

// Save writes r to rel, failing if it exceeds maxBytes. It returns the size.
func (l *Local) Save(rel string, r io.Reader, maxBytes int64) (int64, error) {
	full, err := l.Abs(rel)
	if err != nil {
		return 0, err
	}
	if err := os.MkdirAll(filepath.Dir(full), 0o750); err != nil {
		return 0, err
	}
	tmp, err := os.CreateTemp(filepath.Dir(full), ".upload-*")
	if err != nil {
		return 0, err
	}
	defer os.Remove(tmp.Name())
	n, err := io.Copy(tmp, io.LimitReader(r, maxBytes+1))
	if cerr := tmp.Close(); err == nil {
		err = cerr
	}
	if err != nil {
		return 0, err
	}
	if n > maxBytes {
		return 0, apperr.BadRequest("file is too large")
	}
	return n, os.Rename(tmp.Name(), full)
}

// Open opens a stored file for reading.
func (l *Local) Open(rel string) (*os.File, error) {
	full, err := l.Abs(rel)
	if err != nil {
		return nil, err
	}
	f, err := os.Open(full)
	if errors.Is(err, os.ErrNotExist) {
		return nil, apperr.NotFound("file")
	}
	return f, err
}

// Remove deletes a stored file (missing files are not an error).
func (l *Local) Remove(rel string) error {
	full, err := l.Abs(rel)
	if err != nil {
		return err
	}
	if err := os.Remove(full); err != nil && !errors.Is(err, os.ErrNotExist) {
		return err
	}
	return nil
}
