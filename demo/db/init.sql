DROP TABLE IF EXISTS result;
DROP TABLE IF EXISTS input;

CREATE TABLE input (
    id SERIAL PRIMARY KEY,
    description TEXT NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'pending',

    CONSTRAINT chk_input_status CHECK (status IN ('pending', 'in_process', 'processed'))
);

CREATE INDEX idx_input_pending ON input (id) WHERE status = 'pending';

CREATE TABLE result (
    id SERIAL PRIMARY KEY,
    input_id INT NOT NULL REFERENCES input (id),
    worker_identifier VARCHAR(50) NOT NULL,           
    result TEXT NOT NULL,
    date TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT uq_result_input UNIQUE (input_id)
);

SELECT setseed(0.5);   

INSERT INTO input (description)
SELECT 'Tarea ' || g || ' - ' || substr(md5(random()::text), 1, 10)
FROM generate_series(1, 300) AS g;

SELECT status, COUNT(*) AS total FROM input GROUP BY status;