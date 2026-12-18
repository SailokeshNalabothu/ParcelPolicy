package com.parcelpolicy.app;

import com.parcelpolicy.domain.DecisionResult;

import java.io.IOException;

/**
 * Emits one serialized output record per processed {@link DecisionResult}.
 */
@FunctionalInterface
public interface LineOutputWriter {

    void writeResult(DecisionResult result) throws IOException;
}
