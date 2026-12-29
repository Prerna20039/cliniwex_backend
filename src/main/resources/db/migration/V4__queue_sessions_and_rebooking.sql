-- One row per doctor per day: the token counter and the lock for that day's queue
CREATE TABLE queue_session (
    doctor_id bigint NOT NULL,
    queue_date date NOT NULL,
    last_token integer NOT NULL DEFAULT 0,
    PRIMARY KEY (doctor_id, queue_date)
);

INSERT INTO queue_session (doctor_id, queue_date, last_token)
SELECT doctor_id, queue_date, coalesce(max(token_number), 0)
  FROM queue
 WHERE doctor_id IS NOT NULL AND queue_date IS NOT NULL
 GROUP BY doctor_id, queue_date;

-- A cancelled appointment no longer blocks booking again on the same day
ALTER TABLE appointments DROP CONSTRAINT IF EXISTS uk_patient_date;
CREATE UNIQUE INDEX uq_appointment_active_per_day ON appointments (patient_id, appointment_date)
    WHERE status <> 'CANCELLED';
