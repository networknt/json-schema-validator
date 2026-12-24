package com.networknt.schema.regex;

/**
 * A budget of regular-expression steps shared across one validation
 * execution. One step is one character read by the regex engine. That
 * bounds backtracking which reads input, but it is not a hard bound on
 * match time: engine steps that branch without reading (for example at
 * the end of the input) are not charged.
 */
@FunctionalInterface
public interface RegexStepBudget {
    /**
     * Charges one step against the budget.
     *
     * @throws RuntimeException once the budget is exhausted; the match must
     *         not be reported as a pass or a failure in that case
     */
    void consume();
}
