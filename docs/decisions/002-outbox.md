# Live updates across instances

**Problem.** A change handled by one instance must reach a patient connected to another,
and must not be lost if the instance dies right after committing.

**Choice.** The queue change and an outbox row commit in one transaction. A relay on each
instance claims rows with `FOR UPDATE SKIP LOCKED` and publishes them to Redis. Every
instance receives them and sends its own clients a fresh snapshot from the database.

**Why SKIP LOCKED here but not for "call next"?** Outbox rows are independent jobs.
Patients in a queue must be served in order.

**Delivery.** The relay is at least once. Duplicates are harmless because an event carries
no state.

**Limits.** Redis pub/sub does not store messages. An instance cut off from Redis misses
them until the next change or a client reconnect. Polling adds up to 200 ms of delay.
