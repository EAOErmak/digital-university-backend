package kz.digitaluniversity.digital_university.enrollment.domain;

public class DownstreamRejected extends RuntimeException {
    public DownstreamRejected() {
        super("DownstreamRejected");
    }
}
