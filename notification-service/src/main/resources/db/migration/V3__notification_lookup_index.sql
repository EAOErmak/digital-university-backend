-- ReadController filters by enrollment; existing UNIQUE(event_id) cannot serve that lookup.
CREATE INDEX notifications_enrollment ON notifications(enrollment_id);
