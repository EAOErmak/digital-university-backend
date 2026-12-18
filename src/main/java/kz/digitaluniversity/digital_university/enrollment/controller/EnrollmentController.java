package kz.digitaluniversity.digital_university.enrollment.controller;

import kz.digitaluniversity.digital_university.enrollment.domain.EnrollmentStatus;
import kz.digitaluniversity.digital_university.enrollment.dto.CreateEnrollmentRequestDto;
import kz.digitaluniversity.digital_university.enrollment.entity.Enrollment;
import kz.digitaluniversity.digital_university.enrollment.service.EnrollmentService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@Controller
@RestController
@RequestMapping("/enrollment")
@RequiredArgsConstructor
public class EnrollmentController {

    private final EnrollmentService enrollmentService;

    @PreAuthorize("hasRole('TEACHER') or #request.user_id.toString() == authentication.name")
    @PostMapping
    public Enrollment createEnrollment(@RequestBody CreateEnrollmentRequestDto request){
        return enrollmentService.createEnrollment(request.getUser_id(), request.getCourse_id());
    }

    @PreAuthorize("hasRole('TEACHER') or #user_id.toString() == authentication.name")
    @GetMapping("/user/{userId}")
    public List<Enrollment> getEnrollmentsByUserId(@PathVariable("userId") Long user_id){
        return enrollmentService.getEnrollmentsByUser(user_id);
    }

    @GetMapping("/course/{courseId}")
    public List<Enrollment> getEnrollmentsByCourseId(@PathVariable("courseId") Long course_id){
        return enrollmentService.getEnrollmentsByCourse(course_id);
    }

    @PatchMapping("/{enrollmentId}/status")
    public Enrollment changeStatus(
            @PathVariable("enrollmentId") Long enrollmentId,
            @RequestParam("status") EnrollmentStatus status
    ) {
        return enrollmentService.changeStatus(enrollmentId, status);
    }
}
