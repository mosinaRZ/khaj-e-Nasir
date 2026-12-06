# syntax=docker/dockerfile:1
# Build stage. In Iran, set GOPROXY to a reachable mirror at build time:
#   docker build --build-arg GOPROXY=https://goproxy.io,direct .
FROM golang:1.22-alpine AS build
ARG GOPROXY=https://proxy.golang.org,direct
ENV GOPROXY=$GOPROXY CGO_ENABLED=0
WORKDIR /src
# go.sum is mandatory: the build fails without it so that dependencies are always
# verified (create it once with `go mod tidy` and commit it).
COPY go.mod go.sum ./
RUN go mod download && go mod verify
COPY . .
RUN go build -mod=readonly -trimpath -ldflags="-s -w" -o /out/server ./cmd/server \
 && go build -mod=readonly -trimpath -ldflags="-s -w" -o /out/seed ./cmd/seed

FROM alpine:3.20
RUN adduser -D -u 10001 app && mkdir -p /data/uploads /data/recordings && chown -R app /data
COPY --from=build /out/server /out/seed /usr/local/bin/
COPY seed /app/seed
USER app
EXPOSE 8080
ENTRYPOINT ["/usr/local/bin/server"]
