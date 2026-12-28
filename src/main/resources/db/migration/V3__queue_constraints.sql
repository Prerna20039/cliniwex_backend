ALTER TABLE queue ADD CONSTRAINT uq_queue_appointment UNIQUE (appointment_id);
ALTER TABLE queue ADD CONSTRAINT uq_queue_token UNIQUE (doctor_id, queue_date, token_number);
CREATE UNIQUE INDEX uq_queue_one_in_progress ON queue (doctor_id, queue_date)
    WHERE status = 'IN_PROGRESS';
CREATE UNIQUE INDEX uq_agent_one_pending ON agent_request (patient_id, doctor_id)
    WHERE status = 'PENDING';
