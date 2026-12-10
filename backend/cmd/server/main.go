// Command server runs the Khajenasir Man backend: a modular monolith that
// exposes the REST API, the SSE stream and the background workers (jobs and
// SMS delivery).
package main

import (
	"context"
	"errors"
	"log/slog"
	"net/http"
	"os"
	"os/signal"
	"syscall"
	"time"
	_ "time/tzdata" // embed the tz database so Asia/Tehran works in minimal images

	"khajenasir-man/internal/config"
	"khajenasir-man/internal/platform/mongox"
)

// main loads the configuration, builds all services and serves HTTP until a
// termination signal arrives.
func main() {
	log := slog.New(slog.NewJSONHandler(os.Stdout, nil))
	slog.SetDefault(log)
	if err := run(log); err != nil {
		log.Error("fatal", "err", err)
		os.Exit(1)
	}
}

// run wires everything together and blocks until shutdown.
func run(log *slog.Logger) error {
	cfg, err := config.Load()
	if err != nil {
		return err
	}
	ctx, stop := signal.NotifyContext(context.Background(), syscall.SIGINT, syscall.SIGTERM)
	defer stop()

	mc, err := mongox.Connect(ctx, cfg.MongoURI, cfg.MongoDB)
	if err != nil {
		return err
	}
	defer mc.Close(context.Background())

	s := buildCore(cfg, log, mc)
	s.buildAcademic()
	s.buildOps()
	if err := s.ensureIndexes(ctx); err != nil {
		return err
	}
	if err := s.seedDefaults(ctx); err != nil {
		return err
	}
	go s.Jobs.Run(ctx)
	go s.SMS.Run(ctx)

	srv := &http.Server{
		Addr:              cfg.HTTPAddr,
		Handler:           s.buildRouter().Handler(),
		ReadHeaderTimeout: 10 * time.Second,
		ReadTimeout:       2 * time.Minute,
		WriteTimeout:      0, // SSE streams and large recording downloads need unlimited writes
		IdleTimeout:       2 * time.Minute,
	}
	errCh := make(chan error, 1)
	go func() {
		log.Info("listening", "addr", cfg.HTTPAddr, "env", cfg.Env)
		errCh <- srv.ListenAndServe()
	}()
	select {
	case err := <-errCh:
		if !errors.Is(err, http.ErrServerClosed) {
			return err
		}
	case <-ctx.Done():
		log.Info("shutting down")
	}
	shutdownCtx, cancel := context.WithTimeout(context.Background(), 20*time.Second)
	defer cancel()
	return srv.Shutdown(shutdownCtx)
}
