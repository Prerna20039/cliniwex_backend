-- Repairs old rows so that the V3 constraints can be added.

-- A database from before Stage 1 may lack these
ALTER TABLE queue ADD COLUMN IF NOT EXISTS doctor_id bigint;
ALTER TABLE queue ADD COLUMN IF NOT EXISTS queue_date date;

UPDATE queue q SET doctor_id = a.doctor_id FROM appointments a
 WHERE q.appointment_id = a.appointment_id AND q.doctor_id IS NULL;
UPDATE queue q SET queue_date = a.appointment_date FROM appointments a
 WHERE q.appointment_id = a.appointment_id AND q.queue_date IS NULL;

-- One queue row per appointment. Extra rows are kept in a side table.
CREATE TABLE queue_removed_duplicates AS
SELECT * FROM queue WHERE queue_id IN (
    SELECT queue_id FROM (
        SELECT queue_id, row_number() OVER (
                   PARTITION BY appointment_id
                   ORDER BY CASE status WHEN 'DONE' THEN 0 WHEN 'IN_PROGRESS' THEN 1
                                        WHEN 'WAITING' THEN 2 ELSE 3 END, queue_id) AS n
          FROM queue WHERE appointment_id IS NOT NULL) r
     WHERE n > 1);
DELETE FROM queue WHERE queue_id IN (SELECT queue_id FROM queue_removed_duplicates);

-- One consultation per doctor per day: the latest stays, older ones are closed
WITH extra AS (
    SELECT queue_id FROM (
        SELECT queue_id, row_number() OVER (
                   PARTITION BY doctor_id, queue_date ORDER BY token_number DESC, queue_id DESC) AS n
          FROM queue
         WHERE status = 'IN_PROGRESS' AND doctor_id IS NOT NULL AND queue_date IS NOT NULL) r
     WHERE n > 1),
closed AS (
    UPDATE queue SET status = 'DONE' WHERE queue_id IN (SELECT queue_id FROM extra)
    RETURNING appointment_id)
UPDATE appointments SET status = 'COMPLETED'
 WHERE appointment_id IN (SELECT appointment_id FROM closed);

-- Duplicate tokens: the first row keeps it, later rows move to the end of that day
WITH ranked AS (
    SELECT queue_id, doctor_id, queue_date,
           row_number() OVER (PARTITION BY doctor_id, queue_date, token_number ORDER BY queue_id) AS n,
           max(token_number) OVER (PARTITION BY doctor_id, queue_date) AS highest
      FROM queue
     WHERE doctor_id IS NOT NULL AND queue_date IS NOT NULL AND token_number IS NOT NULL),
moved AS (
    SELECT queue_id, highest + row_number() OVER (PARTITION BY doctor_id, queue_date ORDER BY queue_id) AS token
      FROM ranked WHERE n > 1),
renumbered AS (
    UPDATE queue q SET token_number = m.token FROM moved m WHERE q.queue_id = m.queue_id
    RETURNING q.appointment_id, q.token_number)
UPDATE appointments a SET token_number = r.token_number
  FROM renumbered r WHERE a.appointment_id = r.appointment_id;

-- One pending auto-join request per patient and doctor: keep the newest
UPDATE agent_request SET status = 'EXPIRED' WHERE id IN (
    SELECT id FROM (
        SELECT id, row_number() OVER (PARTITION BY patient_id, doctor_id ORDER BY id DESC) AS n
          FROM agent_request WHERE status = 'PENDING') r
     WHERE n > 1);
