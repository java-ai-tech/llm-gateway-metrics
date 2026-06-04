package com.glmapper.llm.metrics;

import java.util.List;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.atomic.LongAdder;
import org.reactivestreams.Publisher;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.cloud.gateway.route.Route;
import org.springframework.cloud.gateway.support.ServerWebExchangeUtils;
import org.springframework.core.Ordered;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.server.PathContainer;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.http.server.reactive.ServerHttpResponseDecorator;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.util.pattern.PathPattern;
import org.springframework.web.util.pattern.PathPatternParser;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.core.publisher.SignalType;

/**
 * @Classname LlmTimingGlobalFilter
 * @Description TODO
 * @Date 6/4/26 11:11 AM
 * @Created by glmapper
 */
@Component
public class LlmTimingGlobalFilter implements GlobalFilter, Ordered {

    private static final String UNKNOWN = "unknown";

    private final LlmGatewayTimingProperties properties;

    private final List<LlmTimingRecorder> recorders;

    private final List<PathPattern> pathPatterns;

    public LlmTimingGlobalFilter(
            LlmGatewayTimingProperties properties,
            List<LlmTimingRecorder> recorders
    ) {
        this.properties = Objects.requireNonNull(properties, "properties must not be null");
        this.recorders = recorders == null ? List.of() : List.copyOf(recorders);
        this.pathPatterns = compilePathPatterns(properties.getPathPatterns());
    }

    @Override
    public int getOrder() {
        return properties.getOrder();
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        if (!properties.isEnabled() || !isLlmApi(exchange)) {
            return chain.filter(exchange);
        }

        TimingState timingState = new TimingState(exchange);
        ServerHttpResponse originalResponse = exchange.getResponse();

        ServerHttpResponseDecorator decoratedResponse = new ServerHttpResponseDecorator(originalResponse) {

            @Override
            public Mono<Void> writeWith(Publisher<? extends DataBuffer> body) {
                if (body == null) {
                    return super.writeWith(Flux.empty())
                            .doOnError(timingState::markError)
                            .doFinally(timingState::complete);
                }

                Flux<? extends DataBuffer> wrappedBody = Flux.from(body)
                        .doOnNext(timingState::observeDataBuffer)
                        .doOnError(timingState::markError);

                return super.writeWith(wrappedBody)
                        .doOnError(timingState::markError)
                        .doFinally(timingState::complete);
            }

            @Override
            public Mono<Void> writeAndFlushWith(
                    Publisher<? extends Publisher<? extends DataBuffer>> body
            ) {
                if (body == null) {
                    return super.writeAndFlushWith(Flux.empty())
                            .doOnError(timingState::markError)
                            .doFinally(timingState::complete);
                }

                Publisher<? extends Publisher<? extends DataBuffer>> wrappedBody = Flux.from(body)
                        .map(inner -> Flux.from(inner)
                                .doOnNext(timingState::observeDataBuffer)
                                .doOnError(timingState::markError));

                return super.writeAndFlushWith(wrappedBody)
                        .doOnError(timingState::markError)
                        .doFinally(timingState::complete);
            }

            @Override
            public Mono<Void> setComplete() {
                return super.setComplete()
                        .doOnError(timingState::markError)
                        .doFinally(timingState::complete);
            }
        };

        ServerWebExchange decoratedExchange = exchange.mutate()
                .response(decoratedResponse)
                .build();

        return chain.filter(decoratedExchange)
                .doOnError(timingState::markError)
                .doFinally(timingState::complete);
    }

    private boolean isLlmApi(ServerWebExchange exchange) {
        Route route = exchange.getAttribute(ServerWebExchangeUtils.GATEWAY_ROUTE_ATTR);

        if (route != null && route.getId() != null) {
            String routeId = route.getId();

            if (properties.getRouteIds().contains(routeId)) {
                return true;
            }

            for (String prefix : properties.getRouteIdPrefixes()) {
                if (prefix != null && !prefix.isBlank() && routeId.startsWith(prefix)) {
                    return true;
                }
            }
        }

        PathContainer path = exchange.getRequest().getPath().pathWithinApplication();
        for (PathPattern pathPattern : pathPatterns) {
            if (pathPattern.matches(path)) {
                return true;
            }
        }

        return false;
    }

    private List<PathPattern> compilePathPatterns(List<String> patterns) {
        PathPatternParser parser = new PathPatternParser();

        return patterns == null
                ? List.of()
                : patterns.stream()
                .filter(pattern -> pattern != null && !pattern.isBlank())
                .map(parser::parse)
                .toList();
    }

    private final class TimingState {

        private final ServerWebExchange exchange;

        private final long startNanos;

        private final long startEpochMillis;

        private final AtomicLong firstOutputNanos = new AtomicLong(-1L);

        private final LongAdder responseBytes = new LongAdder();

        private final AtomicBoolean completed = new AtomicBoolean(false);

        private final AtomicReference<Throwable> errorRef = new AtomicReference<>();

        private TimingState(ServerWebExchange exchange) {
            this.exchange = exchange;
            this.startNanos = System.nanoTime();
            this.startEpochMillis = System.currentTimeMillis();
        }

        private void observeDataBuffer(DataBuffer dataBuffer) {
            if (dataBuffer == null) {
                return;
            }

            int readableBytes = dataBuffer.readableByteCount();
            if (readableBytes <= 0) {
                return;
            }

            responseBytes.add(readableBytes);

            long now = System.nanoTime();
            if (firstOutputNanos.compareAndSet(-1L, now)) {
                recordFirstOutputSafely(now);
            }
        }

        private void markError(Throwable throwable) {
            if (throwable != null) {
                errorRef.compareAndSet(null, throwable);
            }
        }

        private void complete(SignalType signalType) {
            if (!completed.compareAndSet(false, true)) {
                return;
            }

            long now = System.nanoTime();
            LlmTimingSnapshot snapshot = buildSnapshot(now, signalType);

            for (LlmTimingRecorder recorder : recorders) {
                try {
                    recorder.recordCompleted(snapshot);
                } catch (Exception ignored) {
                    // 统计逻辑不能影响真实业务响应。
                }
            }
        }

        private void recordFirstOutputSafely(long firstOutputAtNanos) {
            LlmTimingSnapshot snapshot = buildFirstOutputSnapshot(firstOutputAtNanos);

            for (LlmTimingRecorder recorder : recorders) {
                try {
                    recorder.recordFirstOutput(snapshot);
                } catch (Exception ignored) {
                    // 统计逻辑不能影响真实业务响应。
                }
            }
        }

        private LlmTimingSnapshot buildFirstOutputSnapshot(long firstOutputAtNanos) {
            return new LlmTimingSnapshot(
                    requestId(),
                    routeId(),
                    method(),
                    path(),
                    model(),
                    tenant(),
                    status(),
                    statusClass(status()),
                    streamMode(),
                    startEpochMillis,
                    firstOutputAtNanos - startNanos,
                    null,
                    responseBytes.sum(),
                    null,
                    "first_output",
                    null
            );
        }

        private LlmTimingSnapshot buildSnapshot(long endNanos, SignalType signalType) {
            long first = firstOutputNanos.get();
            Long ttftNanos = first < 0 ? null : first - startNanos;
            long totalNanos = endNanos - startNanos;

            Integer status = status();
            Throwable error = errorRef.get();

            return new LlmTimingSnapshot(
                    requestId(),
                    routeId(),
                    method(),
                    path(),
                    model(),
                    tenant(),
                    status,
                    statusClass(status),
                    streamMode(),
                    startEpochMillis,
                    ttftNanos,
                    totalNanos,
                    responseBytes.sum(),
                    signalType == null ? UNKNOWN : signalType.name(),
                    outcome(signalType, status, error),
                    error == null ? null : error.getClass().getName()
            );
        }

        private String requestId() {
            String configuredHeader = properties.getHeaderNames().getRequestId();
            String value = header(configuredHeader);
            return isBlank(value) ? exchange.getRequest().getId() : value;
        }

        private String routeId() {
            Route route = exchange.getAttribute(ServerWebExchangeUtils.GATEWAY_ROUTE_ATTR);
            return route == null || isBlank(route.getId()) ? UNKNOWN : route.getId();
        }

        private String method() {
            return exchange.getRequest().getMethod() == null
                    ? UNKNOWN
                    : exchange.getRequest().getMethod().name();
        }

        private String path() {
            return exchange.getRequest().getPath().pathWithinApplication().value();
        }

        private String model() {
            return valueOrUnknown(header(properties.getHeaderNames().getModel()));
        }

        private String tenant() {
            return valueOrUnknown(header(properties.getHeaderNames().getTenant()));
        }

        private String header(String name) {
            if (isBlank(name)) {
                return null;
            }
            return exchange.getRequest().getHeaders().getFirst(name);
        }

        private Integer status() {
            HttpStatusCode statusCode = exchange.getResponse().getStatusCode();
            return statusCode == null ? null : statusCode.value();
        }

        private String streamMode() {
            HttpHeaders headers = exchange.getResponse().getHeaders();
            MediaType contentType = headers.getContentType();

            if (contentType == null) {
                return UNKNOWN;
            }

            if (MediaType.TEXT_EVENT_STREAM.isCompatibleWith(contentType)) {
                return "stream";
            }

            String subtype = contentType.getSubtype();
            if (subtype != null && subtype.toLowerCase().contains("stream")) {
                return "stream";
            }

            if (MediaType.APPLICATION_JSON.isCompatibleWith(contentType)) {
                return "non_stream";
            }

            return UNKNOWN;
        }

        private String statusClass(Integer status) {
            if (status == null) {
                return "none";
            }
            return (status / 100) + "xx";
        }

        private String outcome(SignalType signalType, Integer status, Throwable error) {
            if (signalType == SignalType.CANCEL) {
                return "cancelled";
            }

            if (signalType == SignalType.ON_ERROR || error != null) {
                return "error";
            }

            if (status == null) {
                return UNKNOWN;
            }

            if (status >= 500) {
                return "server_error";
            }

            if (status >= 400) {
                return "client_error";
            }

            return "success";
        }

        private String valueOrUnknown(String value) {
            return isBlank(value) ? UNKNOWN : value.trim();
        }

        private boolean isBlank(String value) {
            return value == null || value.trim().isEmpty();
        }
    }
}
