// Initiates a single-node replica set (needed for multi-document transactions).
// Runs with the root credentials passed by docker-compose.
try {
  rs.status();
  print("replica set already initiated");
} catch (e) {
  rs.initiate({ _id: "rs0", members: [{ _id: 0, host: "mongo:27017" }] });
  print("replica set initiated");
}
