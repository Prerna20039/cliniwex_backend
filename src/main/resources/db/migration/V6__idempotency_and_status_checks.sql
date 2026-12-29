-- One row per booking attempt the client labelled; a retry returns the same appointment
CREATE TABLE idempotency_key (
    patient_id bigint NOT NULL,
    idem_key varchar(100) NOT NULL,
    doctor_id bigint NOT NULL,
    appointment_id bigint,
    created_at timestamptz NOT NULL DEFAULT now(),
    PRIMARY KEY (patient_id, idem_key)
);

-- NOT VALID: applies to new writes without failing on old rows
ALTER TABLE appointments ADD CONSTRAINT ck_appointment_status
    CHECK (status IN ('PENDING', 'ACCEPTED', 'COMPLETED', 'CANCELLED')) NOT VALID;
ALTER TABLE queue ADD CONSTRAINT ck_queue_status
    CHECK (status IN ('WAITING', 'IN_PROGRESS', 'DONE', 'CANCELLED')) NOT VALID;
