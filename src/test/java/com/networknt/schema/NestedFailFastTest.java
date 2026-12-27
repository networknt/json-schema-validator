/*
 * Copyright (c) 2026 Network New Technologies Inc.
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
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class NestedFailFastTest {
    private static final SchemaRegistry REGISTRY = SchemaRegistry.withDefaultDialect(
            SpecificationVersion.DRAFT_2020_12, builder -> builder.schemaRegistryConfig(
                    SchemaRegistryConfig.builder().failFast(true).build()));

    @ParameterizedTest
    @ValueSource(strings = { "anyOf", "oneOf" })
    void aFailedAlternativeCanBePartOfASuccessfulEvaluation(String keyword) {
        String branch = "{\"" + keyword + "\":[{\"const\":1},{\"const\":2}]}";
        check("{\"if\":" + branch + ",\"then\":false,\"else\":true}", "0");
        check("{\"not\":" + branch + "}", "0");
        check("{\"contains\":" + branch + "}", "[0,1]");
    }

    @ParameterizedTest
    @ValueSource(strings = { "anyOf", "oneOf" })
    void reportTheFirstApplicableError(String keyword) {
        String branch = "{\"" + keyword + "\":[{\"const\":1},{\"const\":2}]}";
        String first = "oneOf".equals(keyword) ? "oneOf" : "const";
        check(branch, "0", first);
        check("{\"$defs\":{\"test\":" + branch + "},\"$ref\":\"#/$defs/test\"}", "0", first);
        check("{\"dependentSchemas\":{\"a\":" + branch + "}}", "{\"a\":0}", first);
        check("{\"unevaluatedItems\":" + branch + "}", "[0]", first);
        check("{\"unevaluatedProperties\":" + branch + "}", "{\"a\":0}", first);
        check("{\"propertyNames\":" + branch + "}", "{\"a\":0}", "propertyNames");
    }

    private static void check(String schemaText, String input, String... expected) {
        Schema schema = REGISTRY.getSchema(schemaText);
        List<Error> errors = schema.validate(input, InputFormat.JSON);
        assertEquals(List.of(expected), errors.stream().map(Error::getKeyword).toList(), schemaText);
        List<Error> walked = schema.walk(input, InputFormat.JSON, true).getErrors();
        assertEquals(List.of(expected), walked.stream().map(Error::getKeyword).toList(), schemaText);
    }

    @Test
    void overrideCanConsumeOneOfErrorWithoutCallingSuper() {
        List<Error> reported = new ArrayList<>();
        ExecutionContext context = new ExecutionContext() {
            @Override
            public void addError(Error error) {
                reported.add(error);
            }
        };
        Schema schema = REGISTRY.getSchema("{\"oneOf\":[true,true]}");
        assertTrue(schema.validate(context, "1", InputFormat.JSON).isEmpty());
        assertEquals(List.of("oneOf"), reported.stream().map(Error::getKeyword).toList());
    }

    @ParameterizedTest
    @ValueSource(strings = { "anyOf", "oneOf", "propertyNames" })
    void throwingOverrideRestoresOuterState(String keyword) {
        RuntimeException stop = new IllegalStateException("stop");
        ExecutionContext context = new ExecutionContext() {
            @Override
            public void addError(Error error) {
                throw stop;
            }
        };
        context.setFailFast(true);
        List<Error> original = context.getErrors();
        String value = "propertyNames".equals(keyword) ? "false" : "[false]";
        Schema schema = REGISTRY.getSchema("{\"" + keyword + "\":" + value + "}");
        assertSame(stop, assertThrows(IllegalStateException.class,
                () -> schema.validate(context, "{\"a\":1}", InputFormat.JSON)));
        assertSame(original, context.getErrors());
        assertTrue(context.isFailFast());
    }
}
