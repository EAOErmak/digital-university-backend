package kz.digitaluniversity.digital_university.enrollment.service;

import kz.digitaluniversity.digital_university.course.repository.CourseRepository;
import kz.digitaluniversity.digital_university.enrollment.domain.*;
import kz.digitaluniversity.digital_university.enrollment.persistence.*;
import kz.digitaluniversity.digital_university.user.repository.UserRepository;

import lombok.RequiredArgsConstructor;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
@RequiredArgsConstructor
@Transactional
public class EnrollmentService {
    private final EnrollmentRepository enrollments;
    private final UserRepository users;
    private final CourseRepository courses;
    private final EnrollmentRule rules;
    private final EnrollmentApproval approval;

    public EnrollmentView register(Long userId, Long courseId) {
        String key = userId + ":" + courseId;
        if (enrollments.existsByBusinessKey(key)) throw new DuplicateEnrollment();
        var user = users.findById(userId).orElseThrow(EnrollmentNotFound::new);
        var course = courses.findById(courseId).orElseThrow(EnrollmentNotFound::new);
        try {
            return view(
                    enrollments.saveAndFlush(
                            Enrollment.builder()
                                    .user(user)
                                    .course(course)
                                    .businessKey(key)
                                    .build()));
        } catch (DataIntegrityViolationException ex) {
            // The UNIQUE key also protects concurrent registrations.
            if (ex.getMostSpecificCause() instanceof java.sql.SQLException sql
                    && "23505".equals(sql.getSQLState())) throw new DuplicateEnrollment();
            throw ex;
        }
    }

    @Transactional(readOnly = true)
    public EnrollmentView get(UUID id) {
        return view(enrollments.findById(id).orElseThrow(EnrollmentNotFound::new));
    }

    public EnrollmentView start(UUID id, String actor) {
        return changeStatus(id, EnrollmentStatus.STUDYING, actor);
    }

    public EnrollmentView changeStatus(UUID id, EnrollmentStatus target, String actor) {
        var row = enrollments.findForUpdate(id).orElseThrow(EnrollmentNotFound::new);
        rules.check(row.getStatus(), target, row.getUser().getId(), row.getCourse().getId());
        approval.approve(new EnrollmentId(id.toString()), target, actor);
        row.setStatus(target);
        return view(enrollments.saveAndFlush(row));
    }

    @Transactional(readOnly = true)
    public long count() {
        return enrollments.count();
    }

    private EnrollmentView view(Enrollment row) {
        return new EnrollmentView(
                new EnrollmentId(row.getId().toString()),
                row.getBusinessKey(),
                row.getUser().getId(),
                row.getCourse().getId(),
                row.getStatus());
    }
}
