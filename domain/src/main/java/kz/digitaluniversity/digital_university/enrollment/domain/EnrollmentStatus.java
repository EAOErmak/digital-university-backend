package kz.digitaluniversity.digital_university.enrollment.domain;

public sealed interface EnrollmentStatus {
    record Enrolled() implements EnrollmentStatus {
        public String name() {
            return "ENROLLED";
        }
    }

    record Studying() implements EnrollmentStatus {
        public String name() {
            return "STUDYING";
        }
    }

    record Completed() implements EnrollmentStatus {
        public String name() {
            return "COMPLETED";
        }
    }

    record Failed() implements EnrollmentStatus {
        public String name() {
            return "FAILED";
        }
    }

    EnrollmentStatus ENROLLED = new Enrolled();
    EnrollmentStatus STUDYING = new Studying();
    EnrollmentStatus COMPLETED = new Completed();
    EnrollmentStatus FAILED = new Failed();

    String name();

    static EnrollmentStatus valueOf(String name) {
        return switch (name) {
            case "ENROLLED" -> ENROLLED;
            case "STUDYING" -> STUDYING;
            case "COMPLETED" -> COMPLETED;
            case "FAILED" -> FAILED;
            default -> throw new IllegalArgumentException("Unknown enrollment status");
        };
    }

    static EnrollmentStatus[] values() {
        return new EnrollmentStatus[] {ENROLLED, STUDYING, COMPLETED, FAILED};
    }
}
