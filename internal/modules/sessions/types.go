package sessions

import "net/http"

// httpxRequest aliases *http.Request so TargetFunc signatures stay short.
type httpxRequest = *http.Request
