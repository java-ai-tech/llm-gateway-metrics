package com.glmapper.llm.metrics;

/**
 * @Classname LlmTimingSnapshot
 * @Description TODO
 * @Date 6/4/26 11:11 AM
 * @Created by glmapper
 */
public record LlmTimingSnapshot(
        String requestId,
        String routeId,
        String method,
        String path,
        String model,
        String tenant,
        Integer status,
        String statusClass,
        String streamMode,
        long startEpochMillis,
        Long ttftNanos,
        Long totalNanos,
        long responseBytes,
        String signalType,
        String outcome,
        String errorType
) {

    public Long ttftMillis() {
        return ttftNanos == null ? null : ttftNanos / 1_000_000;
    }

    public Long totalMillis() {
        return totalNanos == null ? null : totalNanos / 1_000_000;
    }
}
