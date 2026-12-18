-- Synthetic derived-shape benchmark, not authoritative enrollments or an EDA backdoor.
-- Repeatable: only this dedicated benchmark table is recreated.
CREATE SCHEMA IF NOT EXISTS di_lab;
DROP TABLE IF EXISTS di_lab.enrollment_search;
CREATE TABLE di_lab.enrollment_search (
 id BIGINT PRIMARY KEY, user_id BIGINT NOT NULL, course_id BIGINT NOT NULL,
 status VARCHAR(20) NOT NULL
);
INSERT INTO di_lab.enrollment_search
SELECT i, (i % 10000)+1, (i % 200)+1,
       (ARRAY['ENROLLED','STUDYING','COMPLETED','FAILED'])[1+(i%4)]
FROM generate_series(1,100000) AS i;
ANALYZE di_lab.enrollment_search;
-- The operator captures the same SELECT's JSON plan before and after this index.
-- CREATE INDEX enrollment_search_user_history ON di_lab.enrollment_search(user_id,id);
-- EXPLAIN (ANALYZE,BUFFERS,FORMAT JSON)
-- SELECT * FROM di_lab.enrollment_search WHERE user_id=42 ORDER BY id;
