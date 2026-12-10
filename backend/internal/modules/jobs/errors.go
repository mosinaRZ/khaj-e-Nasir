package jobs

import "errors"

// errUnknownKind is reported when no handler is registered for a job kind.
var errUnknownKind = errors.New("jobs: no handler registered for job kind")
