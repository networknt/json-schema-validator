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
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import com.fasterxml.jackson.databind.JsonNode;

import com.networknt.schema.dialect.Dialect;
import com.networknt.schema.dialect.Dialects;
import com.networknt.schema.keyword.AbstractKeyword;
import com.networknt.schema.keyword.BaseKeywordValidator;
import com.networknt.schema.keyword.KeywordValidator;
import com.networknt.schema.path.NodePath;
import com.networknt.schema.walk.KeywordWalkHandler;
import com.networknt.schema.walk.WalkEvent;
import com.networknt.schema.walk.WalkFlow;
import com.networknt.schema.walk.WalkListener;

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
        assertEquals(Arrays.asList(expected), errors.stream().map(Error::getKeyword).collect(Collectors.toList()), schemaText);
        List<Error> walked = schema.walk(input, InputFormat.JSON, true).getErrors();
        assertEquals(Arrays.asList(expected), walked.stream().map(Error::getKeyword).collect(Collectors.toList()), schemaText);
    }

    @ParameterizedTest
    @ValueSource(booleans = { false, true })
    void listenerSharesTheOuterWalksErrorList(boolean nestedWalk) {
        Schema outer = REGISTRY.getSchema("{\"properties\":{\"x\":{\"type\":\"string\"}}}");
        Schema nested = REGISTRY.getSchema("{\"const\":1}");
        ExecutionContext context = outer.createExecutionContext();
        context.walkConfig(builder -> builder.keywordWalkHandler(KeywordWalkHandler.builder()
                .keywordWalkListener("type", new WalkListener() {
                    @Override
                    public WalkFlow onWalkStart(WalkEvent event) {
                        evaluate(nested, event.getExecutionContext(), "0", nestedWalk);
                        return WalkFlow.CONTINUE;
                    }

                    @Override
                    public void onWalkEnd(WalkEvent event, List<Error> errors) {
                    }
                }).build()));

        List<Error> errors = evaluate(outer, context, "{\"x\":0}", true);
        assertEquals(1, errors.size());
        assertEquals("const", errors.get(0).getKeyword());
        assertEquals("/properties/x/const", errors.get(0).getEvaluationPath().toString());
    }

    @ParameterizedTest
    @ValueSource(strings = { "boolean", "flag", "walkFailFast", "validate", "walk" })
    void customKeywordCanTestASubschemaWithPrivateErrors(String format) {
        Schema probe = REGISTRY.getSchema("{\"const\":1}");
        List<Boolean> matches = new ArrayList<>();
        AbstractKeyword keyword = new AbstractKeyword("probe") {
            @Override
            public KeywordValidator newValidator(SchemaLocation location, JsonNode value, Schema parent,
                    SchemaContext schemaContext) {
                return new BaseKeywordValidator(this, value, location, parent, schemaContext) {
                    @Override
                    public void validate(ExecutionContext context, JsonNode node, JsonNode root, NodePath path) {
                        List<Error> original = context.getErrors();
                        List<Error> temporary = new ArrayList<>();
                        context.setErrors(temporary);
                        try {
                            boolean matched;
                            switch (format) {
                                case "boolean":
                                    matched = probe.validate(context, node, OutputFormat.BOOLEAN);
                                    break;
                                case "flag":
                                    matched = probe.validate(context, node, OutputFormat.FLAG).isValid();
                                    break;
                                case "validate":
                                    matched = probe.validate(context, node, OutputFormat.DEFAULT).isEmpty();
                                    break;
                                case "walk":
                                    matched = probe.walk(context, node, true).getErrors().isEmpty();
                                    break;
                                case "walkFailFast":
                                    matched = probe.walk(context, node, OutputFormat.DEFAULT, true,
                                        c -> c.setFailFast(true)).isEmpty();
                                    break;
                                default:
                                    throw new AssertionError(format);
                            }
                            matches.add(matched);
                            assertSame(temporary, context.getErrors());
                            assertEquals("/probe/const", temporary.get(0).getEvaluationPath().toString());
                        } finally {
                            context.setErrors(original);
                        }
                    }
                };
            }
        };
        Dialect dialect = Dialect.builder(Dialects.getDraft202012()).keyword(keyword).build();
        Schema schema = SchemaRegistry.withDialect(dialect).getSchema("{\"probe\":true}", InputFormat.JSON);
        assertTrue(schema.validate("0", InputFormat.JSON).isEmpty());
        assertEquals(Arrays.asList(false), matches);
    }

    @ParameterizedTest
    @ValueSource(booleans = { false, true })
    void contextCanReportAnotherFailure(boolean walk) {
        Schema schema = REGISTRY.getSchema("{\"type\":\"string\",\"minLength\":3}");
        ExecutionContext context = schema.createExecutionContext();
        assertEquals("type", evaluate(schema, context, "1", walk).get(0).getKeyword());
        List<Error> second = evaluate(schema, context, "\"x\"", walk);
        assertEquals(1, second.size());
        assertEquals("minLength", second.get(0).getKeyword());
    }

    private static List<Error> evaluate(Schema schema, ExecutionContext context, String input, boolean walk) {
        return walk ? schema.walk(context, input, InputFormat.JSON, OutputFormat.DEFAULT, true)
                : schema.validate(context, input, InputFormat.JSON);
    }

    @Test
    void unevaluatedPropertiesStopsAtTheFirstFailure() {
        String input = "{\"a\":1,\"b\":2}";
        check("{\"unevaluatedProperties\":false}", input, "unevaluatedProperties");
        check("{\"allOf\":[{\"unevaluatedProperties\":false},{\"required\":[\"c\"]}]}", input,
                "unevaluatedProperties");
        check("{\"unevaluatedProperties\":{\"type\":\"string\"}}", input, "type");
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
        assertEquals(Arrays.asList("oneOf"), reported.stream().map(Error::getKeyword).collect(Collectors.toList()));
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
