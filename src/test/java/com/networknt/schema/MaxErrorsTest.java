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
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import com.networknt.schema.ValidationLimitExceededException.LimitKind;
import com.networknt.schema.path.NodePath;
import com.networknt.schema.path.PathType;
import com.networknt.schema.serialization.JsonMapperFactory;
import com.networknt.schema.walk.KeywordWalkHandler;
import com.networknt.schema.walk.WalkEvent;
import com.networknt.schema.walk.WalkFlow;
import com.networknt.schema.walk.WalkListener;

import com.fasterxml.jackson.databind.JsonNode;

class MaxErrorsTest {
    private static JsonNode node(String text) {
        try {
            return JsonMapperFactory.getInstance().readTree(text);
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }

    private static Schema schema(String text) {
        return SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12).getSchema(text);
    }

    private static ExecutionContext context(int maxErrors) {
        return new ExecutionContext(ExecutionConfig.builder().maxErrors(maxErrors).build());
    }

    @Test
    void collectingMoreThanMaxErrorsAborts() {
        Schema schema = schema("{\"properties\":{\"x\":{\"items\":{\"type\":\"string\"}}}}");
        ExecutionContext context = context(3);
        ValidationLimitExceededException exception = assertThrows(ValidationLimitExceededException.class,
                () -> schema.validate(context, node("{\"x\":[1,1,1,1,1]}")));
        assertEquals(LimitKind.ERRORS, exception.getLimitKind());
        assertEquals(3, exception.getLimit());
        assertTrue(context.isEvaluationAborted());
        assertThrows(ValidationLimitExceededException.class, context::getErrors);
    }

    @Test
    void exactlyMaxErrorsCompletes() {
        Schema schema = schema("{\"properties\":{\"x\":{\"items\":{\"type\":\"string\"}}}}");
        ExecutionContext context = context(3);
        schema.validate(context, node("{\"x\":[1,1,1]}"));
        List<Error> errors = context.getErrors();
        assertEquals(3, errors.size());
    }

    @Test
    void unlimitedByDefault() {
        Schema schema = schema("{\"items\":{\"type\":\"string\"}}");
        assertEquals(5, schema.validate(node("[1,1,1,1,1]")).size());
        assertEquals(0, ExecutionConfig.builder().build().getMaxErrors());
    }

    @Test
    void negativeMaxErrorsRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> ExecutionConfig.builder().maxErrors(-1).build());
    }

    @Test
    void builderCopyPreservesMaxErrors() {
        ExecutionConfig copy = ExecutionConfig.builder(ExecutionConfig.builder().maxErrors(7).maxEvaluationSteps(42).build()).build();
        assertEquals(7, copy.getMaxErrors());
        assertEquals(42, copy.getMaxEvaluationSteps());
    }

    @Test
    void anyOfBranchErrorsMergedBeyondCapAbort() {
        // Each branch stays within the cap, but the merged outer list exceeds it.
        Schema schema = schema("{\"anyOf\":[{\"items\":{\"type\":\"string\"}},"
                + "{\"items\":{\"type\":\"boolean\"}}]}");
        ValidationLimitExceededException exception = assertThrows(ValidationLimitExceededException.class,
                () -> schema.validate(context(3), node("[1,1]")));
        assertEquals(LimitKind.ERRORS, exception.getLimitKind());
    }

    @ParameterizedTest
    @ValueSource(strings = {"anyOf", "oneOf"})
    void lateMatchDiscardsMoreErrorsThanTheLimit(String keyword) {
        Schema schema = schema("{\"" + keyword + "\":[{\"const\":1},{\"const\":2},{\"const\":3},{\"const\":4},{\"const\":5}]}");
        ExecutionContext context = context(3);
        schema.validate(context, node("5"));
        assertTrue(context.getErrors().isEmpty());
        assertFalse(schema.validate(context(3), "9", InputFormat.JSON, OutputFormat.BOOLEAN));
    }

    @ParameterizedTest
    @ValueSource(strings = {"anyOf", "oneOf"})
    void discardedErrorsDoNotConsumeRemainingCapacity(String keyword) {
        Schema schema = schema("{\"allOf\":[{\"type\":\"string\"},{\"" + keyword + "\":[{\"type\":\"boolean\"},{\"type\":\"integer\"}]}]}");
        ExecutionContext context = context(1);
        schema.validate(context, node("1"));
        assertEquals(1, context.getErrors().size());
    }

    @Test
    void largeTemporaryListsKeepOnlyThePrefixAndOverflowDiagnostic() {
        ExecutionContext context = new ExecutionContext(ExecutionConfig.builder().maxErrors(2).build()) {
            @Override
            public void addError(Error error) {
                super.addError(error);
                assertTrue(getErrors().size() <= 3);
            }
        };
        Schema schema = schema("{\"anyOf\":[{\"items\":{\"type\":\"string\"}},{\"items\":{\"type\":\"integer\"}}]}");
        schema.validate(context, node("[1,1,1,1,1]"));
        assertTrue(context.getErrors().isEmpty());
    }

    @Test
    void discardedConditionErrorsDoNotAbort() {
        ExecutionContext context = context(1);
        schema("{\"not\":{\"items\":{\"type\":\"string\"}}}").validate(context, node("[1,1,1,1]"));
        schema("{\"if\":{\"items\":{\"type\":\"string\"}},\"then\":false}").validate(context, node("[1,1,1,1]"));
        schema("{\"contains\":{\"items\":{\"type\":\"string\"}}}").validate(context, node("[[1,1,1,1],[\"a\"]]"));
        assertTrue(context.getErrors().isEmpty());
    }

    @Test
    void unevaluatedPropertiesHonorsFailFast() {
        Schema schema = schema("{\"unevaluatedProperties\":false}");
        assertFalse(schema.validate(context(1), "{\"a\":1,\"b\":2}", InputFormat.JSON, OutputFormat.BOOLEAN));
    }

    @Test
    void retainedErrorsCountWhenReusingAContext() {
        ExecutionContext context = context(0);
        schema("{\"items\":{\"type\":\"string\"}}").validate(context, node("[1,1,1,1,1]"));
        Error excess = context.getErrors().get(3);
        context.executionConfig(config -> config.maxErrors(3));
        Schema schema = schema("{\"oneOf\":[true,false]}");
        ValidationLimitExceededException exception = assertThrows(ValidationLimitExceededException.class,
                () -> schema.validate(context, node("1")));
        assertEquals(LimitKind.ERRORS, exception.getLimitKind());
        assertEquals(excess.getInstanceLocation(), exception.getInstanceLocation());
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void finalListenerCannotBypassLimit(boolean useSubList) {
        ExecutionContext context = context(1);
        context.walkConfig(builder -> builder.keywordWalkHandler(KeywordWalkHandler.builder()
                .keywordWalkListener("type", new WalkListener() {
                    public WalkFlow onWalkStart(WalkEvent event) {
                        return WalkFlow.CONTINUE;
                    }

                    public void onWalkEnd(WalkEvent event, List<Error> errors) {
                        List<Error> target = useSubList ? errors : event.getExecutionContext().getErrors();
                        target.add(errors.get(0));
                    }
                }).build()));
        Schema schema = schema("{\"type\":\"string\"}");
        JsonNode input = node("1");
        ValidationLimitExceededException exception = assertThrows(ValidationLimitExceededException.class,
                () -> schema.walk(context, input, input, new NodePath(PathType.JSON_POINTER), true));
        assertEquals(LimitKind.ERRORS, exception.getLimitKind());
        assertTrue(context.isEvaluationAborted());
    }

    @Test
    void propertyNamesErrorsAreBoundedAsTheyAccumulate() {
        // Each property name fails maxLength; the cap must abort while
        // accumulating instead of building the whole list first.
        StringBuilder input = new StringBuilder("{");
        for (int i = 0; i < 100; i++) {
            if (i > 0) {
                input.append(',');
            }
            input.append("\"key").append(i).append("\":1");
        }
        input.append('}');
        Schema schema = schema("{\"propertyNames\":{\"maxLength\":1}}");
        ValidationLimitExceededException exception = assertThrows(ValidationLimitExceededException.class,
                () -> schema.validate(context(10), node(input.toString())));
        assertEquals(LimitKind.ERRORS, exception.getLimitKind());
        assertNotNull(exception.getInstanceLocation());
        assertNotNull(exception.getSchemaLocation());
    }

    @Test
    void oneOfBranchErrorsMergedBeyondCapAbort() {
        Schema schema = schema("{\"oneOf\":[{\"items\":{\"type\":\"string\"}},"
                + "{\"items\":{\"type\":\"boolean\"}}]}");
        ValidationLimitExceededException exception = assertThrows(ValidationLimitExceededException.class,
                () -> schema.validate(context(3), node("[1,1]")));
        assertEquals(LimitKind.ERRORS, exception.getLimitKind());
        assertNotNull(exception.getInstanceLocation());
        assertNotNull(exception.getSchemaLocation());
    }

    @Test
    void mergedAnyOfErrorsCarryLocations() {
        Schema schema = schema("{\"anyOf\":[{\"items\":{\"type\":\"string\"}},"
                + "{\"items\":{\"type\":\"boolean\"}}]}");
        ValidationLimitExceededException exception = assertThrows(ValidationLimitExceededException.class,
                () -> schema.validate(context(3), node("[1,1]")));
        assertNotNull(exception.getInstanceLocation());
        assertNotNull(exception.getSchemaLocation());
    }

    private static ExecutionContext contextChangingMaxErrorsDuringWalk(int initial, int changed) {
        ExecutionContext context = context(initial);
        context.walkConfig(builder -> builder.keywordWalkHandler(KeywordWalkHandler.builder()
                .keywordWalkListener("items", new WalkListener() {
                    public WalkFlow onWalkStart(WalkEvent event) {
                        event.getExecutionContext().executionConfig(config -> config.maxErrors(changed));
                        return WalkFlow.CONTINUE;
                    }
                    public void onWalkEnd(WalkEvent event, List<Error> errors) { }
                }).build()));
        return context;
    }

    @Test
    void callbackCannotDisableMaxErrorsDuringExecution() {
        Schema schema = schema("{\"items\":{\"type\":\"string\"}}");
        ExecutionContext context = contextChangingMaxErrorsDuringWalk(2, 0);
        NodePath root = new NodePath(PathType.JSON_POINTER);
        ValidationLimitExceededException exception = assertThrows(ValidationLimitExceededException.class,
                () -> schema.walk(context, node("[1,1,1,1]"), node("[1,1,1,1]"), root, true));
        assertEquals(LimitKind.ERRORS, exception.getLimitKind());
        assertEquals(2, exception.getLimit());
    }

    @Test
    void callbackCannotEnableMaxErrorsDuringUnlimitedExecution() {
        Schema schema = schema("{\"items\":{\"type\":\"string\"}}");
        ExecutionContext context = contextChangingMaxErrorsDuringWalk(0, 1);
        NodePath root = new NodePath(PathType.JSON_POINTER);
        schema.walk(context, node("[1,1,1,1]"), node("[1,1,1,1]"), root, true);
        assertEquals(4, context.getErrors().size());
    }
}
