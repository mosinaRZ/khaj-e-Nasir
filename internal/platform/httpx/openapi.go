package httpx

import (
	"regexp"
	"sort"
	"strings"
)

// pathParamRe finds {name} path parameters in a route path.
var pathParamRe = regexp.MustCompile(`\{([a-zA-Z0-9_]+)\}`)

// BuildOpenAPI renders a minimal OpenAPI 3.0 document from the route table.
// It is generated from code so the contract can never drift from the routes;
// request/response schemas are documented in each module's README.
func BuildOpenAPI(routes []Route, title, version string) map[string]any {
	paths := map[string]map[string]any{}
	for _, r := range routes {
		item, ok := paths[r.Path]
		if !ok {
			item = map[string]any{}
			paths[r.Path] = item
		}
		op := map[string]any{
			"summary":     r.Summary,
			"tags":        []string{r.Tag},
			"operationId": operationID(r),
			"responses":   map[string]any{"200": map[string]any{"description": "OK"}},
		}
		if params := pathParams(r.Path); len(params) > 0 {
			op["parameters"] = params
		}
		if !r.Public {
			op["security"] = []map[string][]string{{"bearerAuth": {}}}
		}
		if r.Perm != "" {
			op["x-permission"] = r.Perm
		}
		item[strings.ToLower(r.Method)] = op
	}
	return map[string]any{
		"openapi": "3.0.3",
		"info":    map[string]any{"title": title, "version": version},
		"paths":   paths,
		"components": map[string]any{
			"securitySchemes": map[string]any{
				"bearerAuth": map[string]any{"type": "http", "scheme": "bearer", "bearerFormat": "JWT"},
			},
		},
	}
}

// operationID derives a stable operation ID from the method and path.
func operationID(r Route) string {
	parts := []string{strings.ToLower(r.Method)}
	for _, seg := range strings.Split(strings.Trim(r.Path, "/"), "/") {
		seg = strings.Trim(seg, "{}")
		if seg != "" && seg != "v1" {
			parts = append(parts, seg)
		}
	}
	return strings.Join(parts, "_")
}

// pathParams lists the path parameters of a route as OpenAPI parameter objects.
func pathParams(path string) []map[string]any {
	var out []map[string]any
	for _, m := range pathParamRe.FindAllStringSubmatch(path, -1) {
		out = append(out, map[string]any{"name": m[1], "in": "path", "required": true, "schema": map[string]any{"type": "string"}})
	}
	sort.Slice(out, func(i, j int) bool { return out[i]["name"].(string) < out[j]["name"].(string) })
	return out
}
