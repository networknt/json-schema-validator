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

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.TextNode;
import com.networknt.schema.annotation.Annotation;
import com.networknt.schema.annotation.Annotations;
import com.networknt.schema.dialect.Dialect;
import com.networknt.schema.dialect.Dialects;
import com.networknt.schema.keyword.AbstractKeyword;
import com.networknt.schema.keyword.AbstractKeywordValidator;
import com.networknt.schema.keyword.KeywordValidator;
import com.networknt.schema.output.OutputUnit;
import com.networknt.schema.path.NodePath;
import com.networknt.schema.serialization.JsonMapperFactory;
import com.networknt.schema.walk.ApplyDefaultsStrategy;
import com.networknt.schema.walk.ItemWalkHandler;
import com.networknt.schema.walk.KeywordWalkHandler;
import com.networknt.schema.walk.PropertyWalkHandler;
import com.networknt.schema.walk.WalkEvent;
import com.networknt.schema.walk.WalkFlow;
import com.networknt.schema.walk.WalkListener;

class NestedValidationTest {
    private static Schema schema(String source) {
        return SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12).getSchema(source);
    }

    private static ExecutionContext onType(Consumer<WalkEvent> start) {
        ExecutionContext context = new ExecutionContext();
        context.walkConfig(config -> config.keywordWalkHandler(KeywordWalkHandler.builder()
                .keywordWalkListener("type", new WalkListener() {
                    public WalkFlow onWalkStart(WalkEvent event) {
                        start.accept(event);
                        return WalkFlow.CONTINUE;
                    }
                    public void onWalkEnd(WalkEvent event, List<Error> errors) { }
                }).build()));
        return context;
    }

    private static Schema delegatingTo(Schema target, OutputFormat<?> format) {
        AbstractKeyword keyword = new AbstractKeyword("custom") {
            public KeywordValidator newValidator(SchemaLocation location, JsonNode value,
                    Schema parent, SchemaContext schemaContext) {
                return new AbstractKeywordValidator(this, value, location) {
                    public void validate(ExecutionContext context, JsonNode node, JsonNode root, NodePath path) {
                        target.validate(context, node, format);
                    }
                };
            }
        };
        return SchemaRegistry.withDialect(Dialect.builder("urn:test:delegate", Dialects.getDraft202012())
                .keyword(keyword).build()).getSchema("{\"custom\":true}");
    }

    private static JsonNode readNode(String text) {
        try {
            return JsonMapperFactory.getInstance().readTree(text);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @FunctionalInterface
    private interface CustomWalk {
        void walk(Schema parent, ExecutionContext context, JsonNode node, NodePath path);
    }

    private static Schema withCustomWalk(CustomWalk action) {
        AbstractKeyword keyword = new AbstractKeyword("custom") {
            @Override
            public KeywordValidator newValidator(SchemaLocation location, JsonNode value,
                    Schema parent, SchemaContext schemaContext) {
                return new AbstractKeywordValidator(this, value, location) {
                    @Override
                    public void validate(ExecutionContext context, JsonNode node, JsonNode root, NodePath path) {
                    }

                    @Override
                    public void walk(ExecutionContext context, JsonNode node, JsonNode root, NodePath path,
                            boolean validate) {
                        action.walk(parent, context, node, path);
                    }
                };
            }
        };
        return SchemaRegistry.withDialect(Dialect.builder("urn:test:walk", Dialects.getDraft202012())
                .keyword(keyword).build()).getSchema(
                "{\"type\":\"object\",\"custom\":true}");
    }

    @Test
    void customWalkMayDelegateToAnotherAnonymousSchemaAtTheSameLocation() {
        Schema inner = schema(
                "{\"type\":\"object\",\"properties\":{\"added\":{\"default\":1}}}");
        Schema outer = withCustomWalk((parent, context, node, path) -> inner.walk(context, node, node, path, false));
        assertEquals(outer.getSchemaLocation(), inner.getSchemaLocation());
        List<Schema> visits = new ArrayList<>();
        ExecutionContext context = onType(event -> visits.add(event.getSchema()));
        context.walkConfig(config -> config.applyDefaultsStrategy(
                ApplyDefaultsStrategy.builder().applyPropertyDefaults(true).build()));
        JsonNode input = readNode("{}");
        outer.walk(context, input, false);
        assertEquals(Arrays.asList(outer, inner), visits);
        assertEquals(1, input.get("added").intValue());
    }

    @Test
    void customWalkMayDecodeContentAtTheSameLocation() {
        Schema schema = withCustomWalk((parent, context, node, path) -> {
            if (node.isTextual()) {
                JsonNode decoded = readNode(node.textValue());
                parent.walk(context, decoded, decoded, path, false);
            }
        });
        List<JsonNode> visits = new ArrayList<>();
        JsonNode input = TextNode.valueOf("{\"value\":1}");
        schema.walk(onType(event -> visits.add(event.getInstanceNode())), input, false);
        assertEquals(Arrays.asList(input, readNode(input.textValue())), visits);
    }

    @Test
    void equalButDistinctSchemaAndInputNodesAreNotCycles() {
        JsonNode input = readNode("{}");
        JsonNode copy = input.deepCopy();
        Schema inner = withCustomWalk((parent, context, node, path) -> {
            if (node == input) {
                parent.walk(context, copy, copy, path, false);
            }
        });
        Schema outer = withCustomWalk((parent, context, node, path) -> inner.walk(context, node, node, path, false));
        List<WalkEvent> visits = new ArrayList<>();
        outer.walk(onType(visits::add), input, false);
        assertEquals(3, visits.size());
        assertSame(outer, visits.get(0).getSchema());
        assertSame(inner, visits.get(1).getSchema());
        assertSame(copy, visits.get(2).getInstanceNode());
    }

    @Test
    void nestedNonValidatingWalkHasIndependentCycleDetection() {
        Schema schema = schema(
                "{\"type\":\"string\",\"if\":true,\"then\":{\"$ref\":\"#\"}}");
        List<String> visits = new ArrayList<>();
        ExecutionContext context = onType(event -> {
            String value = event.getInstanceNode().textValue();
            visits.add(value);
            if ("outer".equals(value)) {
                schema.walk(event.getExecutionContext(), TextNode.valueOf("inner"), false);
            }
        });
        context.executionConfig(config -> config.maxEvaluationDepth(16));
        schema.walk(context, TextNode.valueOf("outer"), false);
        assertEquals(Arrays.asList("outer", "inner"), visits);
    }

    @Test
    void delegatingKeywordContributesErrors() {
        Schema integer = schema("{\"type\":\"integer\"}");
        OutputFormat<Integer> custom = (s, context, sc) -> context.getErrors().size();
        for (OutputFormat<?> format : Arrays.asList(OutputFormat.DEFAULT, OutputFormat.LIST,
                OutputFormat.HIERARCHICAL, custom)) {
            Schema outer = delegatingTo(integer, format);
            assertEquals(1, outer.validate(TextNode.valueOf("x")).size(), format.getClass().getName());
        }
    }

    @Test
    void delegatedFailFastErrorFromTemporaryListReachesCaller() throws Exception {
        Schema outer = delegatingTo(schema("{\"propertyNames\":{\"type\":\"integer\"}}"), OutputFormat.DEFAULT);
        JsonNode node = JsonMapperFactory.getInstance().readTree("{\"a\":\"x\"}");
        assertFalse(outer.validate(node, OutputFormat.BOOLEAN));
    }

    @Test
    void nestedResultRetainsItsOwnErrors() {
        Schema integer = schema("{\"type\":\"integer\"}");
        AtomicReference<Result> result = new AtomicReference<>();
        ExecutionContext context = onType(event -> result.set(
                integer.validate(event.getExecutionContext(), event.getInstanceNode(), OutputFormat.RESULT)));
        schema("{\"type\":\"string\"}").walk(context, TextNode.valueOf("x"), true);
        assertEquals(1, result.get().getErrors().size());
        assertEquals(1, context.getErrors().size());
    }

    @Test
    void unlimitedWalkAllowsListenerToDiscardErrors() {
        assertListenerSlices(false, false, Arrays.asList(1, 1));
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void unlimitedWalkPreservesOffsetWhenPossible(boolean copy) {
        assertListenerSlices(true, copy, copy ? Arrays.asList(1, 2) : Arrays.asList(1, 1));
    }

    private void assertListenerSlices(boolean seed, boolean copy, List<Integer> expected) {
        ExecutionContext context = new ExecutionContext();
        Error existing = Error.builder().keyword("earlier").message("earlier").build();
        if (seed) {
            context.addError(existing);
        }
        List<Integer> sizes = new ArrayList<>();
        context.walkConfig(config -> config.keywordWalkHandler(KeywordWalkHandler.builder()
                .keywordWalkListener(new WalkListener() {
                    public WalkFlow onWalkStart(WalkEvent event) { return WalkFlow.CONTINUE; }
                    public void onWalkEnd(WalkEvent event, List<Error> errors) {
                        assertFalse(errors.contains(existing));
                        sizes.add(errors.size());
                        context.setErrors(copy ? new ArrayList<>(context.getErrors()) : new ArrayList<>());
                    }
                }).build()));
        Result result = schema("{\"type\":\"integer\",\"minLength\":3}")
                .walk(context, TextNode.valueOf("x"), true);
        assertEquals(expected, sizes);
        assertEquals(copy ? 3 : 0, result.getErrors().size());
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void nestedValidationPreservesPathForSiblingProperties(boolean formatted) throws Exception {
        Schema integer = schema("{\"type\":\"integer\"}");
        List<String> paths = new ArrayList<>();
        ExecutionContext context = onType(event -> {
            ExecutionContext active = event.getExecutionContext();
            paths.add(active.getEvaluationPath().toString());
            if (formatted) {
                assertFalse(integer.validate(active, event.getInstanceNode(), OutputFormat.BOOLEAN));
            } else {
                integer.validate(active, event.getInstanceNode());
            }
        });
        Schema outer = schema("{\"properties\":{\"a\":{\"type\":\"string\"},\"b\":{\"type\":\"string\"}}}");
        outer.walk(context, JsonMapperFactory.getInstance().readTree("{\"a\":\"x\",\"b\":\"y\"}"), true);
        assertEquals(Arrays.asList("/properties/a", "/properties/b"), paths);
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void successfulNestedValidationPreservesOuterWalkErrors(boolean useBoolean) throws Exception {
        Schema inner = schema("{\"type\":\"string\"}");
        Schema outer = schema("{\"properties\":{\"a\":{\"type\":\"string\",\"minLength\":2},"
                + "\"b\":{\"type\":\"string\",\"minLength\":2}}}");
        List<String> paths = new ArrayList<>();
        ExecutionContext context = onType(event -> {
            ExecutionContext active = event.getExecutionContext();
            if (useBoolean) {
                assertTrue(inner.validate(active, event.getInstanceNode(), OutputFormat.BOOLEAN));
            } else {
                assertTrue(inner.validate(active, event.getInstanceNode(), OutputFormat.DEFAULT).isEmpty());
            }
            paths.add(active.getEvaluationPath().toString());
        });

        JsonNode input = JsonMapperFactory.getInstance().readTree("{\"a\":\"x\",\"b\":\"y\"}");
        Result result = outer.walk(context, input, true);

        assertEquals(Arrays.asList("/properties/a", "/properties/b"), paths);
        assertFalse(context.isFailFast());
        assertEquals(2, result.getErrors().size());
        assertEquals("/properties/a/minLength", result.getErrors().get(0).getEvaluationPath().toString());
        assertEquals("/properties/b/minLength", result.getErrors().get(1).getEvaluationPath().toString());
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void nestedPredicateDoesNotEnableFailFastForCaller(boolean useFlag) {
        Schema integer = schema("{\"type\":\"integer\"}");
        ExecutionContext context = onType(event -> {
            if (useFlag) {
                integer.validate(event.getExecutionContext(), event.getInstanceNode(), OutputFormat.FLAG);
            } else {
                integer.validate(event.getExecutionContext(), event.getInstanceNode(), OutputFormat.BOOLEAN);
            }
        });
        ExecutionConfig original = context.getExecutionConfig();
        Result result = schema("{\"type\":\"string\",\"minLength\":3,\"pattern\":\"^a\"}")
                .walk(context, TextNode.valueOf("x"), true);
        assertEquals(2, result.getErrors().size());
        assertSame(original, context.getExecutionConfig());
        assertFalse(context.isFailFast());
    }

    @Test
    void nestedBooleanWalkRespectsSuspendedFailFast() {
        Schema inner = schema("{\"minLength\":3}");
        ExecutionContext context = onType(event -> assertFalse(inner.walk(event.getExecutionContext(),
                event.getInstanceNode(), OutputFormat.BOOLEAN, true, (ExecutionContextCustomizer) null)));
        context.executionConfig(config -> config.failFast(true));
        context.setFailFast(false);
        schema("{\"type\":\"string\"}").walk(context, TextNode.valueOf("x"), true);
        assertFalse(context.isFailFast());
        assertEquals(0, context.getErrors().size());
    }

    @Test
    void nestedWalkExcludesEarlierErrors() {
        Schema inner = schema("{\"minLength\":3}");
        AtomicReference<Result> result = new AtomicReference<>();
        ExecutionContext context = onType(event -> result.set(
                inner.walk(event.getExecutionContext(), event.getInstanceNode(), true)));
        Error existing = Error.builder().keyword("earlier").message("earlier").build();
        context.addError(existing);
        schema("{\"type\":\"string\"}").walk(context, TextNode.valueOf("x"), true);
        assertEquals(1, result.get().getErrors().size());
        assertEquals("minLength", result.get().getErrors().get(0).getKeyword());
        assertEquals(2, context.getErrors().size());
        assertSame(existing, context.getErrors().get(0));
    }

    @Test
    void nestedDefaultWalkReturnsOnlyItsOwnErrors() {
        Schema inner = schema("{\"minLength\":3}");
        ExecutionContext context = onType(event -> {
            List<Error> nested = inner.walk(event.getExecutionContext(), event.getInstanceNode(),
                    OutputFormat.DEFAULT, true, (ExecutionContextCustomizer) null);
            assertEquals(1, nested.size());
            assertEquals("minLength", nested.get(0).getKeyword());
        });
        context.addError(Error.builder().keyword("earlier").message("earlier").build());
        schema("{\"type\":\"string\"}").walk(context, TextNode.valueOf("x"), true);
        assertEquals(2, context.getErrors().size());
    }

    private static Schema customSchema(String source, Consumer<ExecutionContext> check, Schema walkTarget) {
        AbstractKeyword keyword = new AbstractKeyword("custom") {
            public KeywordValidator newValidator(SchemaLocation location, JsonNode value,
                    Schema parent, SchemaContext schemaContext) {
                return new AbstractKeywordValidator(this, value, location) {
                    @Override
                    public void validate(ExecutionContext context, JsonNode node, JsonNode root, NodePath path) {
                        check.accept(context);
                    }

                    @Override
                    public void walk(ExecutionContext context, JsonNode node, JsonNode root, NodePath path,
                            boolean shouldValidate) {
                        walkTarget.walk(context, node, shouldValidate);
                    }
                };
            }
        };
        return SchemaRegistry.withDialect(Dialect.builder("urn:test:custom", Dialects.getDraft202012())
                .keyword(keyword).build()).getSchema(source);
    }

    @Test
    void keywordDelegatingWalkContributesErrors() {
        Schema outer = customSchema("{\"custom\":true}", null, schema("{\"type\":\"integer\"}"));
        Result result = outer.walk(new ExecutionContext(), TextNode.valueOf("x"), true);
        assertEquals(1, result.getErrors().size());
        assertEquals("type", result.getErrors().get(0).getKeyword());
    }

    @Test
    void predicateWalkReturnsItsVerdictEvenInFailFastValidation() {
        Schema integer = schema("{\"type\":\"integer\"}");
        JsonNode input = TextNode.valueOf("x");
        Schema outer = customSchema("{\"custom\":true}", context -> {
            if (integer.walk(context, input, OutputFormat.BOOLEAN, true, (ExecutionContextCustomizer) null)) {
                context.addError(Error.builder().keyword("custom").message("unexpected integer").build());
            }
        }, null);
        assertTrue(outer.validate(input).isEmpty());
        assertTrue(outer.validate(input, OutputFormat.BOOLEAN));
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void predicateAnnotationsDoNotEvaluateCallerProperties(boolean walk) throws Exception {
        Schema probe = schema("{\"properties\":{\"a\":{}},\"required\":[\"z\"]}");
        JsonNode input = JsonMapperFactory.getInstance().readTree("{\"a\":1}");
        for (OutputFormat<?> format : Arrays.asList(OutputFormat.BOOLEAN, OutputFormat.FLAG)) {
            Schema outer = customSchema("{\"custom\":true,\"unevaluatedProperties\":false}", context -> {
                Annotations original = context.getAnnotations();
                if (walk) {
                    probe.walk(context, input, format, true, (ExecutionContextCustomizer) null);
                } else {
                    probe.validate(context, input, format);
                }
                assertSame(original, context.getAnnotations());
            }, null);
            List<Error> errors = outer.validate(input);
            assertEquals(1, errors.size());
            assertEquals("unevaluatedProperties", errors.get(0).getKeyword());
        }
    }

    @Test
    void nestedValidationUsesItsOwnResultAndFailFastPolicy() {
        Schema inner = schema("{\"minLength\":3,\"pattern\":\"^a\"}");
        ExecutionContext context = onType(event -> {
            ExecutionContext active = event.getExecutionContext();
            assertTrue(inner.validate(active, TextNode.valueOf("abc"), OutputFormat.DEFAULT).isEmpty());
            List<Error> nested = inner.validate(active, TextNode.valueOf("x"), OutputFormat.DEFAULT,
                    c -> c.executionConfig(config -> config.failFast(true)));
            assertEquals(1, nested.size());
            assertFalse(active.isFailFast());
            for (Error error : nested) {
                active.addError(error);
            }
        });
        context.addError(Error.builder().keyword("earlier").message("earlier").build());
        schema("{\"type\":\"string\"}").walk(context, TextNode.valueOf("x"), true);
        assertEquals(3, context.getErrors().size());
    }

    @Test
    void nestedWalkRestoresCallerListeners() {
        Schema inner = schema("{}");
        List<String> calls = new ArrayList<>();
        ExecutionContext context = onType(event -> {
            calls.add("type");
            inner.walk(event.getExecutionContext(), event.getInstanceNode(), true,
                    c -> c.setWalkConfig(null));
        });
        schema("{\"allOf\":[{\"type\":\"string\"},{\"type\":\"string\"}]}")
                .walk(context, TextNode.valueOf("x"), true);
        assertEquals(Arrays.asList("type", "type"), calls);
    }

    @Test
    void delegatedDefaultStopsFailFastCaller() {
        Schema inner = schema("{\"type\":\"integer\"}");
        Schema outer = customSchema("{\"custom\":true}", context -> {
            inner.validate(context, TextNode.valueOf("x"), OutputFormat.DEFAULT);
            throw new AssertionError("fail-fast caller continued");
        }, null);
        assertFalse(outer.validate(TextNode.valueOf("x"), OutputFormat.BOOLEAN));
    }

    @ParameterizedTest
    @ValueSource(strings = {"properties", "items", "prefixItems", "legacy"})
    void listenerCanClearErrorsBelowPropertyOrItem(String keyword) throws Exception {
        boolean property = "properties".equals(keyword);
        boolean legacy = "legacy".equals(keyword);
        String child = "{\"minLength\":3}";
        String rule = property ? "\"properties\":{\"a\":" + child + "}"
                : legacy ? "\"items\":[" + child + "]"
                : "prefixItems".equals(keyword) ? "\"prefixItems\":[" + child + "]" : "\"items\":" + child;
        Schema outer = SchemaRegistry.withDefaultDialect(legacy ? SpecificationVersion.DRAFT_7
                : SpecificationVersion.DRAFT_2020_12).getSchema("{\"type\":\"number\"," + rule + "}");
        JsonNode input = JsonMapperFactory.getInstance().readTree(property ? "{\"a\":\"x\"}" : "[\"x\"]");
        ExecutionContext context = clearingListener();
        assertTrue(outer.walk(context, input, true).getErrors().isEmpty());
    }

    private static ExecutionContext clearingListener() {
        ExecutionContext context = new ExecutionContext();
        context.walkConfig(config -> config.keywordWalkHandler(KeywordWalkHandler.builder()
                .keywordWalkListener("minLength", new WalkListener() {
                    public WalkFlow onWalkStart(WalkEvent event) { return WalkFlow.CONTINUE; }
                    public void onWalkEnd(WalkEvent event, List<Error> errors) {
                        context.setErrors(new ArrayList<>());
                    }
                }).build()));
        return context;
    }

    @Test
    void limitedWalkRejectsReplacementByFinalListenerAndRestoresOriginalList() {
        ExecutionContext context = clearingListener();
        context.executionConfig(config -> config.maxEvaluationSteps(10));
        List<Error> original = context.getErrors();
        Schema outer = schema("{\"minLength\":3}");
        IllegalStateException failure = assertThrows(IllegalStateException.class,
                () -> outer.walk(context, TextNode.valueOf("x"), true));
        assertTrue(failure.getMessage().contains("listener"));
        assertSame(original, context.getErrors());
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void predicateAfterChildListenerReplacesErrorsIsIndependent(boolean property) throws Exception {
        Schema outer = schema(property ? "{\"properties\":{\"a\":{\"minLength\":3}}}"
                : "{\"items\":{\"minLength\":3}}");
        Schema integer = schema("{\"type\":\"integer\"}");
        JsonNode input = JsonMapperFactory.getInstance().readTree(property ? "{\"a\":\"x\"}" : "[\"x\"]");
        ExecutionContext context = clearingListener();
        List<Boolean> verdicts = new ArrayList<>();
        WalkListener probe = new WalkListener() {
            public WalkFlow onWalkStart(WalkEvent event) { return WalkFlow.CONTINUE; }
            public void onWalkEnd(WalkEvent event, List<Error> errors) {
                verdicts.add(integer.validate(context, event.getInstanceNode(), OutputFormat.BOOLEAN));
                verdicts.add(integer.validate(context, event.getInstanceNode(), OutputFormat.FLAG).isValid());
            }
        };
        context.walkConfig(config -> config
                .propertyWalkHandler(PropertyWalkHandler.builder().propertyWalkListener(probe).build())
                .itemWalkHandler(ItemWalkHandler.builder().itemWalkListener(probe).build()));
        Result result = outer.walk(context, input, true);
        assertEquals(Arrays.asList(false, false), verdicts);
        assertTrue(result.getErrors().isEmpty());
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void nestedCallsDoNotReuseDiscriminatorMappings(boolean walk) throws Exception {
        Schema probe = SchemaRegistry.withDialect(Dialects.getOpenApi31()).getSchema(
                "{\"discriminator\":{\"propertyName\":\"kind\",\"mapping\":{\"a\":\"#/A\",\"b\":\"#/B\"}}}");
        JsonNode nodes = JsonMapperFactory.getInstance().readTree("[{\"kind\":\"a\"},{\"kind\":\"b\"}]");
        ExecutionContext context = onType(event -> {
            ExecutionContext active = event.getExecutionContext();
            Object original = active.getDiscriminatorMapping();
            for (JsonNode node : nodes) {
                boolean valid = walk ? probe.walk(active, node, OutputFormat.BOOLEAN, true,
                        (ExecutionContextCustomizer) null) : probe.validate(active, node, OutputFormat.BOOLEAN);
                assertTrue(valid);
                assertSame(original, active.getDiscriminatorMapping());
            }
            assertTrue(active.getDiscriminatorMapping().isEmpty());
        });
        schema("{\"type\":\"array\"}").walk(context, nodes, true);
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void nestedOutputOnlyIncludesItsOwnAnnotations(boolean walk) {
        Schema first = schema("{\"title\":\"outer\"}");
        Schema second = schema("{\"description\":\"inner\"}");
        for (OutputFormat<OutputUnit> format : Arrays.asList(OutputFormat.LIST, OutputFormat.HIERARCHICAL)) {
            ExecutionContext context = onType(event -> {
                ExecutionContext active = event.getExecutionContext();
                JsonNode input = event.getInstanceNode();
                first.validate(active, input, OutputFormat.RESULT);
                OutputUnit output = walk ? second.walk(active, input, format, true, (ExecutionContextCustomizer) null)
                        : second.validate(active, input, format);
                String text = output.toString();
                assertTrue(text.contains("inner"), text);
                assertFalse(text.contains("outer"), text);
            });
            context.executionConfig(config -> config.annotationCollectionEnabled(true).annotationCollectionFilter(k -> true));
            schema("{\"type\":\"string\"}").walk(context, TextNode.valueOf("x"), true);
            assertEquals(2, context.getAnnotations().asMap().values().stream().mapToInt(List::size).sum());
        }
    }

    @Test
    void failedWalkDropsTitlesFromNestedFormattedValidations() {
        Schema first = schema("{\"title\":\"first\"}");
        Schema second = schema("{\"title\":\"second\"}");
        Schema outer = schema("{\"type\":\"integer\"}");
        for (OutputFormat<OutputUnit> format : Arrays.asList(OutputFormat.LIST, OutputFormat.HIERARCHICAL)) {
            ExecutionContext context = onType(event -> {
                ExecutionContext active = event.getExecutionContext();
                JsonNode input = event.getInstanceNode();
                // Seed the parent annotations so the formatted call must merge its pending titles.
                first.validate(active, input, OutputFormat.RESULT);
                assertTrue(second.validate(active, input, format).isValid());
            });
            context.executionConfig(config -> config.annotationCollectionEnabled(true).annotationCollectionFilter(k -> true));

            Result result = outer.walk(context, TextNode.valueOf("x"), true);
            assertEquals(1, result.getErrors().size());
            assertEquals("type", result.getErrors().get(0).getKeyword());
            Map<String, Boolean> expected = new HashMap<>();
            expected.put("first", false);
            expected.put("second", false);
            assertEquals(expected, titleValidity(context), format.getClass().getName());
        }
    }

    @Test
    void nonValidatingWalkKeepsSuccessfulTitlesDespiteListenerErrors() {
        Schema passing = schema("{\"title\":\"passing\"}");
        Schema failing = schema("{\"title\":\"failing\",\"minLength\":3}");
        ExecutionContext context = onType(event -> {
            ExecutionContext active = event.getExecutionContext();
            JsonNode input = event.getInstanceNode();
            passing.validate(active, input, OutputFormat.RESULT);
            failing.validate(active, input, OutputFormat.RESULT);
        });
        context.executionConfig(config -> config.annotationCollectionEnabled(true).annotationCollectionFilter(k -> true));

        Result result = schema("{\"type\":\"integer\"}").walk(context, TextNode.valueOf("x"), false);
        assertEquals(1, result.getErrors().size());
        assertEquals("minLength", result.getErrors().get(0).getKeyword());
        Map<String, Boolean> expected = new HashMap<>();
        expected.put("passing", true);
        expected.put("failing", false);
        assertEquals(expected, titleValidity(context));
    }

    private static Map<String, Boolean> titleValidity(ExecutionContext context) {
        return context.getAnnotations().asMap().values().stream().flatMap(List::stream)
                .filter(annotation -> "title".equals(annotation.getKeyword()))
                .collect(Collectors.toMap(Annotation::getValue, Annotation::isValid));
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void delegatedErrorsCheckRemainingCapacityBeforeCopying(boolean walk) {
        Schema inner = schema("{\"minLength\":3,\"pattern\":\"^a\"}");
        Schema outer = schema("{\"type\":\"string\"}");
        JsonNode input = TextNode.valueOf("x");
        ExecutionContext context = onType(event -> {
            ExecutionContext active = event.getExecutionContext();
            if (walk) {
                inner.walk(active, input, true);
            } else {
                inner.validate(active, input, OutputFormat.DEFAULT);
            }
        });
        context.executionConfig(config -> config.maxErrors(2));
        context.addError(Error.builder().keyword("earlier").message("earlier").build());
        List<Error> original = context.getErrors();
        ValidationLimitExceededException failure = assertThrows(ValidationLimitExceededException.class,
                () -> outer.walk(context, input, true));
        assertEquals(ValidationLimitExceededException.LimitKind.ERRORS, failure.getLimitKind());
        assertEquals("/pattern", failure.getEvaluationPath().toString());
        assertEquals(2, original.size());
        assertEquals("minLength", original.get(1).getKeyword());
        assertSame(failure, assertThrows(ValidationLimitExceededException.class, context::getErrors));
    }

    @Test
    void predicateErrorsDoNotConsumeAFullBudget() {
        Schema inner = schema("{\"minLength\":3}");
        JsonNode input = TextNode.valueOf("x");
        ExecutionContext context = onType(event -> {
            ExecutionContext active = event.getExecutionContext();
            assertFalse(inner.validate(active, input, OutputFormat.BOOLEAN));
            assertFalse(inner.walk(active, input, OutputFormat.FLAG, true, (ExecutionContextCustomizer) null).isValid());
        });
        context.executionConfig(config -> config.maxErrors(1));
        context.addError(Error.builder().keyword("earlier").message("earlier").build());
        schema("{\"type\":\"string\"}").walk(context, input, true);
        assertEquals(1, context.getErrors().size());
        assertEquals("earlier", context.getErrors().get(0).getKeyword());
    }
}
