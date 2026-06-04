package com.glmapper.llm.metrics;

import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Tags;
import java.util.concurrent.TimeUnit;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * @Classname MicrometerLlmTimingRecorder
 * @Description TODO
 * @Date 6/4/26 11:12 AM
 * @Created by glmapper
 */
@Component
@ConditionalOnBean(MeterRegistry.class)
@ConditionalOnProperty(
        prefix = "llm.gateway.timing.metrics",
        name = "enabled",
        havingValue = "true",
        matchIfMissing = true
)
public class MicrometerLlmTimingRecorder implements LlmTimingRecorder {

    private static final String NONE = "none";

    private final MeterRegistry meterRegistry;

    private final LlmGatewayTimingProperties properties;

    public MicrometerLlmTimingRecorder(
            MeterRegistry meterRegistry,
            LlmGatewayTimingProperties properties
    ) {
        this.meterRegistry = meterRegistry;
        this.properties = properties;
    }

    @Override
    public void recordFirstOutput(LlmTimingSnapshot snapshot) {
        if (snapshot.ttftNanos() == null) {
            return;
        }

        meterRegistry.timer(
                        properties.getMetrics().getMeterPrefix() + ".ttft",
                        tags(snapshot)
                )
                .record(snapshot.ttftNanos(), TimeUnit.NANOSECONDS);
    }

    @Override
    public void recordCompleted(LlmTimingSnapshot snapshot) {
        if (snapshot.totalNanos() != null) {
            meterRegistry.timer(
                            properties.getMetrics().getMeterPrefix() + ".total",
                            tags(snapshot)
                    )
                    .record(snapshot.totalNanos(), TimeUnit.NANOSECONDS);
        }

        meterRegistry.summary(
                        properties.getMetrics().getMeterPrefix() + ".response.bytes",
                        tags(snapshot)
                )
                .record(snapshot.responseBytes());

        if (snapshot.ttftNanos() == null) {
            meterRegistry.counter(
                            properties.getMetrics().getMeterPrefix() + ".ttft.missing",
                            tags(snapshot)
                    )
                    .increment();
        }
    }

    private Tags tags(LlmTimingSnapshot snapshot) {
        Tags tags = Tags.of(
                "route", tagValue(snapshot.routeId()),
                "method", tagValue(snapshot.method()),
                "stream", tagValue(snapshot.streamMode()),
                "status", snapshot.status() == null ? NONE : String.valueOf(snapshot.status()),
                "status_class", tagValue(snapshot.statusClass()),
                "outcome", tagValue(snapshot.outcome())
        );

        if (properties.getMetrics().isIncludeModelTag()) {
            tags = tags.and("model", tagValue(snapshot.model()));
        }

        if (properties.getMetrics().isIncludeTenantTag()) {
            tags = tags.and("tenant", tagValue(snapshot.tenant()));
        }

        return tags;
    }

    private String tagValue(String value) {
        if (value == null || value.isBlank()) {
            return NONE;
        }

        String normalized = value.trim();

        if (normalized.length() > 80) {
            return normalized.substring(0, 80);
        }

        return normalized;
    }
}
