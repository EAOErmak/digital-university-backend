package kz.digitaluniversity.digital_university.enrollment.handler;

import io.swagger.v3.oas.annotations.responses.*;

import jakarta.validation.Valid;

import kz.digitaluniversity.digital_university.enrollment.dto.*;
import kz.digitaluniversity.digital_university.enrollment.service.EnrollmentService;

import lombok.RequiredArgsConstructor;

import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.net.URI;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/enrollments")
@RequiredArgsConstructor
public class EnrollmentController {
    private final EnrollmentService service;

    @PostMapping
    @ApiResponses({
        @ApiResponse(responseCode = "201"),
        @ApiResponse(responseCode = "400"),
        @ApiResponse(responseCode = "409")
    })
    public ResponseEntity<EnrollmentResponse> register(
            @Valid @RequestBody CreateEnrollmentRequestDto request) {
        var row = EnrollmentResponse.from(service.register(request.userId(), request.courseId()));
        return ResponseEntity.created(URI.create("/api/v1/enrollments/" + row.id())).body(row);
    }

    @GetMapping("/{id}")
    @ApiResponses({@ApiResponse(responseCode = "200"), @ApiResponse(responseCode = "404")})
    public EnrollmentResponse get(@PathVariable UUID id) {
        return EnrollmentResponse.from(service.get(id));
    }

    @PostMapping("/{id}/start")
    @PreAuthorize("hasRole('TEACHER')")
    @ApiResponses({
        @ApiResponse(responseCode = "200"),
        @ApiResponse(responseCode = "403"),
        @ApiResponse(responseCode = "503"),
        @ApiResponse(responseCode = "422")
    })
    public EnrollmentResponse start(@PathVariable UUID id, Authentication actor) {
        return EnrollmentResponse.from(service.start(id, actor.getName()));
    }
}
