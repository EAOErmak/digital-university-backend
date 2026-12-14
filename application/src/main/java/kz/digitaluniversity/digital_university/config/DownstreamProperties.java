package kz.digitaluniversity.digital_university.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.net.URI;
import java.time.Duration;

@ConfigurationProperties("app.downstream")
public record DownstreamProperties(URI baseUrl, Duration timeout) {
    public DownstreamProperties {
        if (baseUrl != null
                && (!baseUrl.isAbsolute()
                        || !("http".equals(baseUrl.getScheme())
                                || "https".equals(baseUrl.getScheme()))))
            throw new IllegalArgumentException(
                    "downstream base URL must be an absolute HTTP(S) URL");
        if (timeout == null || timeout.isNegative() || timeout.isZero())
            throw new IllegalArgumentException("downstream timeout must be positive");
    }
}
