package kz.digitaluniversity.digital_university.enrollment.controller;

import kz.digitaluniversity.digital_university.enrollment.domain.EnrollmentStatus;
import kz.digitaluniversity.digital_university.enrollment.dto.CreateEnrollmentRequestDto;
import kz.digitaluniversity.digital_university.enrollment.entity.Enrollment;
import kz.digitaluniversity.digital_university.enrollment.service.EnrollmentService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@Controller
@RestController
@RequestMapping("/enrollment")
@RequiredArgsConstructor
public class EnrollmentController {

    private final EnrollmentService enrollmentService;

    @PostMapping
    public Enrollment createEnrollment(@RequestBody CreateEnrollmentRequestDto request){
        return enrollmentService.createEnrollment(request.getStudent_id(), request.getCourse_id());
    }

    @GetMapping("/student/{studentId}")
    public List<Enrollment> getEnrollmentsByStudentId(@PathVariable Long student_id){
        return enrollmentService.getEnrollmentsByStudent(student_id);
    }

    @GetMapping("/course/{courseId}")
    public List<Enrollment> getEnrollmentsByCoursetId(@PathVariable Long course_id){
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
