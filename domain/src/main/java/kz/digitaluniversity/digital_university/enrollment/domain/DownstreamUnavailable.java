package kz.digitaluniversity.digital_university.enrollment.domain;

public class DownstreamUnavailable extends RuntimeException {
    public DownstreamUnavailable() {
        super("DownstreamUnavailable");
    }
}
