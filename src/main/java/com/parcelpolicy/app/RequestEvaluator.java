package com.parcelpolicy.app;

import com.parcelpolicy.domain.DecisionResult;
import com.parcelpolicy.errors.ParcelPolicyException;
import com.parcelpolicy.parser.ParsedJsonObject;

/**
 * Evaluates a syntactically parsed flat JSON object through validation, risk calculation, and
 * ordered rejection rules to produce a {@link DecisionResult}.
 */
@FunctionalInterface
public interface RequestEvaluator {

    DecisionResult evaluate(long lineNumber, ParsedJsonObject parsedObject) throws ParcelPolicyException;
}
