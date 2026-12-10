package storage

import (
	"net/http"
	"path/filepath"
)

// Serve streams a stored file with HTTP Range support (needed for video
// seeking and resumable downloads). When downloadName is not empty the
// browser is told to save the file under that name.
func (l *Local) Serve(w http.ResponseWriter, r *http.Request, rel, downloadName string) error {
	f, err := l.Open(rel)
	if err != nil {
		return err
	}
	defer f.Close()
	st, err := f.Stat()
	if err != nil {
		return err
	}
	if downloadName != "" {
		w.Header().Set("Content-Disposition", `attachment; filename="`+SafeName(downloadName)+`"`)
	}
	w.Header().Set("Cache-Control", "private, max-age=0, must-revalidate")
	http.ServeContent(w, r, filepath.Base(rel), st.ModTime(), f)
	return nil
}
