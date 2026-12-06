package sms

import (
	"go.mongodb.org/mongo-driver/bson"

	"khajenasir-man/internal/platform/mongox"
)

// findNewest returns query options that sort by creation time, newest first.
func findNewest() mongox.FindOpts {
	return mongox.FindOpts{Sort: bson.D{{Key: "createdAt", Value: -1}}, Limit: 200}
}
