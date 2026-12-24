package com.networknt.schema.regex;

import com.networknt.schema.SchemaContext;

/**
 * Regular expression.
 */
@FunctionalInterface
public interface RegularExpression {
    boolean matches(String value);

    /**
     * Matches with a step budget bounding the work of this match. The default
     * implementation ignores the budget; engines that read the input through
     * a {@link CharSequence} override it to charge each character read
     * against the budget, which throws once the budget is exhausted.
     *
     * @param value the value to match
     * @param budget the shared step budget, or null for unlimited
     * @return true if the value matches
     */
    default boolean matches(String value, RegexStepBudget budget) {
        return matches(value);
    }

    static RegularExpression compile(String regex, SchemaContext schemaContext) {
        if (null == regex) return s -> true;
        return schemaContext.getSchemaRegistryConfig().getRegularExpressionFactory().getRegularExpression(regex,
                schemaContext);
    }

}
