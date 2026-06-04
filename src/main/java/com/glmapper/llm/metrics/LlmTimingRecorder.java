package com.glmapper.llm.metrics;

/**
 * @Classname LlmTimingRecorder
 * @Description TODO
 * @Date 6/4/26 11:11 AM
 * @Created by glmapper
 */
public interface LlmTimingRecorder {

    default void recordFirstOutput(LlmTimingSnapshot snapshot) {
    }

    default void recordCompleted(LlmTimingSnapshot snapshot) {
    }
}
