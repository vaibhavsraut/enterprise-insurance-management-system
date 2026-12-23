package com.insurance.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.List;

@Component
@ConfigurationProperties(prefix = "app")
@Getter
@Setter
public class AppProperties {

    private Jwt jwt = new Jwt();
    private Cors cors = new Cors();
    private Premium premium = new Premium();
    private Dashboard dashboard = new Dashboard();

    @Getter
    @Setter
    public static class Jwt {
        private String secret;
        private long expirationMs = 3_600_000L;
    }

    @Getter
    @Setter
    public static class Cors {
        /** Comma separated list of allowed frontend origins. */
        private String allowedOrigins = "http://localhost:5173";

        public List<String> allowedOriginList() {
            return Arrays.stream(allowedOrigins.split(","))
                    .map(String::trim)
                    .filter(origin -> !origin.isEmpty())
                    .toList();
        }
    }

    @Getter
    @Setter
    public static class Premium {
        private BigDecimal taxPercent = new BigDecimal("18");
    }

    @Getter
    @Setter
    public static class Dashboard {
        private int renewalWindowDays = 30;
    }
}
