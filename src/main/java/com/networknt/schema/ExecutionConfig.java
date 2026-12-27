/*
 * Copyright (c) 2023 the original author or authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.networknt.schema;

import java.util.Locale;
import java.util.Objects;
import java.util.function.Predicate;

/**
 * Configuration per execution.
 */
public class ExecutionConfig {
    private static class Holder {
        private static final ExecutionConfig INSTANCE = ExecutionConfig.builder().build();
    }

    public static ExecutionConfig getInstance() {
        return Holder.INSTANCE;
    }

    /**
     * The locale to use for formatting messages.
     */
    private final Locale locale;

    /**
     * Determines if annotation collection is enabled.
     * <p>
     * This does not affect annotation collection required for evaluating keywords
     * such as unevaluatedItems or unevaluatedProperties and only affects reporting.
     */
    private final boolean annotationCollectionEnabled;

    /**
     * If annotation collection is enabled, determine which annotations to collect.
     * <p>
     * This does not affect annotation collection required for evaluating keywords
     * such as unevaluatedItems or unevaluatedProperties and only affects reporting.
     */
    private final Predicate<String> annotationCollectionFilter;

    /**
     * Since Draft 2019-09 format assertions are not enabled by default.
     */
    private final Boolean formatAssertionsEnabled;

    /**
     * Determine if the validation execution can fail fast.
     */
    private final boolean failFast;

    /**
     * When set to true assumes that schema is used to validate incoming data from
     * an API.
     */
    private final Boolean readOnly;

    /**
     * When set to true assumes that schema is used to validate outgoing data from
     * an API.
     */
    private final Boolean writeOnly;

    private final long maxEvaluationSteps;
    private final int maxEvaluationDepth;
    private final long maxRegexSteps;
    private final int maxErrors;

    /**
     * Legacy constructor with unlimited evaluation. Subclass builders that support
     * limits must use the builder constructor or the overload accepting
     * all four limits. Older overloads leave omitted limits unlimited.
     *
     * @param locale the locale
     * @param annotationCollectionEnabled whether to report annotations
     * @param annotationCollectionFilter which annotations to report
     * @param formatAssertionsEnabled whether to assert formats
     * @param failFast whether to fail fast
     * @param readOnly the read-only policy
     * @param writeOnly the write-only policy
     */
    protected ExecutionConfig(Locale locale, boolean annotationCollectionEnabled,
            Predicate<String> annotationCollectionFilter, Boolean formatAssertionsEnabled, boolean failFast,
            Boolean readOnly, Boolean writeOnly) {
        this(locale, annotationCollectionEnabled, annotationCollectionFilter, formatAssertionsEnabled, failFast,
                readOnly, writeOnly, 0, 0, 0);
    }

    /**
     * Creates configuration from all inherited builder options, including limits.
     * Subclass builders overriding {@code build()} can pass themselves to this
     * constructor rather than manually forwarding individual properties.
     *
     * @param builder the builder to snapshot
     */
    protected ExecutionConfig(BuilderSupport<?> builder) {
        this(builder.locale == null ? Locale.getDefault() : builder.locale, builder.annotationCollectionEnabled,
                Objects.requireNonNull(builder.annotationCollectionFilter, "annotationCollectionFilter must not be null"),
                builder.formatAssertionsEnabled, builder.failFast, builder.readOnly, builder.writeOnly,
                builder.maxEvaluationSteps, builder.maxEvaluationDepth, builder.maxRegexSteps, builder.maxErrors);
    }

    protected ExecutionConfig(Locale locale, boolean annotationCollectionEnabled,
            Predicate<String> annotationCollectionFilter, Boolean formatAssertionsEnabled, boolean failFast,
            Boolean readOnly, Boolean writeOnly, long maxEvaluationSteps, int maxEvaluationDepth) {
        this(locale, annotationCollectionEnabled, annotationCollectionFilter, formatAssertionsEnabled, failFast,
                readOnly, writeOnly, maxEvaluationSteps, maxEvaluationDepth, 0);
    }

    protected ExecutionConfig(Locale locale, boolean annotationCollectionEnabled,
            Predicate<String> annotationCollectionFilter, Boolean formatAssertionsEnabled, boolean failFast,
            Boolean readOnly, Boolean writeOnly, long maxEvaluationSteps, int maxEvaluationDepth,
            long maxRegexSteps) {
        this(locale, annotationCollectionEnabled, annotationCollectionFilter, formatAssertionsEnabled, failFast,
                readOnly, writeOnly, maxEvaluationSteps, maxEvaluationDepth, maxRegexSteps, 0);
    }

    protected ExecutionConfig(Locale locale, boolean annotationCollectionEnabled,
            Predicate<String> annotationCollectionFilter, Boolean formatAssertionsEnabled, boolean failFast,
            Boolean readOnly, Boolean writeOnly, long maxEvaluationSteps, int maxEvaluationDepth,
            long maxRegexSteps, int maxErrors) {
        super();
        if (maxEvaluationSteps < 0 || maxEvaluationDepth < 0 || maxRegexSteps < 0 || maxErrors < 0) {
            throw new IllegalArgumentException("Evaluation limits must not be negative");
        }
        this.locale = locale;
        this.annotationCollectionEnabled = annotationCollectionEnabled;
        this.annotationCollectionFilter = annotationCollectionFilter;
        this.formatAssertionsEnabled = formatAssertionsEnabled;
        this.failFast = failFast;
        this.readOnly = readOnly;
        this.writeOnly = writeOnly;
        this.maxEvaluationSteps = maxEvaluationSteps;
        this.maxEvaluationDepth = maxEvaluationDepth;
        this.maxRegexSteps = maxRegexSteps;
        this.maxErrors = maxErrors;
    }

    /** @return maximum reported errors per execution, or zero for unlimited */
    public int getMaxErrors() {
        return maxErrors;
    }

    /** @return maximum admitted schema-entry and keyword-dispatch steps; zero means unlimited */
    public long getMaxEvaluationSteps() {
        return maxEvaluationSteps;
    }

    /** @return maximum active schema evaluation frames, including the root; zero means unlimited */
    public int getMaxEvaluationDepth() {
        return maxEvaluationDepth;
    }

    /**
     * @return maximum regular-expression steps admitted per execution, shared
     *         across every {@code pattern} and {@code patternProperties} match;
     *         zero means unlimited. One step is one character read by the JDK
     *         regex engine. This bounds backtracking that reads input, but is
     *         not a hard bound on match time: the JDK matcher does not read a
     *         character on every step, so backtracking that only branches at
     *         the end of the input (for example many optional groups before a
     *         failing lookahead) is not charged and can still run long.
     *         Engines that do not read through a {@link CharSequence} (Joni,
     *         GraalJS) cannot be metered this way and ignore the budget.
     *         A direct keyword-validator call outside a schema execution has
     *         no execution to share, so it is limited per match rather than
     *         per call.
     */
    public long getMaxRegexSteps() {
        return maxRegexSteps;
    }

    /**
     * Gets the locale to use for formatting messages.
     * 
     * @return the locale
     */
    public Locale getLocale() {
        return locale;
    }

    /**
     * Gets the format assertion enabled flag.
     * <p>
     * This defaults to null meaning that it will follow the defaults of the
     * specification.
     * <p>
     * Since draft 2019-09 this will default to false unless enabled by using the
     * $vocabulary keyword.
     * 
     * @return the format assertions enabled flag
     */
    public Boolean getFormatAssertionsEnabled() {
        return formatAssertionsEnabled;
    }

    /**
     * Return if fast fail is enabled.
     * 
     * @return if fast fail is enabled
     */
    public boolean isFailFast() {
        return failFast;
    }

    /**
     * Return if annotation collection is enabled.
     * <p>
     * This does not affect annotation collection required for evaluating keywords
     * such as unevaluatedItems or unevaluatedProperties and only affects reporting.
     * <p>
     * The annotations to collect can be customized using the annotation collection
     * predicate.
     * 
     * @return if annotation collection is enabled
     */
    public boolean isAnnotationCollectionEnabled() {
        return annotationCollectionEnabled;
    }

    /**
     * Gets the predicate to determine if annotation collection is allowed for a
     * particular keyword. This only has an effect if annotation collection is
     * enabled.
     * <p>
     * The default value is to not collect any annotation keywords if annotation
     * collection is enabled.
     * <p>
     * This does not affect annotation collection required for evaluating keywords
     * such as unevaluatedItems or unevaluatedProperties and only affects reporting.
     * 
     * @return the predicate to determine if annotation collection is allowed for
     *         the keyword
     */
    public Predicate<String> getAnnotationCollectionFilter() {
        return annotationCollectionFilter;
    }

    /**
     * Returns the read only policy.
     * <p>
     * See {@link BuilderSupport#readOnly(Boolean)} for what the policy does.
     *
     * @return the value of read only flag or null if not set
     * @see BuilderSupport#readOnly(Boolean)
     */
    public Boolean getReadOnly() {
        return this.readOnly;
    }

    /**
     * Returns the write only policy.
     * <p>
     * See {@link BuilderSupport#writeOnly(Boolean)} for what the policy does.
     *
     * @return the value of the write only flag or null if not set
     * @see BuilderSupport#writeOnly(Boolean)
     */
    public Boolean getWriteOnly() {
        return this.writeOnly;
    }

    public static Builder builder() {
        return new Builder();
    }

    public static Builder builder(ExecutionConfig config) {
        Builder copy = new Builder();
        copy.locale = config.locale;
        copy.annotationCollectionEnabled = config.annotationCollectionEnabled;
        copy.annotationCollectionFilter = config.annotationCollectionFilter;
        copy.formatAssertionsEnabled = config.formatAssertionsEnabled;
        copy.failFast = config.failFast;
        copy.readOnly = config.readOnly;
        copy.writeOnly = config.writeOnly;
        copy.maxEvaluationSteps = config.maxEvaluationSteps;
        copy.maxEvaluationDepth = config.maxEvaluationDepth;
        copy.maxRegexSteps = config.maxRegexSteps;
        copy.maxErrors = config.maxErrors;
        return copy;
    }

    /**
     * Builder for {@link ExecutionConfig}.
     */
    public static class Builder extends BuilderSupport<Builder> {

        @Override
        protected Builder self() {
            return this;
        }
    }

    /**
     * Builder for {@link ExecutionConfig}.
     * <p>
     * The {@code readOnly} and {@code writeOnly} policies apply to the keyword in
     * Draft 7 and later, including the OpenAPI 3.0 and 3.1 dialects. When a policy is
     * true, the keyword reports an error unless its value is the boolean false. A
     * property whose keyword the policy asserts for (any value but the boolean false)
     * is also exempt from required, whether or not the dialect defines the keyword,
     * and the active dialect also determines which restrictions apply through
     * {@code $ref} and {@code allOf}.
     */
    public static abstract class BuilderSupport<T> {
        protected Locale locale = Locale.ROOT;
        protected boolean annotationCollectionEnabled = false;
        protected Predicate<String> annotationCollectionFilter = keyword -> false;
        protected Boolean formatAssertionsEnabled = null;
        protected boolean failFast = false;
        protected Boolean readOnly = null;
        protected Boolean writeOnly = null;
        protected long maxEvaluationSteps = 0;
        protected int maxEvaluationDepth = 0;
        protected long maxRegexSteps = 0;
        protected int maxErrors = 0;

        protected abstract T self();

        /**
         * Sets the locale to use for formatting messages.
         * 
         * @param locale the locale
         * @return the builder
         */
        public T locale(Locale locale) {
            this.locale = locale;
            return self();
        }

        /**
         * Sets whether the annotation collection is enabled.
         * <p>
         * This does not affect annotation collection required for evaluating keywords
         * such as unevaluatedItems or unevaluatedProperties and only affects reporting.
         * <p>
         * The annotations to collect can be customized using the annotation collection
         * predicate.
         * 
         * @param annotationCollectionEnabled true to enable annotation collection
         * @return the builder
         */
        public T annotationCollectionEnabled(boolean annotationCollectionEnabled) {
            this.annotationCollectionEnabled = annotationCollectionEnabled;
            return self();
        }

        /**
         * Predicate to determine if annotation collection is allowed for a particular
         * keyword. This only has an effect if annotation collection is enabled.
         * <p>
         * The default value is to not collect any annotation keywords if annotation
         * collection is enabled.
         * <p>
         * This does not affect annotation collection required for evaluating keywords
         * such as unevaluatedItems or unevaluatedProperties and only affects reporting.
         *
         * @param annotationCollectionFilter the predicate accepting the keyword
         * @return the builder
         */
        public T annotationCollectionFilter(Predicate<String> annotationCollectionFilter) {
            this.annotationCollectionFilter = annotationCollectionFilter;
            return self();
        }

        /**
         * Sets the format assertion enabled flag.
         * 
         * @param formatAssertionsEnabled the format assertions enabled flag
         * @return the builder
         */
        public T formatAssertionsEnabled(Boolean formatAssertionsEnabled) {
            this.formatAssertionsEnabled = formatAssertionsEnabled;
            return self();
        }

        /**
         * Sets whether fast fail is enabled.
         * 
         * @param failFast true to fast fail
         * @return the builder
         */
        public T failFast(boolean failFast) {
            this.failFast = failFast;
            return self();
        }

        /**
         * Sets the read only policy. See {@link BuilderSupport} for what the policy does.
         *
         * @param readOnly the read only policy, null clears it so that the getter returns
         *                 null
         * @return the builder
         */
        public T readOnly(Boolean readOnly) {
            this.readOnly = readOnly;
            return self();
        }

        /**
         * Sets the write only policy. See {@link BuilderSupport} for what the policy does.
         *
         * @param writeOnly the write only policy, null clears it so that the getter
         *                  returns null
         * @return the builder
         */
        public T writeOnly(Boolean writeOnly) {
            this.writeOnly = writeOnly;
            return self();
        }

        /**
         * Sets the maximum admitted schema-entry and keyword-dispatch steps per execution.
         * This does not interrupt work within a keyword. Zero (the default) means unlimited.
         *
         * @param maxEvaluationSteps nonnegative step capacity
         * @return the builder
         */
        public T maxEvaluationSteps(long maxEvaluationSteps) {
            this.maxEvaluationSteps = maxEvaluationSteps;
            return self();
        }

        /**
         * Sets the maximum simultaneously active schema frames, including the root.
         * This includes references and schema wrappers, rather than just JSON nesting.
         * Zero (the default) means unlimited.
         *
         * @param maxEvaluationDepth nonnegative depth capacity
         * @return the builder
         */
        public T maxEvaluationDepth(int maxEvaluationDepth) {
            this.maxEvaluationDepth = maxEvaluationDepth;
            return self();
        }

        /**
         * Limits reported errors. The first error beyond the limit aborts evaluation
         * with {@link ValidationLimitExceededException}. Discarded branch diagnostics
         * do not count. Zero (the default) means unlimited.
         *
         * @param maxErrors nonnegative error capacity
         * @return the builder
         */
        public T maxErrors(int maxErrors) {
            this.maxErrors = maxErrors;
            return self();
        }

        /**
         * Sets the maximum regular-expression steps admitted per execution,
         * shared across every {@code pattern} and {@code patternProperties}
         * match, so many medium-sized patterns cannot add up to unbounded
         * backtracking work. One step is one character read by the JDK regex
         * engine; this is not a hard bound on match time, because matcher
         * steps that branch without reading input are not charged (see
         * {@link #getMaxRegexSteps()}). Exhausting the budget aborts the
         * execution with a
         * {@link ValidationLimitExceededException} of kind
         * {@code REGEX_STEPS}; it is never treated as a match or a non-match.
         * Zero (the default) means unlimited. Engines that do not read
         * through a {@link CharSequence} (Joni, GraalJS) ignore the budget.
         *
         * @param maxRegexSteps nonnegative step capacity
         * @return the builder
         */
        public T maxRegexSteps(long maxRegexSteps) {
            this.maxRegexSteps = maxRegexSteps;
            return self();
        }

        /**
         * Builds the {@link ExecutionConfig}.
         * 
         * @return the execution configuration
         */
        public ExecutionConfig build() {
            return new ExecutionConfig(this);
        }
    }
}
