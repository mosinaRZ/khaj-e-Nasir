package payroll

import "khajenasir-man/internal/platform/mongox"

// baseWithID returns a Base carrying only an ID (test helper).
func baseWithID(id string) mongox.Base { return mongox.Base{ID: id} }
