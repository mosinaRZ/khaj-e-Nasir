.PHONY: tidy build test vet check run seed up down openapi

tidy:            ## download dependencies and write go.sum
	go mod tidy

build:           ## build the server and seed binaries into ./bin
	go build -o bin/server ./cmd/server
	go build -o bin/seed ./cmd/seed

test:            ## run unit tests (pure logic, no database needed)
	go test ./...

vet:             ## static analysis
	go vet ./...

check:           ## offline sanity checks (no Go toolchain needed)
	python3 tools/check_go.py
	python3 tools/check_unused_vars.py

run:             ## run locally (needs MongoDB, see .env.example)
	go run ./cmd/server

seed:            ## create default roles + the head account (edit the flags)
	go run ./cmd/seed -first Ali -last Rezaei -national-id 0499370899 -phone 09120000000 -holidays seed/iran-official-holidays-1405-1406.json

up:              ## start the full stack (API, MongoDB, LiveKit, egress, Caddy)
	docker compose up -d --build

down:
	docker compose down

openapi:         ## export the generated OpenAPI document of a running server
	curl -s http://localhost:8080/v1/openapi.json > api-openapi.json
