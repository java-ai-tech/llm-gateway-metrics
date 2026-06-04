package com.glmapper.llm.metrics;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * @Classname LoggingLlmTimingRecorder
 * @Description TODO
 * @Date 6/4/26 11:12 AM
 * @Created by glmapper
 */
@Component
@ConditionalOnProperty(
        prefix = "llm.gateway.timing.logging",
        name = "enabled",
        havingValue = "true",
        matchIfMissing = true
)
public class LoggingLlmTimingRecorder implements LlmTimingRecorder {

    private static final Logger LOGGER = LoggerFactory.getLogger(LoggingLlmTimingRecorder.class);

    @Override
    public void recordCompleted(LlmTimingSnapshot snapshot) {
        LOGGER.info(
                "llm_gateway_timing requestId={} routeId={} method={} path={} model={} tenant={} "
                        + "status={} statusClass={} streamMode={} outcome={} signal={} "
                        + "ttftMs={} totalMs={} responseBytes={} errorType={}",
                snapshot.requestId(),
                snapshot.routeId(),
                snapshot.method(),
                snapshot.path(),
                snapshot.model(),
                snapshot.tenant(),
                snapshot.status(),
                snapshot.statusClass(),
                snapshot.streamMode(),
                snapshot.outcome(),
                snapshot.signalType(),
                snapshot.ttftMillis(),
                snapshot.totalMillis(),
                snapshot.responseBytes(),
                snapshot.errorType()
        );
    }
}
