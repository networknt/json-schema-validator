/*
 * Copyright (c) 2016 Network New Technologies Inc.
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

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.networknt.schema.output.OutputUnit;
import com.networknt.schema.regex.JoniRegularExpressionFactory;
import com.networknt.schema.serialization.JsonMapperFactory;
import com.networknt.schema.walk.ApplyDefaultsStrategy;
import com.networknt.schema.walk.KeywordWalkHandler;
import com.networknt.schema.walk.WalkEvent;
import com.networknt.schema.walk.WalkFlow;
import com.networknt.schema.walk.WalkListener;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Created by steve on 22/10/16.
 */
class PatternPropertiesValidatorTest extends BaseJsonSchemaValidatorTest {

    @Test
    void testInvalidPatternPropertiesValidator() throws Exception {
        Assertions.assertThrows(SchemaException.class, () -> {
            SchemaRegistry factory = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_4);
            Schema schema = factory.getSchema("{\"patternProperties\":6}");

            JsonNode node = getJsonNodeFromStringContent("");
            List<Error> errors = schema.validate(node);
            Assertions.assertEquals(errors.size(), 0);
        });
    }

    @Test
    void testInvalidPatternPropertiesValidatorECMA262() throws Exception {
        Assertions.assertThrows(SchemaException.class, () -> {
            SchemaRegistryConfig config = SchemaRegistryConfig.builder()
                    .regularExpressionFactory(JoniRegularExpressionFactory.getInstance())
                    .build();
            SchemaRegistry factory = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_4, builder -> builder.schemaRegistryConfig(config));
            Schema schema = factory.getSchema("{\"patternProperties\":6}");

            JsonNode node = getJsonNodeFromStringContent("");
            List<Error> errors = schema.validate(node);
            Assertions.assertEquals(errors.size(), 0);
        });
    }

    @Test
    void message() {
        String schemaData = "{\n"
                + "  \"$id\": \"https://www.example.org/schema\",\n"
                + "  \"type\": \"object\",\n"
                + "  \"patternProperties\": {\n"
                + "    \"^valid_\": {\n"
                + "      \"type\": [\"array\", \"string\"],\n"
                + "      \"items\": {\n"
                + "        \"type\": \"string\"\n"
                + "      }\n"
                + "    }\n"
                + "  }\n"
                + "}";
        SchemaRegistry factory = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12);
        Schema schema = factory.getSchema(schemaData);
        String inputData = "{\n"
                + "  \"valid_array\": [\"array1_value\", \"array2_value\"],\n"
                + "  \"valid_string\": \"string_value\",\n"
                + "  \"valid_key\": 5\n"
                + "}";
        List<Error> messages = schema.validate(inputData, InputFormat.JSON);
        assertFalse(messages.isEmpty());
        Error message = messages.iterator().next();
        assertEquals("/patternProperties/^valid_/type", message.getEvaluationPath().toString());
        assertEquals("https://www.example.org/schema#/patternProperties/^valid_/type", message.getSchemaLocation().toString());
        assertEquals("/valid_key", message.getInstanceLocation().toString());
        assertEquals("[\"array\",\"string\"]", message.getSchemaNode().toString());
        assertEquals("5", message.getInstanceNode().toString());
        assertEquals("/valid_key: integer found, [array, string] expected", message.toString());
        assertNull(message.getProperty());
        
        String inputData2 = "{\n"
                + "  \"valid_array\": [999, 2],\n"
                + "  \"valid_string\": \"string_value\",\n"
                + "  \"valid_key\": 5\n"
                + "}";
        messages = schema.validate(inputData2, InputFormat.JSON);
        assertFalse(messages.isEmpty());
        message = messages.iterator().next();
        assertEquals("/patternProperties/^valid_/items/type", message.getEvaluationPath().toString());
        assertEquals("https://www.example.org/schema#/patternProperties/^valid_/items/type", message.getSchemaLocation().toString());
        assertEquals("/valid_array/0", message.getInstanceLocation().toString());
        assertEquals("\"string\"", message.getSchemaNode().toString());
        assertEquals("999", message.getInstanceNode().toString());
        assertEquals("/valid_array/0: integer found, string expected", message.toString());
        assertNull(message.getProperty());
    }

    @SuppressWarnings("unchecked")
    @Test
    void annotation() {
        String schemaData = "{\n"
                + "  \"$id\": \"https://www.example.org/schema\",\n"
                + "  \"type\": \"object\",\n"
                + "  \"patternProperties\": {\n"
                + "    \"^valid_\": {\n"
                + "      \"type\": [\"array\", \"string\"],\n"
                + "      \"items\": {\n"
                + "        \"type\": \"string\"\n"
                + "      }\n"
                + "    }\n"
                + "  }\n"
                + "}";
        SchemaRegistry factory = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12);
        Schema schema = factory.getSchema(schemaData);
        String inputData = "{\n"
                + "  \"test\": 5\n"
                + "}";
        OutputUnit outputUnit = schema.validate(inputData, InputFormat.JSON, OutputFormat.HIERARCHICAL, executionContext -> {
            executionContext.executionConfig(executionConfig -> executionConfig
                    .annotationCollectionEnabled(true).annotationCollectionFilter(keyword -> true));
        });
        Set<String> patternProperties = (Set<String>) outputUnit.getAnnotations().get("patternProperties");
        assertTrue(patternProperties.isEmpty());

        inputData = "{\n"
                + "  \"valid_array\": [\"999\", \"2\"],\n"
                + "  \"valid_string\": \"string_value\""
                + "}";
        outputUnit = schema.validate(inputData, InputFormat.JSON, OutputFormat.HIERARCHICAL, executionContext -> {
            executionContext.executionConfig(executionConfig -> executionConfig
                    .annotationCollectionEnabled(true).annotationCollectionFilter(keyword -> true));
        });
        patternProperties = (Set<String>) outputUnit.getAnnotations().get("patternProperties");
        Set<String> all = new HashSet<>();
        all.add("valid_array");
        all.add("valid_string");
        assertTrue(patternProperties.containsAll(all));
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void walkVisitsEveryMatchingSchemaAtThePropertyLocation(boolean validate) {
        Schema schema = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12).getSchema(
                "{\"patternProperties\":{\"^x\":{\"type\":\"integer\"},\"z$\":{\"type\":\"string\"}}}");
        String input = "{\"xz\":1,\"x\":2,\"other\":false}";
        List<String> visits = new ArrayList<>();
        List<Integer> errorCounts = new ArrayList<>();
        WalkListener listener = new WalkListener() {
            @Override
            public WalkFlow onWalkStart(WalkEvent event) {
                visits.add(event.getEvaluationPath() + " " + event.getInstanceLocation());
                return WalkFlow.CONTINUE;
            }

            @Override
            public void onWalkEnd(WalkEvent event, List<Error> errors) {
                errorCounts.add(errors.size());
            }
        };
        Result result = schema.walk(input, InputFormat.JSON, validate, context -> context.walkConfig(config ->
                config.keywordWalkHandler(KeywordWalkHandler.builder().keywordWalkListener("type", listener).build())));
        assertEquals(Arrays.asList("/patternProperties/^x /xz", "/patternProperties/z$ /xz", "/patternProperties/^x /x"),
                visits);
        assertEquals(Arrays.asList(0, validate ? 1 : 0, 0), errorCounts);
        assertEquals(validate ? 1 : 0, result.getErrors().size());
        if (validate) {
            Error error = result.getErrors().get(0);
            assertEquals("/patternProperties/z$/type", error.getEvaluationPath().toString());
            assertEquals("/xz", error.getInstanceLocation().toString());
        }
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void walkAppliesNestedDefaultsOnlyToMatchedProperties(boolean validate) throws Exception {
        Schema schema = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_7).getSchema(
                "{\"patternProperties\":{\"^x\":{\"properties\":{\"added\":{\"default\":1}}}}}");
        JsonNode input = JsonMapperFactory.getInstance().readTree(
                "{\"x\":{},\"other\":{}}");
        schema.walk(input, validate, context -> context.walkConfig(config -> config.applyDefaultsStrategy(
                ApplyDefaultsStrategy.builder().applyPropertyDefaults(true).build())));
        assertEquals(JsonMapperFactory.getInstance().readTree(
                "{\"x\":{\"added\":1},\"other\":{}}"), input);
    }

    @Test
    void listenerCanAddAPropertyAndSkipOnlyTheCurrentMatch() throws Exception {
        Schema schema = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12).getSchema(
                "{\"patternProperties\":{\"^x\":{\"type\":\"integer\"}}}");
        WalkListener listener = new WalkListener() {
            @Override
            public WalkFlow onWalkStart(WalkEvent event) {
                if ("/x1".equals(event.getInstanceLocation().toString())) {
                    ((ObjectNode) event.getRootNode()).put("x3", false);
                    return WalkFlow.SKIP;
                }
                return WalkFlow.CONTINUE;
            }

            @Override
            public void onWalkEnd(WalkEvent event, List<Error> errors) {
            }
        };
        JsonNode input = JsonMapperFactory.getInstance().readTree(
                "{\"x1\":false,\"x2\":false}");
        Result result = schema.walk(input, true, context -> context.walkConfig(config ->
                config.keywordWalkHandler(KeywordWalkHandler.builder().keywordWalkListener("type", listener).build())));
        assertTrue(input.has("x3"));
        assertEquals(1, result.getErrors().size());
        assertEquals("/x2", result.getErrors().get(0).getInstanceLocation().toString());
    }

    @Test
    void validatingWalkMarksOnlyMatchedPropertiesAsEvaluated() {
        Schema schema = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12).getSchema(
                "{\"patternProperties\":{\"^x\":{\"type\":\"integer\"}},\"unevaluatedProperties\":false}");
        String input = "{\"x\":1,\"other\":2}";
        List<Error> errors = schema.walk(input, InputFormat.JSON, true).getErrors();
        assertEquals(1, errors.size());
        assertEquals("unevaluatedProperties", errors.get(0).getKeyword());
        assertEquals("other", errors.get(0).getProperty());
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void subschemaWithId(boolean walk) {
        String schemaData = "{\n"
                + "  \"$id\": \"https://www.example.org/schema\",\n"
                + "  \"patternProperties\": {\n"
                + "    \"^valid_\": {\n"
                + "      \"$id\": \"value\",\n"
                + "      \"type\": \"string\"\n"
                + "    }\n"
                + "  }\n"
                + "}";
        Schema schema = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12).getSchema(schemaData);
        String valid = "{\"valid_a\": \"a\", \"other\": 1}";
        assertTrue(walk ? schema.walk(valid, InputFormat.JSON, true).getErrors().isEmpty()
                : schema.validate(valid, InputFormat.JSON).isEmpty());

        String input = "{\"valid_a\": 1}";
        List<Error> errors = walk ? schema.walk(input, InputFormat.JSON, true).getErrors()
                : schema.validate(input, InputFormat.JSON);
        assertEquals(1, errors.size());
        Error error = errors.get(0);
        assertEquals("/patternProperties/^valid_/type", error.getEvaluationPath().toString());
        assertEquals("https://www.example.org/value#/type", error.getSchemaLocation().toString());
        assertEquals("/valid_a", error.getInstanceLocation().toString());
    }
}
