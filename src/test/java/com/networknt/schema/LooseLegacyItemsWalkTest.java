/*
 * Copyright (c) 2024 the original author or authors.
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
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

import tools.jackson.databind.JsonNode;
import com.networknt.schema.annotation.Annotation;
import com.networknt.schema.dialect.BasicDialectRegistry;
import com.networknt.schema.dialect.Dialect;
import com.networknt.schema.dialect.Dialects;
import com.networknt.schema.keyword.DisallowUnknownKeywordFactory;
import com.networknt.schema.keyword.KeywordType;
import com.networknt.schema.keyword.NonValidationKeyword;
import com.networknt.schema.keyword.KeywordValidator;
import com.networknt.schema.path.NodePath;
import com.networknt.schema.path.PathType;
import com.networknt.schema.serialization.JsonMapperFactory;
import com.networknt.schema.walk.ApplyDefaultsStrategy;
import com.networknt.schema.walk.ItemWalkHandler;
import com.networknt.schema.walk.WalkConfig;
import com.networknt.schema.walk.WalkEvent;
import com.networknt.schema.walk.WalkFlow;
import com.networknt.schema.walk.WalkListener;

class LooseLegacyItemsWalkTest {
    private static Schema schema(SpecificationVersion version, boolean loose, String text) {
        return SchemaRegistry.withDefaultDialect(version, builder -> builder.schemaRegistryConfig(
                SchemaRegistryConfig.builder().typeLoose(loose).build())).getSchema(text);
    }

    static Stream<SpecificationVersion> drafts() {
        return Stream.of(SpecificationVersion.DRAFT_4, SpecificationVersion.DRAFT_6,
                SpecificationVersion.DRAFT_7, SpecificationVersion.DRAFT_2019_09);
    }

    static Stream<Arguments> invalidSingletons() {
        return drafts().flatMap(draft -> Stream.of(
                Arguments.of(draft, "{\"type\":\"array\",\"items\":{\"type\":\"integer\"}}", "\"abc\"", "/items/type"),
                Arguments.of(draft, "{\"items\":[{\"type\":\"integer\"},{\"type\":\"boolean\"}]}", "\"abc\"", "/items/0/type"),
                Arguments.of(draft, "{\"type\":\"array\",\"items\":{\"type\":\"integer\"}}", "null", "/items/type"),
                Arguments.of(draft, "{\"type\":\"array\",\"items\":{\"type\":\"integer\"}}", "{\"a\":1}", "/items/type")));
    }

    @ParameterizedTest
    @MethodSource("invalidSingletons")
    void validatingWalkReportsSameItemError(SpecificationVersion draft, String text, String input, String path) {
        Schema schema = schema(draft, true, text);
        List<Error> validation = schema.validate(input, InputFormat.JSON);
        List<Error> walk = schema.walk(input, InputFormat.JSON, true).getErrors();
        assertEquals(1, validation.size());
        assertEquals(1, walk.size());
        Error error = walk.get(0);
        assertEquals("type", error.getKeyword());
        assertEquals("/0", error.getInstanceLocation().toString());
        assertEquals(path, error.getEvaluationPath().toString());
        assertEquals(validation.get(0).getSchemaLocation(), error.getSchemaLocation());
        assertEquals(validation.get(0).getInstanceNode(), error.getInstanceNode());
        assertEquals(1, schema.walk(input, InputFormat.JSON, true,
                context -> context.executionConfig(config -> config.failFast(true))).getErrors().size());
        assertTrue(schema.walk(input, InputFormat.JSON, false).getErrors().isEmpty());
    }

    @ParameterizedTest
    @MethodSource("drafts")
    void validSingletonAndRealArraysAndStrictMode(SpecificationVersion draft) {
        String text = "{\"items\":[{\"type\":\"integer\"},{\"type\":\"boolean\"}]}";
        Schema loose = schema(draft, true, text);
        assertTrue(loose.walk("5", InputFormat.JSON, true).getErrors().isEmpty());
        assertTrue(loose.walk("[5,true]", InputFormat.JSON, true).getErrors().isEmpty());
        assertTrue(loose.walk("[]", InputFormat.JSON, true).getErrors().isEmpty());
        assertEquals(1, loose.walk("[5,7]", InputFormat.JSON, true).getErrors().size());
        assertTrue(schema(draft, false, text).walk("\"abc\"", InputFormat.JSON, true).getErrors().isEmpty());
    }

    @Test
    void validatingWalkPassesOriginalNodeToListenerAndKeepsAbsentTupleSlot() {
        Schema schema = schema(SpecificationVersion.DRAFT_7, true,
                "{\"items\":[{\"type\":\"integer\"},{\"type\":\"boolean\"}],\"additionalItems\":{\"type\":\"null\"}}");
        JsonNode node = JsonMapperFactory.getInstance().readTree("5");
        List<WalkEvent> events = new ArrayList<>();
        WalkConfig config = WalkConfig.builder().itemWalkHandler(ItemWalkHandler.builder()
                .itemWalkListener(new WalkListener() {
                    @Override
                    public WalkFlow onWalkStart(WalkEvent event) {
                        events.add(event);
                        return WalkFlow.CONTINUE;
                    }
                    @Override
                    public void onWalkEnd(WalkEvent event, List<Error> errors) {
                    }
                }).build()).build();
        assertTrue(schema.walk(node, true, context -> context.setWalkConfig(config)).getErrors().isEmpty());
        assertEquals(3, events.size());
        assertSame(node, events.get(0).getInstanceNode());
        assertSame(node, events.get(0).getRootNode());
        assertEquals("/0", events.get(0).getInstanceLocation().toString());
        assertNull(events.get(1).getInstanceNode());
        assertNull(events.get(2).getInstanceNode());
        events.clear();
        assertTrue(schema.walk(node, false, context -> context.setWalkConfig(config)).getErrors().isEmpty());
        assertEquals(3, events.size());
        assertNull(events.get(0).getInstanceNode());
        events.clear();
        assertTrue(schema.walk((JsonNode) null, true, context -> context.setWalkConfig(config)).getErrors().isEmpty());
        assertNull(events.get(0).getInstanceNode());
    }

    @Test
    void arrayDefaultsDoNotReplaceStandaloneNull() {
        Schema schema = schema(SpecificationVersion.DRAFT_7, true,
                "{\"items\":{\"type\":\"integer\",\"default\":4}}");
        WalkConfig config = WalkConfig.builder().applyDefaultsStrategy(new ApplyDefaultsStrategy(false, false, true)).build();
        JsonNode scalar = JsonMapperFactory.getInstance().readTree("null");
        assertEquals(1, schema.walk(scalar, true, context -> context.setWalkConfig(config)).getErrors().size());
        assertTrue(scalar.isNull());
        JsonNode array = JsonMapperFactory.getInstance().readTree("[null]");
        assertTrue(schema.walk(array, true, context -> context.setWalkConfig(config)).getErrors().isEmpty());
        assertEquals(4, array.get(0).intValue());
    }

    @Test
    void successfulSingletonCollectsItemsAnnotation() {
        Schema schema = schema(SpecificationVersion.DRAFT_2019_09, true,
                "{\"type\":\"array\",\"items\":[{\"type\":\"integer\"},{}]}");
        Result result = schema.walk("5", InputFormat.JSON, true,
                context -> context.executionConfig(config -> config.annotationCollectionEnabled(true)
                        .annotationCollectionFilter(keyword -> true)));
        assertTrue(result.getErrors().isEmpty());
        List<Annotation> items = result.getExecutionContext().getAnnotations().asMap().values().stream()
                .flatMap(List::stream).filter(annotation -> "items".equals(annotation.getKeyword()))
                .collect(Collectors.toList());
        assertEquals(1, items.size());
        assertEquals(Boolean.TRUE, items.get(0).getValue());
    }

    @Test
    void emptyTupleUsesAdditionalItemsForSingletonWhenAcceptedByRegistry() {
        // The registry accepts empty legacy tuple schemas even though the metaschema forbids them.
        for (String additional : new String[] { "false", "{\"type\":\"integer\"}" }) {
            Schema schema = schema(SpecificationVersion.DRAFT_7, true,
                    "{\"items\":[],\"additionalItems\":" + additional + "}");
            List<Error> validation = schema.validate("\"abc\"", InputFormat.JSON);
            List<Error> walk = schema.walk("\"abc\"", InputFormat.JSON, true).getErrors();
            assertEquals(1, validation.size());
            assertEquals(1, walk.size());
            assertEquals(validation.get(0).getEvaluationPath(), walk.get(0).getEvaluationPath());
            assertEquals(validation.get(0).getInstanceLocation(), walk.get(0).getInstanceLocation());
        }
        Schema schema = schema(SpecificationVersion.DRAFT_2019_09, true,
                "{\"items\":[],\"additionalItems\":true}");
        Result result = schema.walk("5", InputFormat.JSON, true,
                context -> context.executionConfig(config -> config.annotationCollectionEnabled(true)
                        .annotationCollectionFilter(keyword -> true)));
        List<Annotation> annotations = result.getExecutionContext().getAnnotations().asMap().values().stream()
                .flatMap(List::stream).filter(annotation -> "additionalItems".equals(annotation.getKeyword()))
                .collect(Collectors.toList());
        assertEquals(1, annotations.size());
        assertEquals(Boolean.TRUE, annotations.get(0).getValue());
        assertEquals("/additionalItems", annotations.get(0).getEvaluationPath().toString());
    }

    @Test
    void recursiveSingletonRespectsConfiguredDepthLimit() {
        Schema schema = schema(SpecificationVersion.DRAFT_7, true,
                "{\"type\":\"array\",\"items\":{\"$ref\":\"#\"}}");
        assertThrows(ValidationLimitExceededException.class, () -> schema.walk("5", InputFormat.JSON, true,
                context -> context.executionConfig(config -> config.maxEvaluationDepth(1))));
    }

    static Stream<Arguments> recursiveSingletons() {
        return Stream.of(
                Arguments.of("{\"type\":[\"string\",\"array\"],\"items\":{\"$ref\":\"#\"}}", "[\"a\"]"),
                Arguments.of("{\"type\":\"array\",\"items\":{\"$ref\":\"#\"}}", "[[],{}]"),
                Arguments.of("{\"type\":\"array\",\"items\":[{\"$ref\":\"#\"}]}", "5"),
                Arguments.of("{\"items\":[],\"additionalItems\":{\"$ref\":\"#\"}}", "5"),
                Arguments.of("{\"oneOf\":[{\"type\":\"array\",\"items\":{\"$ref\":\"#\"}},{\"type\":\"string\"}]}", "5"));
    }

    @ParameterizedTest
    @MethodSource("recursiveSingletons")
    void recursiveSingletonsTerminateWithoutConfiguredLimits(String text, String input) {
        Schema schema = schema(SpecificationVersion.DRAFT_7, true, text);
        assertTrue(schema.validate(input, InputFormat.JSON).isEmpty());
        assertTrue(schema.walk(input, InputFormat.JSON, true).getErrors().isEmpty());
    }

    @Test
    void recursiveSingletonGuardDoesNotSkipSiblingValues() {
        Schema schema = schema(SpecificationVersion.DRAFT_7, true,
                "{\"type\":\"array\",\"minItems\":2,\"items\":{\"$ref\":\"#\"}}");
        List<Error> validation = schema.validate("[5,5]", InputFormat.JSON);
        List<Error> walk = schema.walk("[5,5]", InputFormat.JSON, true).getErrors();
        assertEquals(validation, walk);
        for (String path : new String[] { "/0", "/1" }) {
            assertTrue(walk.stream().anyMatch(error -> path.equals(error.getInstanceLocation().toString())));
        }
    }

    @Test
    void openApiNullableArrayDoesNotEvaluateNullAsAnItem() {
        Schema schema = SchemaRegistry.withDialect(Dialects.getOpenApi30(),
                builder -> builder.schemaRegistryConfig(SchemaRegistryConfig.builder().typeLoose(true).build()))
                .getSchema("{\"type\":\"object\",\"properties\":{\"tags\":{\"type\":\"array\",\"nullable\":true,"
                        + "\"items\":{\"type\":\"string\"},\"minItems\":2}}}");
        assertTrue(schema.validate("{\"tags\":null}", InputFormat.JSON).isEmpty());
        assertTrue(schema.walk("{\"tags\":null}", InputFormat.JSON, true).getErrors().isEmpty());
        assertEquals(2, schema.validate("{\"tags\":[null,null]}", InputFormat.JSON).size());
        assertEquals(2, schema.walk("{\"tags\":[null,null]}", InputFormat.JSON, true).getErrors().size());
    }

    @Test
    void singletonWalkSuppressesDefaultsButRealArrayItemsRetainThem() {
        String item = "{\"properties\":{\"a\":{\"default\":1},\"nested\":{\"items\":{\"default\":2}}}}";
        WalkConfig config = WalkConfig.builder().applyDefaultsStrategy(new ApplyDefaultsStrategy(true, true, true)).build();
        for (String keyword : new String[] { "\"items\":" + item, "\"items\":[" + item + "]",
                "\"items\":[],\"additionalItems\":" + item }) {
            Schema schema = schema(SpecificationVersion.DRAFT_7, true, "{" + keyword + "}");
            JsonNode original = JsonMapperFactory.getInstance().readTree("{\"b\":2,\"nested\":[null]}");
            for (boolean validate : new boolean[] { false, true }) {
                JsonNode instance = original.deepCopy();
                Result result = schema.walk(instance, validate, context -> context.setWalkConfig(config));
                assertTrue(result.getErrors().isEmpty());
                assertEquals(original, instance);
                assertSame(config, result.getExecutionContext().getWalkConfig());
            }
            JsonNode array = JsonMapperFactory.getInstance().readTree("[{\"b\":2,\"nested\":[null]}]");
            assertTrue(schema.walk(array, true, context -> context.setWalkConfig(config)).getErrors().isEmpty());
            assertEquals(1, array.get(0).get("a").intValue());
            assertEquals(2, array.get(0).get("nested").get(0).intValue());
        }
    }

    @Test
    void singletonDefaultsDoNotLeakIntoOrOutOfSiblingWalks() {
        String item = "{\"properties\":{\"a\":{\"default\":1}}}";
        Schema schema = schema(SpecificationVersion.DRAFT_7, true,
                "{\"properties\":{\"first\":{\"properties\":{\"b\":{}},\"items\":" + item
                        + "},\"second\":{\"items\":" + item + "}}}");
        JsonNode input = JsonMapperFactory.getInstance().readTree("{\"first\":{\"b\":2},\"second\":[{}]}");
        WalkConfig config = WalkConfig.builder().applyDefaultsStrategy(new ApplyDefaultsStrategy(true, true, true)).build();
        assertTrue(schema.walk(input, true, context -> context.setWalkConfig(config)).getErrors().isEmpty());
        assertEquals(JsonMapperFactory.getInstance().readTree("{\"b\":2}"), input.get("first"));
        assertEquals(1, input.get("second").get(0).get("a").intValue());
    }

    @Test
    void additionalItemsFalseReportsContainerForSingletonAndRealArray() {
        for (String tuple : new String[] { "[]", "[{}]" }) {
            Schema schema = schema(SpecificationVersion.DRAFT_7, true,
                    "{\"properties\":{\"t\":{\"items\":" + tuple + ",\"additionalItems\":false}}}");
            for (String value : "[]".equals(tuple) ? new String[] { "5", "[5]" } : new String[] { "[5,6]" }) {
                JsonNode instance = JsonMapperFactory.getInstance().readTree("{\"t\":" + value + "}");
                List<Error> validation = schema.validate(instance);
                List<Error> walk = schema.walk(instance, true).getErrors();
                assertEquals(1, validation.size());
                assertEquals(validation, walk);
                for (Error error : new Error[] { validation.get(0), walk.get(0) }) {
                    assertSame(instance.get("t"), error.getInstanceNode());
                    assertEquals("/t", error.getInstanceLocation().toString());
                    assertEquals("/properties/t/additionalItems", error.getEvaluationPath().toString());
                }
                assertTrue(schema.walk(instance, false).getErrors().isEmpty());
            }
        }
    }

    @Test
    void additionalItemsAnnotationUsesSiblingEvaluationPathAndCoversRemainingItems() {
        for (String additional : new String[] { "true", "{}" }) {
            Schema schema = schema(SpecificationVersion.DRAFT_2019_09, true,
                    "{\"items\":[{}],\"additionalItems\":" + additional + ",\"unevaluatedItems\":false}");
            for (boolean walk : new boolean[] { false, true }) {
                Result result = walk
                        ? schema.walk("[5,6]", InputFormat.JSON, true,
                                context -> context.executionConfig(config -> config.annotationCollectionEnabled(true)
                                        .annotationCollectionFilter(keyword -> true)))
                        : schema.validate("[5,6]", InputFormat.JSON, OutputFormat.RESULT,
                                context -> context.executionConfig(config -> config.annotationCollectionEnabled(true)
                                        .annotationCollectionFilter(keyword -> true)));
                assertTrue(result.getErrors().isEmpty());
                List<Annotation> annotations = result.getExecutionContext().getAnnotations().asMap().values().stream()
                        .flatMap(List::stream).filter(annotation -> "additionalItems".equals(annotation.getKeyword()))
                        .collect(Collectors.toList());
                assertEquals(1, annotations.size());
                assertEquals("/additionalItems", annotations.get(0).getEvaluationPath().toString());
                assertEquals(Boolean.TRUE, annotations.get(0).getValue());
            }
        }
    }

    @Test
    void objectFieldCountDoesNotCreatePhantomItemEvents() {
        Schema schema = schema(SpecificationVersion.DRAFT_7, true,
                "{\"items\":[{}],\"additionalItems\":{}}");
        List<WalkEvent> events = new ArrayList<>();
        WalkConfig config = WalkConfig.builder().itemWalkHandler(ItemWalkHandler.builder()
                .itemWalkListener(new WalkListener() {
                    @Override
                    public WalkFlow onWalkStart(WalkEvent event) {
                        events.add(event);
                        return WalkFlow.CONTINUE;
                    }
                    @Override
                    public void onWalkEnd(WalkEvent event, List<Error> errors) {
                    }
                }).build()).build();
        JsonNode node = JsonMapperFactory.getInstance().readTree("{\"a\":1,\"b\":2,\"c\":3}");
        assertTrue(schema.walk(node, false, context -> context.setWalkConfig(config)).getErrors().isEmpty());
        assertEquals(2, events.size()); // one tuple slot and one additional-schema placeholder
        assertEquals("/0", events.get(0).getInstanceLocation().toString());
        assertEquals("/1", events.get(1).getInstanceLocation().toString());
        assertNull(events.get(0).getInstanceNode());
        assertNull(events.get(1).getInstanceNode());
    }
    @ParameterizedTest
    @ValueSource(booleans = { true, false })
    void independentWalkInItemListenerRetainsDefaults(boolean formatted) {
        Schema outer = schema(SpecificationVersion.DRAFT_7, true,
                "{\"items\":{\"properties\":{\"outerDefault\":{\"default\":2}}}}");
        Schema independent = schema(SpecificationVersion.DRAFT_7, true,
                "{\"properties\":{\"requiredDefault\":{\"default\":1}},\"required\":[\"requiredDefault\"]}");
        ApplyDefaultsStrategy defaults = new ApplyDefaultsStrategy(true, true, true);
        for (String input : new String[] { "{}", "[{}]" }) {
            JsonNode instance = JsonMapperFactory.getInstance().readTree(input);
            JsonNode separate = JsonMapperFactory.getInstance().readTree("{}");
            WalkListener listener = new WalkListener() {
                @Override
                public WalkFlow onWalkStart(WalkEvent event) {
                    ExecutionContext context = event.getExecutionContext();
                    if (formatted) {
                        assertTrue(independent.walk(context, separate, true).getErrors().isEmpty());
                    } else {
                        independent.walk(context, separate, separate, new NodePath(PathType.JSON_POINTER), true);
                    }
                    assertEquals(1, separate.get("requiredDefault").intValue());
                    assertSame(defaults, context.getWalkConfig().getApplyDefaultsStrategy());
                    return WalkFlow.CONTINUE;
                }

                @Override
                public void onWalkEnd(WalkEvent event, List<Error> errors) {
                    assertTrue(errors.isEmpty());
                }
            };
            WalkConfig config = WalkConfig.builder().applyDefaultsStrategy(defaults)
                    .itemWalkHandler(ItemWalkHandler.builder().itemWalkListener(listener).build()).build();
            Result result = outer.walk(instance, true, context -> context.setWalkConfig(config));
            assertTrue(result.getErrors().isEmpty(), result.getErrors().toString());
            assertEquals(1, separate.get("requiredDefault").intValue());
            if (instance.isArray()) {
                assertEquals(2, instance.get(0).get("outerDefault").intValue());
            } else {
                assertEquals(JsonMapperFactory.getInstance().readTree("{}"), instance);
            }
            assertSame(config, result.getExecutionContext().getWalkConfig());
        }
    }

    @ParameterizedTest
    @EnumSource(value = SpecificationVersion.class, names = { "DRAFT_4", "DRAFT_7" })
    void booleanAdditionalItemsInvokesItemListenersAndHonorsSkip(SpecificationVersion version) {
        for (String additional : new String[] { "true", "false" }) {
            for (String input : new String[] { "5", "[1,2]" }) {
                boolean singleton = input.equals("5");
                Schema schema = schema(version, true,
                        "{\"items\":" + (singleton ? "[]" : "[{}]") + ",\"additionalItems\":" + additional + "}");
                JsonNode node = JsonMapperFactory.getInstance().readTree(input);
                int index = singleton ? 0 : 1;
                for (boolean skip : new boolean[] { false, true }) {
                    List<WalkEvent> starts = new ArrayList<>();
                    List<WalkEvent> ends = new ArrayList<>();
                    List<Error> listenerErrors = new ArrayList<>();
                    WalkListener listener = new WalkListener() {
                        @Override
                        public WalkFlow onWalkStart(WalkEvent event) {
                            if ("additionalItems".equals(event.getKeyword())) {
                                starts.add(event);
                                return skip ? WalkFlow.SKIP : WalkFlow.CONTINUE;
                            }
                            return WalkFlow.CONTINUE;
                        }

                        @Override
                        public void onWalkEnd(WalkEvent event, List<Error> errors) {
                            if ("additionalItems".equals(event.getKeyword())) {
                                ends.add(event);
                                listenerErrors.addAll(errors);
                            }
                        }
                    };
                    Result result = schema.walk(node, true, context -> context.walkConfig(config ->
                            config.itemWalkHandler(ItemWalkHandler.builder().itemWalkListener(listener).build())));
                    assertEquals(1, starts.size());
                    assertEquals(1, ends.size());
                    for (WalkEvent event : List.of(starts.get(0), ends.get(0))) {
                        assertEquals("/" + index, event.getInstanceLocation().toString());
                        assertEquals("/additionalItems", event.getEvaluationPath().toString());
                        assertSame(node, event.getRootNode());
                        assertSame(singleton ? node : node.get(index), event.getInstanceNode());
                        JsonNode eventSchema = event.getSchema().getSchemaNode();
                        if (version == SpecificationVersion.DRAFT_4) {
                            assertTrue(eventSchema.isObject());
                            assertEquals(additional.equals("false"), eventSchema.has("not"));
                        } else {
                            assertEquals(Boolean.parseBoolean(additional), eventSchema.booleanValue());
                        }
                    }
                    int expectedErrors = skip || additional.equals("true") ? 0 : 1;
                    assertEquals(expectedErrors, result.getErrors().size());
                    assertEquals(result.getErrors(), listenerErrors);
                    if (expectedErrors == 1) {
                        assertSame(node, listenerErrors.get(0).getInstanceNode());
                    }
                }
            }
        }
    }

    @ParameterizedTest
    @ValueSource(strings = { "5", "true", "null", "12345" })
    void reentrantValidationChecksSiblingEvenWhenNodesShareIdentity(String value) {
        Schema schema = schema(SpecificationVersion.DRAFT_7, true, "{\"items\":{\"type\":\"string\"}}");
        JsonNode rootNode = JsonMapperFactory.getInstance().readTree(
                "{\"a\":" + value + ",\"b\":" + value + "}");
        NodePath rootPath = new NodePath(PathType.JSON_POINTER);
        ExecutionContext context = schema.createExecutionContext();
        context.walkConfig(config -> config.itemWalkHandler(ItemWalkHandler.builder()
                .itemWalkListener(new WalkListener() {
                    @Override
                    public WalkFlow onWalkStart(WalkEvent event) {
                        if (event.getInstanceLocation().equals(rootPath.append("a").append(0))) {
                            schema.validate(event.getExecutionContext(), rootNode.get("b"), rootNode,
                                    rootPath.append("b"));
                        }
                        return WalkFlow.CONTINUE;
                    }

                    @Override
                    public void onWalkEnd(WalkEvent event, List<Error> errors) {
                    }
                }).build()));
        Result result = schema.walkAtNode(context, rootNode.get("a"), rootNode, rootPath.append("a"), true);
        assertEquals(List.of("/b/0", "/a/0"), result.getErrors().stream()
                .map(error -> error.getInstanceLocation().toString()).toList());
        assertTrue(result.getErrors().stream().allMatch(error -> "type".equals(error.getKeyword())));
    }

    @ParameterizedTest
    @ValueSource(strings = { "5", "{}", "[{}]" })
    void reentrantWalkOfSiblingRetainsDefaultsWithinSameDocument(String value) {
        Schema outer = schema(SpecificationVersion.DRAFT_7, true,
                "{\"items\":{\"properties\":{\"outerDefault\":{\"default\":2}}}}");
        Schema independent = schema(SpecificationVersion.DRAFT_7, true,
                "{\"properties\":{\"k\":{\"default\":1}},\"required\":[\"k\"]}");
        JsonNode rootNode = JsonMapperFactory.getInstance().readTree("{\"a\":" + value + ",\"c\":{}}");
        NodePath rootPath = new NodePath(PathType.JSON_POINTER);
        ApplyDefaultsStrategy defaults = new ApplyDefaultsStrategy(true, true, true);
        ExecutionContext context = outer.createExecutionContext();
        context.walkConfig(config -> config.applyDefaultsStrategy(defaults)
                .itemWalkHandler(ItemWalkHandler.builder().itemWalkListener(new WalkListener() {
                    @Override
                    public WalkFlow onWalkStart(WalkEvent event) {
                        if (event.getInstanceLocation().equals(rootPath.append("a").append(0))) {
                            independent.walk(event.getExecutionContext(), rootNode.get("c"), rootNode,
                                    rootPath.append("c"), true);
                        }
                        return WalkFlow.CONTINUE;
                    }

                    @Override
                    public void onWalkEnd(WalkEvent event, List<Error> errors) {
                    }
                }).build()));
        Result result = outer.walkAtNode(context, rootNode.get("a"), rootNode, rootPath.append("a"), true);
        assertTrue(result.getErrors().isEmpty(), result.getErrors().toString());
        assertEquals(JsonMapperFactory.getInstance().readTree("{\"k\":1}"), rootNode.get("c"));
        if (rootNode.get("a").isArray()) {
            assertEquals(2, rootNode.at("/a/0/outerDefault").intValue());
        } else {
            assertEquals(JsonMapperFactory.getInstance().readTree(value), rootNode.get("a"));
        }
        assertSame(defaults, context.getWalkConfig().getApplyDefaultsStrategy());
    }

    static Stream<Arguments> failFastItemWalks() {
        return Stream.of(
                Arguments.of("{\"items\":{\"type\":\"integer\"}}", "\"abc\"", List.of("/0"), "type"),
                Arguments.of("{\"items\":[{}],\"additionalItems\":false}", "[1,2]",
                        List.of("/0", "/1"), "additionalItems"),
                Arguments.of("{\"items\":[{\"type\":\"integer\"}]}", "\"abc\"", List.of("/0"), "type"),
                Arguments.of("{\"items\":[],\"additionalItems\":{\"type\":\"integer\"}}",
                        "\"abc\"", List.of("/0"), "type"),
                Arguments.of("{\"items\":{\"items\":{\"type\":\"integer\"}}}",
                        "\"abc\"", List.of("/0", "/0/0"), "type"));
    }

    @ParameterizedTest
    @MethodSource("failFastItemWalks")
    void failFastValidationCompletesEachStartedItemCallback(String schemaText, String input,
            List<String> expectedStarts, String expectedKeyword) {
        Schema schema = schema(SpecificationVersion.DRAFT_7, true, schemaText);
        List<String> starts = new ArrayList<>();
        List<String> ends = new ArrayList<>();
        List<Error> callbackErrors = new ArrayList<>();
        ArrayDeque<String> activePaths = new ArrayDeque<>();
        WalkListener listener = new WalkListener() {
            @Override
            public WalkFlow onWalkStart(WalkEvent event) {
                String path = event.getInstanceLocation().toString();
                starts.add(path);
                activePaths.push(path);
                return WalkFlow.CONTINUE;
            }

            @Override
            public void onWalkEnd(WalkEvent event, List<Error> errors) {
                String path = event.getInstanceLocation().toString();
                assertEquals(activePaths.pop(), path);
                ends.add(path);
                callbackErrors.addAll(errors);
                if ("additionalItems".equals(event.getKeyword())) {
                    assertEquals("/additionalItems", event.getEvaluationPath().toString());
                }
            }
        };
        Result result = schema.walk(input, InputFormat.JSON, true, context -> {
            context.executionConfig(config -> config.failFast(true));
            context.walkConfig(config -> config.itemWalkHandler(
                    ItemWalkHandler.builder().itemWalkListener(listener).build()));
        });
        assertEquals(expectedStarts, starts);
        assertEquals(starts.size(), ends.size());
        assertTrue(activePaths.isEmpty());
        assertEquals(1, result.getErrors().size());
        Error failure = result.getErrors().get(0);
        assertEquals(expectedKeyword, failure.getKeyword());
        // A nested failure is reported once to each open item, not twice to either.
        assertEquals(starts.contains("/0/0") ? List.of(failure, failure) : List.of(failure), callbackErrors);
    }

    @Test
    void failFastInReentrantItemListenerStillCompletesItemCallback() {
        Schema schema = schema(SpecificationVersion.DRAFT_7, true,
                "{\"items\":{\"type\":\"string\"}}");
        JsonNode rootNode = JsonMapperFactory.getInstance().readTree("{\"a\":5,\"b\":5}");
        NodePath rootPath = new NodePath(PathType.JSON_POINTER);
        List<String> starts = new ArrayList<>();
        List<String> ends = new ArrayList<>();
        List<Error> callbackErrors = new ArrayList<>();
        ExecutionContext context = schema.createExecutionContext();
        context.executionConfig(config -> config.failFast(true));
        context.walkConfig(config -> config.itemWalkHandler(ItemWalkHandler.builder()
                .itemWalkListener(new WalkListener() {
                    @Override
                    public WalkFlow onWalkStart(WalkEvent event) {
                        starts.add(event.getInstanceLocation().toString());
                        schema.validate(event.getExecutionContext(), rootNode.get("b"), rootNode,
                                rootPath.append("b"));
                        return WalkFlow.CONTINUE;
                    }

                    @Override
                    public void onWalkEnd(WalkEvent event, List<Error> errors) {
                        ends.add(event.getInstanceLocation().toString());
                        callbackErrors.addAll(errors);
                        // As in a successful walk, listeners can edit the error slice.
                        errors.clear();
                    }
                }).build()));
        Result result = schema.walkAtNode(context, rootNode.get("a"), rootNode, rootPath.append("a"), true);
        assertEquals(List.of("/a/0"), starts);
        assertEquals(starts, ends);
        assertEquals(1, result.getErrors().size());
        assertEquals("/b/0", result.getErrors().get(0).getInstanceLocation().toString());
        assertEquals(result.getErrors(), callbackErrors);
    }

    @ParameterizedTest
    @ValueSource(booleans = { false, true })
    void recursiveSingletonsAcrossReloadedDocuments(boolean cache) {
        String a = "https://example.com/a";
        String b = "https://example.com/b";
        for (boolean explicitIds : new boolean[] { false, true }) {
            String first = (explicitIds ? "{\"$id\":\"" + a + "\"," : "{")
                    + "\"items\":{\"$ref\":\"" + b + "\"}}";
            String second = (explicitIds ? "{\"$id\":\"" + b + "\"," : "{")
                    + "\"items\":{\"$ref\":\"" + a + "\"}}";
            SchemaRegistry registry = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_7,
                    builder -> builder.schemaCacheEnabled(cache)
                            .schemaRegistryConfig(SchemaRegistryConfig.builder().typeLoose(true)
                                    .preloadSchema(false).build())
                            .resourceLoaders(loaders -> loaders.resources(Map.of(a, first, b, second))));
            Schema schema = registry.getSchema(SchemaLocation.of(a));
            for (String input : List.of("5", "true", "null", "[5,5]")) {
                assertTrue(schema.validate(input, InputFormat.JSON).isEmpty());
                assertTrue(schema.walk(input, InputFormat.JSON, true).getErrors().isEmpty());
            }
        }
    }

    @Test
    void recursiveSingletonsAcrossReloadedFragmentTargets() {
        String a = "https://example.com/a";
        String b = "https://example.com/b";
        SchemaRegistry registry = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_7,
                builder -> builder.schemaCacheEnabled(false)
                        .schemaRegistryConfig(SchemaRegistryConfig.builder().typeLoose(true)
                                .preloadSchema(false).build())
                        .resourceLoaders(loaders -> loaders.resources(Map.of(
                                a, "{\"definitions\":{\"loop\":{\"items\":{\"$ref\":\"" + b + "#/definitions/loop\"}}}}",
                                b, "{\"definitions\":{\"loop\":{\"items\":{\"$ref\":\"" + a + "#/definitions/loop\"}}}}"))));
        Schema schema = registry.getSchema(SchemaLocation.of(a + "#/definitions/loop"));
        assertTrue(schema.validate("5", InputFormat.JSON).isEmpty());
        assertTrue(schema.walk("5", InputFormat.JSON, true).getErrors().isEmpty());
    }

    @ParameterizedTest
    @ValueSource(booleans = { false, true })
    void identicalAnonymousSchemasRemainIndependentDuringSingletonDescent(boolean sharedNode) {
        SchemaRegistry registry = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_7,
                builder -> builder.schemaRegistryConfig(SchemaRegistryConfig.builder().typeLoose(true).build()));
        String text = "{\"items\":{\"type\":\"string\"}}";
        Schema outer = registry.getSchema(text);
        Schema independent = sharedNode ? registry.getSchema(outer.getSchemaNode()) : registry.getSchema(text);
        assertEquals(outer.getSchemaLocation(), independent.getSchemaLocation());
        assertEquals(outer.getSchemaNode(), independent.getSchemaNode());
        Result result = outer.walk("5", InputFormat.JSON, true,
                context -> context.walkConfig(config -> config.itemWalkHandler(ItemWalkHandler.builder()
                        .itemWalkListener(new WalkListener() {
                            @Override
                            public WalkFlow onWalkStart(WalkEvent event) {
                                independent.validate(event.getExecutionContext(), event.getInstanceNode(),
                                        event.getRootNode(), event.getInstanceLocation());
                                return WalkFlow.CONTINUE;
                            }

                            @Override
                            public void onWalkEnd(WalkEvent event, List<Error> errors) {
                            }
                        }).build())));
        assertEquals(List.of("/0/0", "/0"), result.getErrors().stream()
                .map(error -> error.getInstanceLocation().toString()).toList());
    }

    @ParameterizedTest
    @ValueSource(ints = { 0, 1, 2 })
    void failFastDuringStartCompletesOnlyStartedListeners(int failingListener) {
        Schema schema = schema(SpecificationVersion.DRAFT_7, true, "{\"items\":{}}");
        Schema assertion = schema(SpecificationVersion.DRAFT_7, true, "{\"const\":2}");
        List<String> calls = new ArrayList<>();
        ItemWalkHandler.Builder handler = ItemWalkHandler.builder();
        for (int i = 0; i < 3; i++) {
            int index = i;
            handler.itemWalkListener(new WalkListener() {
                @Override
                public WalkFlow onWalkStart(WalkEvent event) {
                    calls.add("start " + index);
                    if (index == failingListener) {
                        assertion.validate(event.getExecutionContext(), event.getInstanceNode(),
                                event.getRootNode(), event.getInstanceLocation());
                    }
                    return WalkFlow.CONTINUE;
                }

                @Override
                public void onWalkEnd(WalkEvent event, List<Error> errors) {
                    calls.add("end " + index);
                    assertEquals("const", errors.get(0).getKeyword());
                }
            });
        }
        Result result = schema.walk("5", InputFormat.JSON, true, context -> {
            context.executionConfig(config -> config.failFast(true));
            context.walkConfig(config -> config.itemWalkHandler(handler.build()));
        });
        List<String> expected = new ArrayList<>();
        for (int i = 0; i <= failingListener; i++) {
            expected.add("start " + i);
        }
        for (int i = 0; i <= failingListener; i++) {
            expected.add("end " + i);
        }
        assertEquals(expected, calls);
        assertEquals(1, result.getErrors().size());
        assertEquals("const", result.getErrors().get(0).getKeyword());
    }

    @ParameterizedTest
    @ValueSource(booleans = { false, true })
    void failFastDuringEndPreservesFirstFailureAndCompletesOtherListeners(boolean invalidItem) {
        Schema schema = schema(SpecificationVersion.DRAFT_7, true,
                invalidItem ? "{\"items\":{\"type\":\"string\"}}" : "{\"items\":{}}");
        Schema assertion = schema(SpecificationVersion.DRAFT_7, true, "{\"const\":2}");
        List<String> calls = new ArrayList<>();
        List<String> lastErrors = new ArrayList<>();
        ItemWalkHandler handler = ItemWalkHandler.builder()
                .itemWalkListener(new WalkListener() {
                    @Override
                    public WalkFlow onWalkStart(WalkEvent event) {
                        calls.add("start 0");
                        return WalkFlow.CONTINUE;
                    }

                    @Override
                    public void onWalkEnd(WalkEvent event, List<Error> errors) {
                        calls.add("end 0");
                        assertion.validate(event.getExecutionContext(), event.getInstanceNode(),
                                event.getRootNode(), event.getInstanceLocation());
                    }
                })
                .itemWalkListener(new WalkListener() {
                    @Override
                    public WalkFlow onWalkStart(WalkEvent event) {
                        calls.add("start 1");
                        return WalkFlow.CONTINUE;
                    }

                    @Override
                    public void onWalkEnd(WalkEvent event, List<Error> errors) {
                        calls.add("end 1");
                        lastErrors.addAll(errors.stream().map(Error::getKeyword).toList());
                    }
                }).build();
        Result result = schema.walk("[1]", InputFormat.JSON, true, context -> {
            context.executionConfig(config -> config.failFast(true));
            context.walkConfig(config -> config.itemWalkHandler(handler));
        });
        String first = invalidItem ? "type" : "const";
        assertEquals(List.of("start 0", "start 1", "end 0", "end 1"), calls);
        assertEquals(List.of(first), lastErrors);
        assertEquals(1, result.getErrors().size());
        assertEquals(first, result.getErrors().get(0).getKeyword());
    }

    @Test
    void nestedItemStartFailureKeepsOuterAndInnerListenerCountsSeparate() {
        Schema schema = schema(SpecificationVersion.DRAFT_7, true,
                "{\"items\":{\"items\":{}}}");
        Schema assertion = schema(SpecificationVersion.DRAFT_7, true, "{\"const\":2}");
        List<String> calls = new ArrayList<>();
        ItemWalkHandler.Builder handler = ItemWalkHandler.builder();
        for (int i = 0; i < 2; i++) {
            int index = i;
            handler.itemWalkListener(new WalkListener() {
                @Override
                public WalkFlow onWalkStart(WalkEvent event) {
                    String path = event.getInstanceLocation().toString();
                    calls.add("start " + index + " " + path);
                    if (index == 0 && "/0/0".equals(path)) {
                        assertion.validate(event.getExecutionContext(), event.getInstanceNode(),
                                event.getRootNode(), event.getInstanceLocation());
                    }
                    return WalkFlow.CONTINUE;
                }

                @Override
                public void onWalkEnd(WalkEvent event, List<Error> errors) {
                    calls.add("end " + index + " " + event.getInstanceLocation());
                    assertEquals("const", errors.get(0).getKeyword());
                }
            });
        }
        ItemWalkHandler shared = handler.build();
        for (int iteration = 0; iteration < 2; iteration++) {
            calls.clear();
            Result result = schema.walk("5", InputFormat.JSON, true, context -> {
                context.executionConfig(config -> config.failFast(true));
                context.walkConfig(config -> config.itemWalkHandler(shared));
            });
            assertEquals(List.of("start 0 /0", "start 1 /0", "start 0 /0/0",
                    "end 0 /0/0", "end 0 /0", "end 1 /0"), calls);
            assertEquals(1, result.getErrors().size());
            assertEquals("/0/0", result.getErrors().get(0).getInstanceLocation().toString());
        }
    }

    @Test
    void customItemHandlerOverridesRemainInUse() {
        Schema schema = schema(SpecificationVersion.DRAFT_7, true, "{\"items\":{\"type\":\"string\"}}");
        Schema assertion = schema(SpecificationVersion.DRAFT_7, true, "{\"const\":2}");
        List<String> calls = new ArrayList<>();
        ItemWalkHandler handler = new ItemWalkHandler(List.of()) {
            @Override
            public boolean preWalk(ExecutionContext context, String keyword, JsonNode node, JsonNode root,
                    NodePath path, Schema child, KeywordValidator validator) {
                calls.add("start");
                return true;
            }

            @Override
            public void postWalk(ExecutionContext context, String keyword, JsonNode node, JsonNode root,
                    NodePath path, Schema child, KeywordValidator validator, List<Error> errors) {
                calls.add("end");
                assertion.validate(context, node, root, path);
            }
        };
        Result result = schema.walk("[1]", InputFormat.JSON, true, context -> {
            context.executionConfig(config -> config.failFast(true));
            context.walkConfig(config -> config.itemWalkHandler(handler));
        });
        assertEquals(List.of("start", "end"), calls);
        assertEquals(1, result.getErrors().size());
        assertEquals("type", result.getErrors().get(0).getKeyword());
    }

    @Test
    void itemHandlerWithNoListenerListStillWorks() {
        Schema schema = schema(SpecificationVersion.DRAFT_7, true, "{\"items\":{}}");
        assertTrue(schema.walk("5", InputFormat.JSON, true, context -> context.walkConfig(
                config -> config.itemWalkHandler(new ItemWalkHandler(null)))).getErrors().isEmpty());
    }

    @Test
    void abortSkipsUnstartedItemListeners() {
        Schema schema = schema(SpecificationVersion.DRAFT_7, true, "{\"items\":false}");
        List<String> calls = new ArrayList<>();
        ItemWalkHandler handler = ItemWalkHandler.builder().itemWalkListener(new WalkListener() {
            @Override
            public WalkFlow onWalkStart(WalkEvent event) {
                calls.add("start 0");
                return WalkFlow.ABORT;
            }

            @Override
            public void onWalkEnd(WalkEvent event, List<Error> errors) {
                calls.add("end 0");
            }
        }).itemWalkListener(new WalkListener() {
            @Override
            public WalkFlow onWalkStart(WalkEvent event) {
                calls.add("start 1");
                return WalkFlow.CONTINUE;
            }

            @Override
            public void onWalkEnd(WalkEvent event, List<Error> errors) {
                calls.add("end 1");
            }
        }).build();
        assertTrue(schema.walk("5", InputFormat.JSON, true,
                context -> context.walkConfig(config -> config.itemWalkHandler(handler))).getErrors().isEmpty());
        assertEquals(List.of("start 0", "end 0"), calls);
    }

    @ParameterizedTest
    @ValueSource(booleans = { false, true })
    void recursiveSingletonsWithRecreatedDialectInstances(boolean cache) {
        String a = "https://example.com/recreated-a";
        String b = "https://example.com/recreated-b";
        String dialectId = Dialects.getDraft7().getId();
        SchemaRegistry registry = SchemaRegistry.builder().defaultDialectId(dialectId)
                .dialectRegistry(new BasicDialectRegistry(id -> Dialect.builder(Dialects.getDraft7()).build()))
                .schemaCacheEnabled(cache)
                .schemaRegistryConfig(SchemaRegistryConfig.builder().typeLoose(true).preloadSchema(false).build())
                .resourceLoaders(loaders -> loaders.resources(Map.of(
                        a, "{\"items\":{\"$ref\":\"" + b + "\"}}",
                        b, "{\"items\":{\"$ref\":\"" + a + "\"}}")))
                .build();
        Schema schema = registry.getSchema(SchemaLocation.of(a));
        for (String input : List.of("5", "true", "[5,5]")) {
            assertTrue(schema.validate(input, InputFormat.JSON).isEmpty());
            assertTrue(schema.walk(input, InputFormat.JSON, true).getErrors().isEmpty());
        }
    }

    @ParameterizedTest
    @ValueSource(booleans = { false, true })
    void laterListenersCanReadItemErrorsAfterReentrantNonFailFastValidation(boolean invalidItem) {
        Schema schema = schema(SpecificationVersion.DRAFT_7, true,
                invalidItem ? "{\"items\":{\"type\":\"string\"}}" : "{\"items\":{}}");
        Schema assertion = schema(SpecificationVersion.DRAFT_7, true, "{\"const\":2}");
        List<List<String>> received = new ArrayList<>();
        ItemWalkHandler.Builder handler = ItemWalkHandler.builder();
        for (int i = 0; i < 3; i++) {
            int index = i;
            handler.itemWalkListener(new WalkListener() {
                @Override
                public WalkFlow onWalkStart(WalkEvent event) {
                    return WalkFlow.CONTINUE;
                }

                @Override
                public void onWalkEnd(WalkEvent event, List<Error> errors) {
                    received.add(errors.stream().map(Error::getKeyword).toList());
                    if (index == 0) {
                        assertion.validate(event.getExecutionContext(), event.getInstanceNode(),
                                event.getRootNode(), event.getInstanceLocation());
                    }
                }
            });
        }
        Result result = schema.walk("[1]", InputFormat.JSON, true,
                context -> context.walkConfig(config -> config.itemWalkHandler(handler.build())));
        List<String> original = invalidItem ? List.of("type") : List.of();
        assertEquals(List.of(original, original, original), received);
        assertEquals(invalidItem ? List.of("type", "const") : List.of("const"),
                result.getErrors().stream().map(Error::getKeyword).toList());
    }

    @Test
    void listenerEditsToLiveErrorSliceRemainVisibleToLaterListeners() {
        Schema schema = schema(SpecificationVersion.DRAFT_7, true, "{\"items\":{\"type\":\"string\"}}");
        List<Integer> counts = new ArrayList<>();
        ItemWalkHandler handler = ItemWalkHandler.builder()
                .itemWalkListener(new WalkListener() {
                    @Override
                    public WalkFlow onWalkStart(WalkEvent event) {
                        return WalkFlow.CONTINUE;
                    }

                    @Override
                    public void onWalkEnd(WalkEvent event, List<Error> errors) {
                        counts.add(errors.size());
                        errors.clear();
                    }
                })
                .itemWalkListener(new WalkListener() {
                    @Override
                    public WalkFlow onWalkStart(WalkEvent event) {
                        return WalkFlow.CONTINUE;
                    }

                    @Override
                    public void onWalkEnd(WalkEvent event, List<Error> errors) {
                        counts.add(errors.size());
                    }
                }).build();
        Result result = schema.walk("[1]", InputFormat.JSON, true,
                context -> context.walkConfig(config -> config.itemWalkHandler(handler)));
        assertEquals(List.of(1, 0), counts);
        assertTrue(result.getErrors().isEmpty());
    }

    @ParameterizedTest
    @MethodSource("customAdditionalItemsDialects")
    void booleanAdditionalItemsInMinimalCustomDialects(SpecificationVersion version, boolean allowed) {
        Dialect.Builder builder = Dialect.builder("urn:test:minimal-additional-items")
                .keyword(KeywordType.ITEMS_LEGACY).keyword(new NonValidationKeyword("additionalItems"))
                .unknownKeywordFactory(DisallowUnknownKeywordFactory.getInstance());
        if (version != null) {
            builder.specificationVersion(version);
        }
        Dialect dialect = builder.build();
        Schema schema = SchemaRegistry.withDialect(dialect, config -> config.schemaRegistryConfig(
                SchemaRegistryConfig.builder().typeLoose(true).build()))
                .getSchema("{\"items\":[{}],\"additionalItems\":" + allowed + "}");
        assertTrue(schema.validate("[1]", InputFormat.JSON).isEmpty());
        assertEquals(allowed ? 0 : 1, schema.validate("[1,2]", InputFormat.JSON).size());
        assertEquals(schema.validate("[1,2]", InputFormat.JSON), schema.walk("[1,2]", InputFormat.JSON, true).getErrors());
        List<String> starts = new ArrayList<>();
        List<String> ends = new ArrayList<>();
        Result result = schema.walk("[1,2]", InputFormat.JSON, true, context -> context.walkConfig(
                config -> config.itemWalkHandler(ItemWalkHandler.builder().itemWalkListener(new WalkListener() {
                    @Override
                    public WalkFlow onWalkStart(WalkEvent event) {
                        starts.add(event.getKeyword());
                        return "additionalItems".equals(event.getKeyword()) ? WalkFlow.SKIP : WalkFlow.CONTINUE;
                    }

                    @Override
                    public void onWalkEnd(WalkEvent event, List<Error> errors) {
                        ends.add(event.getKeyword());
                    }
                }).build())));
        assertTrue(result.getErrors().isEmpty());
        assertEquals(List.of("items", "additionalItems"), starts);
        assertEquals(starts, ends);
    }

    static Stream<Arguments> customAdditionalItemsDialects() {
        return Stream.of(null, SpecificationVersion.DRAFT_4, SpecificationVersion.DRAFT_7)
                .flatMap(version -> Stream.of(Arguments.of(version, false), Arguments.of(version, true)));
    }

    @Test
    void unversionedDialectDoesNotAssumeFloatingPointIntegerAlternative() {
        Dialect dialect = Dialect.builder("urn:test:unversioned-union")
                .keyword(KeywordType.TYPE).keyword(KeywordType.ITEMS_LEGACY)
                .keyword(KeywordType.MIN_ITEMS).keyword(KeywordType.MAX_ITEMS).build();
        SchemaRegistry registry = SchemaRegistry.withDialect(dialect, config -> config.schemaRegistryConfig(
                SchemaRegistryConfig.builder().typeLoose(true).build()));
        Schema schema = registry.getSchema("{\"type\":[\"array\",\"integer\"],\"items\":{}}");
        for (String input : List.of("1", "1.0", "1.5", "[1]")) {
            assertTrue(schema.validate(input, InputFormat.JSON).isEmpty());
            assertTrue(schema.walk(input, InputFormat.JSON, true).getErrors().isEmpty());
        }
        Schema constrained = registry.getSchema("{\"type\":[\"array\",\"integer\"],\"items\":{\"type\":\"string\"},\"minItems\":2}");
        assertTrue(constrained.validate("1", InputFormat.JSON).isEmpty());
        assertTrue(constrained.walk("1", InputFormat.JSON, true).getErrors().isEmpty());
        assertEquals(2, constrained.validate("1.0", InputFormat.JSON).size());
        assertEquals(constrained.validate("1.0", InputFormat.JSON),
                constrained.walk("1.0", InputFormat.JSON, true).getErrors());
    }

    @ParameterizedTest
    @ValueSource(strings = { "\"items\":{\"type\":\"string\"}", "\"prefixItems\":[{\"type\":\"string\"}]" })
    void mixedDialectFailFastBalancesNestedItemCallbacks(String keyword) {
        String uri = "https://example.com/modern";
        SchemaRegistry registry = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_7,
                builder -> builder.schemaRegistryConfig(SchemaRegistryConfig.builder().typeLoose(true).build())
                        .resourceLoaders(loaders -> loaders.resources(Map.of(uri,
                                "{\"$schema\":\"https://json-schema.org/draft/2020-12/schema\"," + keyword + "}"))));
        Schema schema = registry.getSchema("{\"items\":{\"properties\":{\"x\":{\"$ref\":\"" + uri + "\"}}}}");
        for (String input : List.of("{\"x\":[1]}", "[{\"x\":[1]}]")) {
            List<String> calls = new ArrayList<>();
            List<List<String>> diagnostics = new ArrayList<>();
            Result result = schema.walk(input, InputFormat.JSON, true, context -> {
                context.executionConfig(config -> config.failFast(true));
                context.walkConfig(config -> config.itemWalkHandler(ItemWalkHandler.builder()
                        .itemWalkListener(new WalkListener() {
                            @Override
                            public WalkFlow onWalkStart(WalkEvent event) {
                                calls.add("start " + event.getInstanceLocation());
                                return WalkFlow.CONTINUE;
                            }

                            @Override
                            public void onWalkEnd(WalkEvent event, List<Error> errors) {
                                calls.add("end " + event.getInstanceLocation());
                                diagnostics.add(errors.stream().map(Error::getKeyword).toList());
                            }
                        }).build()));
            });
            assertEquals(List.of("start /0", "start /0/x/0", "end /0/x/0", "end /0"), calls);
            assertEquals(List.of(List.of("type"), List.of("type")), diagnostics);
            assertEquals(1, result.getErrors().size());
            assertEquals("type", result.getErrors().get(0).getKeyword());
        }
    }

    @ParameterizedTest
    @ValueSource(booleans = { false, true })
    void parentItemDoesNotReceiveSuppressedCleanupErrors(boolean initialFailure) {
        Schema schema = schema(SpecificationVersion.DRAFT_7, true, initialFailure
                ? "{\"items\":{\"items\":{\"type\":\"string\"}}}"
                : "{\"items\":{\"items\":{}}}");
        Schema firstCleanup = schema(SpecificationVersion.DRAFT_7, true, "{\"const\":2}");
        Schema secondCleanup = schema(SpecificationVersion.DRAFT_7, true, "{\"enum\":[3]}");
        List<String> parentErrors = new ArrayList<>();
        List<String> childErrors = new ArrayList<>();
        ItemWalkHandler handler = ItemWalkHandler.builder()
                .itemWalkListener(new WalkListener() {
                    @Override
                    public WalkFlow onWalkStart(WalkEvent event) {
                        return WalkFlow.CONTINUE;
                    }

                    @Override
                    public void onWalkEnd(WalkEvent event, List<Error> errors) {
                        if ("/0/0".equals(event.getInstanceLocation().toString())) {
                            firstCleanup.validate(event.getExecutionContext(), event.getInstanceNode(),
                                    event.getRootNode(), event.getInstanceLocation());
                        }
                    }
                }).itemWalkListener(new WalkListener() {
                    @Override
                    public WalkFlow onWalkStart(WalkEvent event) {
                        return WalkFlow.CONTINUE;
                    }

                    @Override
                    public void onWalkEnd(WalkEvent event, List<Error> errors) {
                        if ("/0/0".equals(event.getInstanceLocation().toString())) {
                            childErrors.addAll(errors.stream().map(Error::getKeyword).toList());
                            secondCleanup.validate(event.getExecutionContext(), event.getInstanceNode(),
                                    event.getRootNode(), event.getInstanceLocation());
                        } else {
                            parentErrors.addAll(errors.stream().map(Error::getKeyword).toList());
                        }
                    }
                }).build();
        Result result = schema.walk("[[1]]", InputFormat.JSON, true, context -> {
            context.executionConfig(config -> config.failFast(true));
            context.walkConfig(config -> config.itemWalkHandler(handler));
        });
        String first = initialFailure ? "type" : "const";
        assertEquals(List.of(first), childErrors);
        assertEquals(List.of(first), parentErrors);
        assertEquals(List.of(first), result.getErrors().stream().map(Error::getKeyword).toList());
    }

    @ParameterizedTest
    @ValueSource(booleans = { false, true })
    void listenerEditsSurviveNestedValidationThatChangesBackingList(boolean clearBeforeNested) {
        Schema schema = schema(SpecificationVersion.DRAFT_7, true, "{\"items\":{\"type\":\"string\"}}");
        Schema assertion = schema(SpecificationVersion.DRAFT_7, true, "{\"const\":2}");
        List<List<String>> observed = new ArrayList<>();
        ItemWalkHandler handler = ItemWalkHandler.builder()
                .itemWalkListener(new WalkListener() {
                    @Override
                    public WalkFlow onWalkStart(WalkEvent event) {
                        return WalkFlow.CONTINUE;
                    }

                    @Override
                    public void onWalkEnd(WalkEvent event, List<Error> errors) {
                        if (clearBeforeNested) {
                            errors.clear();
                        }
                        assertion.validate(event.getExecutionContext(), event.getInstanceNode(),
                                event.getRootNode(), event.getInstanceLocation());
                        observed.add(errors.stream().map(Error::getKeyword).toList());
                        if (!clearBeforeNested) {
                            errors.clear();
                        }
                    }
                })
                .itemWalkListener(new WalkListener() {
                    @Override
                    public WalkFlow onWalkStart(WalkEvent event) {
                        return WalkFlow.CONTINUE;
                    }

                    @Override
                    public void onWalkEnd(WalkEvent event, List<Error> errors) {
                        observed.add(errors.stream().map(Error::getKeyword).toList());
                    }
                }).build();
        Result result = schema.walk("[1]", InputFormat.JSON, true,
                context -> context.walkConfig(config -> config.itemWalkHandler(handler)));
        assertEquals(List.of(clearBeforeNested ? List.of() : List.of("type"), List.of()), observed);
        assertEquals(List.of("const"), result.getErrors().stream().map(Error::getKeyword).toList());
    }

    @Test
    void clearedPrimaryFailureIsStillPropagatedWhenCleanupAlsoFails() {
        Schema schema = schema(SpecificationVersion.DRAFT_7, true,
                "{\"items\":{\"items\":{\"type\":\"string\"}}}");
        Schema assertion = schema(SpecificationVersion.DRAFT_7, true, "{\"const\":2}");
        List<List<String>> observed = new ArrayList<>();
        ItemWalkHandler handler = ItemWalkHandler.builder().itemWalkListener(new WalkListener() {
            @Override
            public WalkFlow onWalkStart(WalkEvent event) {
                return WalkFlow.CONTINUE;
            }

            @Override
            public void onWalkEnd(WalkEvent event, List<Error> errors) {
                if ("/0/0".equals(event.getInstanceLocation().toString())) {
                    errors.clear();
                    assertion.validate(event.getExecutionContext(), event.getInstanceNode(),
                            event.getRootNode(), event.getInstanceLocation());
                }
            }
        }).itemWalkListener(new WalkListener() {
            @Override
            public WalkFlow onWalkStart(WalkEvent event) {
                return WalkFlow.CONTINUE;
            }

            @Override
            public void onWalkEnd(WalkEvent event, List<Error> errors) {
                observed.add(errors.stream().map(Error::getKeyword).toList());
            }
        }).build();
        Result result = schema.walk("[[1]]", InputFormat.JSON, true, context -> {
            context.executionConfig(config -> config.failFast(true));
            context.walkConfig(config -> config.itemWalkHandler(handler));
        });
        assertEquals(List.of(List.of(), List.of("type")), observed);
        assertEquals(List.of("type"), result.getErrors().stream().map(Error::getKeyword).toList());
    }

    @Test
    void evaluationLimitDuringCleanupIsNotSwallowedByFailFastHandling() {
        Schema schema = schema(SpecificationVersion.DRAFT_7, true, "{\"items\":{\"type\":\"string\"}}");
        Schema assertion = schema(SpecificationVersion.DRAFT_7, true, "{\"const\":2}");
        assertThrows(ValidationLimitExceededException.class, () -> schema.walk("[1]", InputFormat.JSON, true,
                context -> {
                    context.executionConfig(config -> config.failFast(true).maxErrors(1));
                    context.walkConfig(config -> config.itemWalkHandler(ItemWalkHandler.builder()
                            .itemWalkListener(new WalkListener() {
                                @Override
                                public WalkFlow onWalkStart(WalkEvent event) {
                                    return WalkFlow.CONTINUE;
                                }

                                @Override
                                public void onWalkEnd(WalkEvent event, List<Error> errors) {
                                    assertion.validate(event.getExecutionContext(), event.getInstanceNode(),
                                            event.getRootNode(), event.getInstanceLocation());
                                }
                            }).build()));
                }));
    }
    @ParameterizedTest
    @ValueSource(strings = { "items", "prefixItems", "legacy", "eventFactory" })
    void inheritedItemHandlersCompleteOnlyStartedListeners(String keyword) {
        SpecificationVersion draft = keyword.equals("legacy") || keyword.equals("eventFactory") ? SpecificationVersion.DRAFT_7
                : SpecificationVersion.DRAFT_2020_12;
        String text = keyword.equals("prefixItems") ? "{\"prefixItems\":[{}]}" : "{\"items\":{}}";
        Schema schema = schema(draft, true, text);
        Schema assertion = schema(draft, true, "{\"const\":2}");
        List<String> calls = new ArrayList<>();
        List<WalkListener> listeners = new ArrayList<>();
        for (int i = 0; i < 2; i++) {
            int index = i;
            listeners.add(new WalkListener() {
                @Override
                public WalkFlow onWalkStart(WalkEvent event) {
                    calls.add("start " + index);
                    if (index == 0) {
                        assertion.validate(event.getExecutionContext(), event.getInstanceNode(),
                                event.getRootNode(), event.getInstanceLocation());
                    }
                    return WalkFlow.CONTINUE;
                }

                @Override
                public void onWalkEnd(WalkEvent event, List<Error> errors) {
                    calls.add("end " + index);
                }
            });
        }
        AtomicInteger events = new AtomicInteger();
        ItemWalkHandler handler = keyword.equals("eventFactory") ? new ItemWalkHandler(listeners) {
            @Override
            protected WalkEvent constructWalkEvent(ExecutionContext context, String keyword, JsonNode node,
                    JsonNode root, NodePath path, Schema item, KeywordValidator validator) {
                events.incrementAndGet();
                return super.constructWalkEvent(context, keyword, node, root, path, item, validator);
            }
        } : new ItemWalkHandler(listeners) {};
        Result result = schema.walk("[1]", InputFormat.JSON, true, context -> {
            context.executionConfig(config -> config.failFast(true));
            context.walkConfig(config -> config.itemWalkHandler(handler));
        });
        assertEquals(List.of("start 0", "end 0"), calls);
        assertEquals(List.of("const"), result.getErrors().stream().map(Error::getKeyword).toList());
        assertEquals(keyword.equals("eventFactory") ? 2 : 0, events.get());
    }

    @Test
    void inheritedHandlerStillHonorsOverriddenListenerDispatch() {
        Schema schema = schema(SpecificationVersion.DRAFT_7, false, "{\"items\":{}}");
        List<String> calls = new ArrayList<>();
        ItemWalkHandler handler = new ItemWalkHandler(List.of()) {
            @Override
            protected boolean runPreWalkListeners(List<WalkListener> listeners, WalkEvent event) {
                calls.add("pre");
                return true;
            }

            @Override
            protected void runPostWalkListeners(List<WalkListener> listeners, WalkEvent event, List<Error> errors) {
                calls.add("post");
            }
        };
        assertTrue(schema.walk("[1]", InputFormat.JSON, true,
                context -> context.walkConfig(config -> config.itemWalkHandler(handler))).getErrors().isEmpty());
        assertEquals(List.of("pre", "post"), calls);
    }

    @ParameterizedTest
    @ValueSource(booleans = { false, true })
    void startedListenersRemainPairedWhenRegistrationChanges(boolean inherited) {
        Schema schema = schema(SpecificationVersion.DRAFT_7, false, "{\"items\":{}}");
        List<String> calls = new ArrayList<>();
        List<WalkListener> listeners = new CopyOnWriteArrayList<>();
        for (int i = 0; i < 2; i++) {
            int index = i;
            listeners.add(new WalkListener() {
                @Override
                public WalkFlow onWalkStart(WalkEvent event) {
                    calls.add("start " + index);
                    return WalkFlow.CONTINUE;
                }

                @Override
                public void onWalkEnd(WalkEvent event, List<Error> errors) {
                    calls.add("end " + index);
                    if (index == 0) {
                        listeners.remove(this);
                    }
                }
            });
        }
        ItemWalkHandler handler = inherited ? new ItemWalkHandler(listeners) {} : new ItemWalkHandler(listeners);
        assertTrue(schema.walk("[1,2]", InputFormat.JSON, true,
                context -> context.walkConfig(config -> config.itemWalkHandler(handler))).getErrors().isEmpty());
        assertEquals(List.of("start 0", "start 1", "end 0", "end 1", "start 1", "end 1"), calls);
    }

    private static final class CountingErrors extends ArrayList<Error> {
        int reads;

        @Override
        public Error get(int index) {
            reads++;
            return super.get(index);
        }
    }

    @ParameterizedTest
    @ValueSource(strings = { "removeIf", "removeIfReentrant", "removeAll", "retainAll" })
    void bulkFilteringKeepsItemDiagnosticsAndUnrelatedErrors(String operation) {
        int count = 2000;
        Schema schema = schema(SpecificationVersion.DRAFT_7, false,
                "{\"items\":{\"items\":{\"type\":\"string\"}}}");
        Schema assertion = schema(SpecificationVersion.DRAFT_7, false, "{\"const\":2}");
        CountingErrors backing = new CountingErrors();
        List<Error> kept = new ArrayList<>();
        ItemWalkHandler handler = ItemWalkHandler.builder().itemWalkListener(new WalkListener() {
            @Override
            public WalkFlow onWalkStart(WalkEvent event) {
                return WalkFlow.CONTINUE;
            }

            @Override
            public void onWalkEnd(WalkEvent event, List<Error> errors) {
                if (!"/0".equals(event.getInstanceLocation().toString())) {
                    return;
                }
                assertEquals(count, errors.size());
                List<Error> removed = new ArrayList<>();
                for (int i = 0; i < count; i++) {
                    (i % 2 == 0 ? removed : kept).add(errors.get(i));
                }
                // Append an unrelated error while retaining the item-local view.
                if (!operation.equals("removeIfReentrant")) {
                    assertion.validate(event.getExecutionContext(), event.getInstanceNode(),
                            event.getRootNode(), event.getInstanceLocation());
                }
                backing.reads = 0;
                AtomicInteger next = new AtomicInteger();
                switch (operation) {
                    case "removeIf": assertTrue(errors.removeIf(error -> next.getAndIncrement() % 2 == 0)); break;
                    case "removeIfReentrant":
                        assertTrue(errors.removeIf(error -> {
                            int index = next.getAndIncrement();
                            if (index == 0) {
                                assertion.validate(event.getExecutionContext(), event.getInstanceNode(),
                                        event.getRootNode(), event.getInstanceLocation());
                            }
                            return index % 2 == 0;
                        }));
                        break;
                    case "removeAll": assertTrue(errors.removeAll(removed)); break;
                    case "retainAll": assertTrue(errors.retainAll(kept)); break;
                    default: throw new AssertionError(operation);
                }
                // Count backing-list reads, rather than asserting a wall-clock time.
                assertTrue(backing.reads <= count * 2, "Attachment checks must be linear: " + backing.reads);
                assertEquals(kept, errors);
            }
        }).itemWalkListener(new WalkListener() {
            @Override
            public WalkFlow onWalkStart(WalkEvent event) {
                return WalkFlow.CONTINUE;
            }

            @Override
            public void onWalkEnd(WalkEvent event, List<Error> errors) {
                if ("/0".equals(event.getInstanceLocation().toString())) {
                    assertEquals(kept, errors);
                }
            }
        }).build();
        String input = "[[" + "1,".repeat(count - 1) + "1]]";
        Result result = schema.walk(input, InputFormat.JSON, true, context -> {
            context.setErrors(backing);
            context.walkConfig(config -> config.itemWalkHandler(handler));
        });
        assertEquals(count / 2 + 1, result.getErrors().size());
        assertEquals(kept, result.getErrors().subList(0, count / 2));
        assertEquals("const", result.getErrors().get(count / 2).getKeyword());
    }

}
