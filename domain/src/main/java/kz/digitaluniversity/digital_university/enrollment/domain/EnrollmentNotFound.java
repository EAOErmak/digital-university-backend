package kz.digitaluniversity.digital_university.enrollment.domain;

public class EnrollmentNotFound extends RuntimeException {
    public EnrollmentNotFound() {
        super("EnrollmentNotFound");
    }
}
