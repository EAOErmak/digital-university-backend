-- Academic database only: real filter, JOIN and grouping over authoritative data.
SELECT e.id, u.name AS student, c.name AS course, e.status
FROM enrollments e JOIN users u ON u.id=e.user_id JOIN courses c ON c.id=e.course_id
WHERE e.status IN ('STUDYING','COMPLETED') ORDER BY e.id DESC LIMIT 20;

SELECT c.id, c.name, count(e.id) AS enrollments,
       count(e.id) FILTER (WHERE e.status='COMPLETED') AS completed,
       round(100.0 * count(e.id) FILTER (WHERE e.status='COMPLETED') / NULLIF(count(e.id),0),2) AS completion_pct
FROM courses c LEFT JOIN enrollments e ON e.course_id=c.id
GROUP BY c.id,c.name ORDER BY enrollments DESC,c.id;

-- No JOIN to another service DB. Its local projection is queried separately.
SELECT user_id,status,count(*) FROM enrollments GROUP BY user_id,status ORDER BY user_id,status LIMIT 20;
