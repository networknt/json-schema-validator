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
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.networknt.schema.ValidationLimitExceededException.LimitKind;
import com.networknt.schema.serialization.JsonMapperFactory;

import tools.jackson.databind.JsonNode;

class MaxErrorsTest {
    private static JsonNode node(String text) {
        return JsonMapperFactory.getInstance().readTree(text);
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
        ExecutionConfig copy = ExecutionConfig.builder(ExecutionConfig.builder().maxErrors(7).build()).build();
        assertEquals(7, copy.getMaxErrors());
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

    @Test
    void discardedBranchErrorsDoNotCountAgainstOuterList() {
        // The first branch fails with errors that are discarded once the
        // second branch matches, so a valid instance is not rejected.
        Schema schema = schema("{\"anyOf\":[{\"items\":{\"type\":\"string\"}},"
                + "{\"items\":{\"type\":\"integer\"}}]}");
        ExecutionContext context = context(2);
        schema.validate(context, node("[1,1]"));
        List<Error> errors = context.getErrors();
        assertTrue(errors.isEmpty());
    }
}
