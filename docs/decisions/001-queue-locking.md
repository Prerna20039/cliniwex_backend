# Queue locking

**Problem.** Accept, cancel, call next and complete can run at the same time for one queue.

**Choice.** One `queue_session` row per doctor per day. Every queue change locks it before
reading queue or appointment rows, so changes to one queue run one at a time.
The same row holds the token counter (`... RETURNING last_token`).
Unique constraints are the backstop if code ever skips the lock.

**Why not lock the doctor row (Stage 1)?** It also blocks unrelated doctor updates and
covers all dates. It was also not taken before cancel read its rows.

**Why not `FOR UPDATE SKIP LOCKED`?** It lets many workers take different jobs. Here one
patient is served at a time in token order. Two "call next" requests could pick two
different patients, and a row locked by a cancel would be skipped.

**Trade-off.** One queue cannot be changed in parallel. Different doctors do not block each other.

**Not covered.** Booking takes no session lock; a unique index allows one
non-cancelled appointment per patient per day.
