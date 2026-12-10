package recordings

import "net/http"

// httpxRequest aliases *http.Request so TargetFunc signatures stay short.
type httpxRequest = *http.Request
