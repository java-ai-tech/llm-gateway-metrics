package com.glmapper.llm.metrics;

/**
 * @Classname LlmGatewayTimingConfiguration
 * @Description TODO
 * @Date 6/4/26 11:10 AM
 * @Created by glmapper
 */
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(LlmGatewayTimingProperties.class)
public class LlmGatewayTimingConfiguration {
}
