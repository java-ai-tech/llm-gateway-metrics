package com.glmapper.llm.metrics;

/**
 * @Classname LlmGatewayTimingProperties
 * @Description TODO
 * @Date 6/4/26 11:08 AM
 * @Created by glmapper
 */
import java.util.ArrayList;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.cloud.gateway.filter.NettyWriteResponseFilter;

@ConfigurationProperties(prefix = "llm.gateway.timing")
public class LlmGatewayTimingProperties {

    private boolean enabled = true;

    /**
     * 必须早于 NettyWriteResponseFilter，确保响应写回前完成 ResponseDecorator 包装。
     */
    private int order = NettyWriteResponseFilter.WRITE_RESPONSE_FILTER_ORDER - 1;

    /**
     * 命中的 routeId。
     */
    private List<String> routeIds = new ArrayList<>();

    /**
     * 命中的 routeId 前缀。
     */
    private List<String> routeIdPrefixes = new ArrayList<>(List.of("llm"));

    /**
     * 命中的接口路径。
     */
    private List<String> pathPatterns = new ArrayList<>(List.of(
            "/v1/chat/completions",
            "/v1/completions",
            "/v1/responses",
            "/**/v1/chat/completions",
            "/**/v1/completions",
            "/**/v1/responses"
    ));

    private HeaderNames headerNames = new HeaderNames();

    private Metrics metrics = new Metrics();

    private Logging logging = new Logging();

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public int getOrder() {
        return order;
    }

    public void setOrder(int order) {
        this.order = order;
    }

    public List<String> getRouteIds() {
        return routeIds;
    }

    public void setRouteIds(List<String> routeIds) {
        this.routeIds = routeIds == null ? new ArrayList<>() : routeIds;
    }

    public List<String> getRouteIdPrefixes() {
        return routeIdPrefixes;
    }

    public void setRouteIdPrefixes(List<String> routeIdPrefixes) {
        this.routeIdPrefixes = routeIdPrefixes == null ? new ArrayList<>() : routeIdPrefixes;
    }

    public List<String> getPathPatterns() {
        return pathPatterns;
    }

    public void setPathPatterns(List<String> pathPatterns) {
        this.pathPatterns = pathPatterns == null ? new ArrayList<>() : pathPatterns;
    }

    public HeaderNames getHeaderNames() {
        return headerNames;
    }

    public void setHeaderNames(HeaderNames headerNames) {
        this.headerNames = headerNames == null ? new HeaderNames() : headerNames;
    }

    public Metrics getMetrics() {
        return metrics;
    }

    public void setMetrics(Metrics metrics) {
        this.metrics = metrics == null ? new Metrics() : metrics;
    }

    public Logging getLogging() {
        return logging;
    }

    public void setLogging(Logging logging) {
        this.logging = logging == null ? new Logging() : logging;
    }

    public static class HeaderNames {

        private String requestId = "X-Request-Id";

        private String model = "X-LLM-Model";

        private String tenant = "X-Tenant-Id";

        public String getRequestId() {
            return requestId;
        }

        public void setRequestId(String requestId) {
            this.requestId = requestId;
        }

        public String getModel() {
            return model;
        }

        public void setModel(String model) {
            this.model = model;
        }

        public String getTenant() {
            return tenant;
        }

        public void setTenant(String tenant) {
            this.tenant = tenant;
        }
    }

    public static class Metrics {

        private boolean enabled = true;

        private String meterPrefix = "llm.gateway";

        /**
         * model 通常是低基数字段，可以作为指标标签。
         */
        private boolean includeModelTag = true;

        /**
         * tenant 可能是高基数字段，默认不作为指标标签，只进入日志。
         */
        private boolean includeTenantTag = false;

        public boolean isEnabled() {
            return enabled;
        }

        public void setEnabled(boolean enabled) {
            this.enabled = enabled;
        }

        public String getMeterPrefix() {
            return meterPrefix;
        }

        public void setMeterPrefix(String meterPrefix) {
            this.meterPrefix = meterPrefix;
        }

        public boolean isIncludeModelTag() {
            return includeModelTag;
        }

        public void setIncludeModelTag(boolean includeModelTag) {
            this.includeModelTag = includeModelTag;
        }

        public boolean isIncludeTenantTag() {
            return includeTenantTag;
        }

        public void setIncludeTenantTag(boolean includeTenantTag) {
            this.includeTenantTag = includeTenantTag;
        }
    }

    public static class Logging {

        private boolean enabled = true;

        public boolean isEnabled() {
            return enabled;
        }

        public void setEnabled(boolean enabled) {
            this.enabled = enabled;
        }
    }
}
