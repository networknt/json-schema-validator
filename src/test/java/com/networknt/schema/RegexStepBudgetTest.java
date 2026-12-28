/*
 * Copyright (c) 2026 the original author or authors.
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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.networknt.schema.ValidationLimitExceededException.LimitKind;
import com.networknt.schema.keyword.KeywordValidator;
import com.networknt.schema.path.NodePath;
import com.networknt.schema.path.PathType;
import com.networknt.schema.serialization.JsonMapperFactory;

import tools.jackson.databind.JsonNode;

class RegexStepBudgetTest {

    private static JsonNode node(String text) {
        return JsonMapperFactory.getInstance().readTree(text);
    }

    private static Schema schema(String text) {
        return SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12).getSchema(text);
    }

    private static ExecutionContext context(long maxRegexSteps) {
        return new ExecutionContext(ExecutionConfig.builder().maxRegexSteps(maxRegexSteps).build());
    }

    private static String quoted(String value) {
        return "\"" + value + "\"";
    }

    @Test
    void catastrophicBacktrackingAbortsInsteadOfRunningUnbounded() {
        Schema schema = schema("{\"type\":\"string\",\"pattern\":\"(a+)+$\"}");
        ExecutionContext context = context(10_000);
        // Without a budget this input keeps the JDK engine busy far beyond
        // any reasonable validation time; the budget must cut it short and
        // report an incomplete execution, never a pass or a failure.
        ValidationLimitExceededException failure = assertThrows(ValidationLimitExceededException.class,
                () -> schema.validate(context, node(quoted("a".repeat(40_000) + "!"))));
        assertEquals(LimitKind.REGEX_STEPS, failure.getLimitKind());
        assertEquals(10_000, failure.getLimit());
        assertTrue(context.isEvaluationAborted());
        assertSame(failure, context.getEvaluationAbort());
    }

    @Test
    void ordinaryPatternsStillMatchAndFailWithinBudget() {
        Schema schema = schema("{\"type\":\"string\",\"pattern\":\"^a+$\"}");
        ExecutionContext matching = context(10_000);
        schema.validate(matching, node(quoted("a".repeat(100))));
        assertTrue(matching.getErrors().isEmpty());
        assertFalse(matching.isEvaluationAborted());

        ExecutionContext failing = context(10_000);
        schema.validate(failing, node(quoted("b")));
        assertEquals(1, failing.getErrors().size());
        assertFalse(failing.isEvaluationAborted());
    }

    @Test
    void budgetIsSharedAcrossPatternsInOneExecution() {
        // Each property name match is cheap on its own; together they must
        // still exhaust one shared budget.
        Schema schema = schema("{\"type\":\"object\",\"patternProperties\":{\"^a+$\":{\"type\":\"integer\"}}}");
        StringBuilder instance = new StringBuilder("{");
        for (int i = 0; i < 200; i++) {
            if (i > 0) {
                instance.append(',');
            }
            instance.append(quoted("a".repeat(50) + i)).append(":1");
        }
        instance.append('}');
        ExecutionContext context = context(1_000);
        ValidationLimitExceededException failure = assertThrows(ValidationLimitExceededException.class,
                () -> schema.validate(context, node(instance.toString())));
        assertEquals(LimitKind.REGEX_STEPS, failure.getLimitKind());
    }

    @Test
    void unlimitedByDefaultAndNegativeRejected() {
        assertEquals(0, ExecutionConfig.builder().build().getMaxRegexSteps());
        assertThrows(IllegalArgumentException.class, () -> ExecutionConfig.builder().maxRegexSteps(-1).build());
        ExecutionConfig config = ExecutionConfig.builder().maxRegexSteps(123).build();
        assertEquals(123, ExecutionConfig.builder(config).build().getMaxRegexSteps());
    }

    @Test
    void additionalPropertiesSiblingPatternPropertiesAreMetered() {
        // The sibling patternProperties regexes consulted by
        // additionalProperties must run under the same budget, on both the
        // validate path and a walk that does not validate the schema.
        Schema schema = schema("{\"patternProperties\":{\"(a+)+$\":{}},\"additionalProperties\":false}");
        String hostile = "{" + quoted("a".repeat(40_000) + "!") + ":1}";
        ValidationLimitExceededException failure = assertThrows(ValidationLimitExceededException.class,
                () -> schema.validate(context(10_000), node(hostile)));
        assertEquals(LimitKind.REGEX_STEPS, failure.getLimitKind());

        // Both keywords now match property names during a non-validating walk.
        // Exercise each directly so one cannot exhaust the budget before the other runs.
        JsonNode input = node(hostile);
        NodePath root = new NodePath(PathType.JSON_POINTER);
        for (String keyword : new String[] { "patternProperties", "additionalProperties" }) {
            KeywordValidator validator = schema.getValidators().stream()
                    .filter(v -> keyword.equals(v.getKeyword())).findFirst().orElseThrow();
            ValidationLimitExceededException walkFailure = assertThrows(ValidationLimitExceededException.class,
                    () -> validator.walk(context(10_000), input, input, root, false));
            assertEquals(LimitKind.REGEX_STEPS, walkFailure.getLimitKind());
        }
    }

    @Test
    void patternPropertiesStackOverflowBecomesLimitAbort() throws InterruptedException {
        // A long property name overflows the regex stack well under the step
        // budget; it must surface as the limit abort, not a raw
        // StackOverflowError. Small-stack thread keeps this deterministic.
        Schema schema = schema("{\"patternProperties\":{\"^(a|b)*$\":{}}}");
        ExecutionContext context = context(1_000_000);
        String instance = "{" + quoted("a".repeat(5_000)) + ":1}";
        Throwable[] thrown = new Throwable[1];
        Thread thread = new Thread(null, () -> {
            try {
                schema.validate(context, node(instance));
            } catch (Throwable t) {
                thrown[0] = t;
            }
        }, "small-stack-pattern-properties-test", 256 * 1024);
        thread.start();
        thread.join();
        assertTrue(thrown[0] instanceof ValidationLimitExceededException,
                "expected limit abort but got " + thrown[0]);
        assertEquals(LimitKind.REGEX_STEPS, ((ValidationLimitExceededException) thrown[0]).getLimitKind());
        assertTrue(context.isEvaluationAborted());
    }

    @Test
    void directKeywordValidatorCallsDoNotLeakBudgetIntoLaterCalls() {
        // No schema entry owns a direct validator call, so each call gets its
        // own temporary budget instead of accumulating spent steps (and a
        // stale configuration snapshot) on the reused context.
        Schema schema = schema("{\"pattern\":\"^a+$\"}");
        KeywordValidator pattern = schema.getValidators().stream()
                .filter(v -> "pattern".equals(v.getKeyword())).findFirst().orElseThrow();
        ExecutionContext context = context(1_000);
        NodePath root = new NodePath(PathType.JSON_POINTER);
        JsonNode value = node(quoted("a".repeat(100)));
        for (int i = 0; i < 20; i++) {
            pattern.validate(context, value, value, root);
        }
        assertTrue(context.getErrors().isEmpty());
        assertFalse(context.isEvaluationAborted());
        // A later normal execution still sees the configured budget.
        ValidationLimitExceededException failure = assertThrows(ValidationLimitExceededException.class,
                () -> schema.validate(context, node(quoted("a".repeat(40_000) + "!"))));
        assertEquals(LimitKind.REGEX_STEPS, failure.getLimitKind());
    }

    @Test
    void patternStackOverflowIsLimitAbortWithBudgetAndSchemaExceptionWithout() throws InterruptedException {
        // Combined with #1419: an overflow gives the limit abort when a regex
        // budget is set, and the fail-closed SchemaException otherwise.
        Schema schema = schema("{\"pattern\":\"^(a|b)*$\"}");
        JsonNode value = node(quoted("a".repeat(5_000)));
        for (long budget : new long[] { 1_000_000, 0 }) {
            ExecutionContext context = context(budget);
            Throwable[] thrown = new Throwable[1];
            Thread thread = new Thread(null, () -> {
                try {
                    schema.validate(context, value);
                } catch (Throwable t) {
                    thrown[0] = t;
                }
            }, "small-stack-pattern-test", 256 * 1024);
            thread.start();
            thread.join();
            if (budget > 0) {
                assertTrue(thrown[0] instanceof ValidationLimitExceededException,
                        "expected limit abort but got " + thrown[0]);
            } else {
                assertTrue(thrown[0] instanceof SchemaException,
                        "expected SchemaException but got " + thrown[0]);
            }
        }
    }

    @Test
    void propertyNameStackOverflowIsLimitAbortWithBudgetAndSchemaExceptionWithout() throws InterruptedException {
        // additionalProperties is called directly, since patternProperties
        // matches the same names and would fail first.
        Schema schema = schema("{\"patternProperties\":{\"^(a|b)*$\":{}},\"additionalProperties\":false}");
        JsonNode value = node("{" + quoted("a".repeat(5_000)) + ":1}");
        for (String keyword : new String[] { "patternProperties", "additionalProperties" }) {
            KeywordValidator validator = schema.getValidators().stream()
                    .filter(v -> keyword.equals(v.getKeyword())).findFirst().orElseThrow();
            for (long budget : new long[] { 1_000_000, 0 }) {
                ExecutionContext context = context(budget);
                Throwable[] thrown = new Throwable[1];
                Thread thread = new Thread(null, () -> {
                    try {
                        validator.validate(context, value, value, new NodePath(PathType.JSON_POINTER));
                    } catch (Throwable t) {
                        thrown[0] = t;
                    }
                }, "small-stack-property-name-test", 256 * 1024);
                thread.start();
                thread.join();
                if (budget > 0) {
                    assertTrue(thrown[0] instanceof ValidationLimitExceededException,
                            keyword + ": expected limit abort but got " + thrown[0]);
                } else {
                    assertTrue(thrown[0] instanceof SchemaException,
                            keyword + ": expected SchemaException but got " + thrown[0]);
                    assertTrue(thrown[0].getMessage().contains("'^(a|b)*$'"), thrown[0].getMessage());
                }
            }
        }
    }

    @Test
    void stackOverflowFromAddErrorIsNotConverted() {
        // Only an overflow from the regex match itself is converted (limit
        // abort with a budget, SchemaException without). An overflow raised
        // while recording the error is a different failure and must surface
        // unchanged, with or without a regex budget.
        Schema schema = schema("{\"pattern\":\"^a+$\"}");
        for (long budget : new long[] { 1_000_000, 0 }) {
            StackOverflowError overflow = new StackOverflowError("addError overflow");
            ExecutionContext context = new ExecutionContext(
                    ExecutionConfig.builder().maxRegexSteps(budget).build()) {
                @Override
                public void addError(Error error) {
                    throw overflow;
                }
            };
            StackOverflowError thrown = assertThrows(StackOverflowError.class,
                    () -> schema.validate(context, node(quoted("b"))));
            assertSame(overflow, thrown);
            assertFalse(context.isEvaluationAborted());
        }
    }
}
