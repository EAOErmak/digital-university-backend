-- Actual repository access: findAllByUserId/findAllByCourseId ORDER BY id.
CREATE INDEX enrollments_user_history ON enrollments(user_id, id);
CREATE INDEX enrollments_course_history ON enrollments(course_id, id);
