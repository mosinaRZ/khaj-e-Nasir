// Package mongox wraps the MongoDB driver with a small generic data-access
// layer: a typed Store with soft-delete and optimistic-versioning helpers,
// index builders, sequence counters and transactions.
package mongox

import (
	"context"
	"time"

	"go.mongodb.org/mongo-driver/mongo"
	"go.mongodb.org/mongo-driver/mongo/options"
	"go.mongodb.org/mongo-driver/mongo/readpref"
)

// Client bundles the driver client with the selected database.
type Client struct {
	Mongo *mongo.Client
	DB    *mongo.Database
}

// Connect opens a connection, verifies it with a ping and selects the database.
func Connect(ctx context.Context, uri, dbName string) (*Client, error) {
	cctx, cancel := context.WithTimeout(ctx, 15*time.Second)
	defer cancel()
	c, err := mongo.Connect(cctx, options.Client().ApplyURI(uri))
	if err != nil {
		return nil, err
	}
	cl := &Client{Mongo: c, DB: c.Database(dbName)}
	if err := cl.Ping(cctx); err != nil {
		return nil, err
	}
	return cl, nil
}

// Ping checks that the primary is reachable.
func (c *Client) Ping(ctx context.Context) error {
	return c.Mongo.Ping(ctx, readpref.Primary())
}

// Close disconnects from the server.
func (c *Client) Close(ctx context.Context) error { return c.Mongo.Disconnect(ctx) }

// WithTx runs fn inside a multi-document transaction (requires a replica set).
func (c *Client) WithTx(ctx context.Context, fn func(ctx context.Context) error) error {
	sess, err := c.Mongo.StartSession()
	if err != nil {
		return err
	}
	defer sess.EndSession(ctx)
	_, err = sess.WithTransaction(ctx, func(sc mongo.SessionContext) (any, error) {
		return nil, fn(sc)
	})
	return err
}
