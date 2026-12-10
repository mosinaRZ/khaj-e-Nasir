package httpx

import "khajenasir-man/internal/platform/apperr"

// Put stores *v in m[key] when v is non-nil. It is the building block for
// partial (PATCH) updates: DTO fields are pointers and only provided fields
// end up in the update document.
func Put[T any](m map[string]any, key string, v *T) {
	if v != nil {
		m[key] = *v
	}
}

// RequireChanges returns a BadRequest error when a patch contains no fields.
func RequireChanges(m map[string]any) error {
	if len(m) == 0 {
		return apperr.BadRequest("no fields to update")
	}
	return nil
}
