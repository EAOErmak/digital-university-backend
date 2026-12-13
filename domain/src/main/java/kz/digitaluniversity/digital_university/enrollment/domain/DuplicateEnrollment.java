package kz.digitaluniversity.digital_university.enrollment.domain;

public class DuplicateEnrollment extends RuntimeException {
    public DuplicateEnrollment() {
        super("DuplicateEnrollment");
    }
}
