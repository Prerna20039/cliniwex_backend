# Retries and status changes

**Retries.** The client sends an `Idempotency-Key` with a booking. The key is inserted in the
booking transaction, so a retry returns the same appointment and a failed attempt leaves
no key behind. Keys are kept for one day.

**Statuses.** `StatusMachine` lists every allowed change. The entities change status only
through `moveTo`, and database check constraints reject unknown values.
