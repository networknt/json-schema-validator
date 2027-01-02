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
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

import tools.jackson.core.JacksonException;
import com.networknt.schema.output.HierarchicalOutputUnitFormatter;
import com.networknt.schema.output.OutputUnit;
import com.networknt.schema.output.OutputUnitData;
import com.networknt.schema.output.OutputUnitKey;
import com.networknt.schema.path.NodePath;
import com.networknt.schema.path.PathType;
import com.networknt.schema.serialization.JsonMapperFactory;

/**
 * OutputUnitTest.
 * 
 * @see <a href=
 *      "https://github.com/json-schema-org/json-schema-spec/blob/main/output/jsonschema-validation-output-machines.md">A
 *      Specification for Machine-Readable Output for JSON Schema Validation and
 *      Annotation</a>
 */
class OutputUnitTest {
    String schemaData = "{\r\n"
            + "  \"$schema\": \"https://json-schema.org/draft/2020-12/schema\",\r\n"
            + "  \"$id\": \"https://json-schema.org/schemas/example\",\r\n"
            + "  \"type\": \"object\",\r\n"
            + "  \"title\": \"root\",\r\n"
            + "  \"properties\": {\r\n"
            + "    \"foo\": {\r\n"
            + "      \"allOf\": [\r\n"
            + "        { \"required\": [\"unspecified-prop\"] },\r\n"
            + "        {\r\n"
            + "          \"type\": \"object\",\r\n"
            + "          \"title\": \"foo-title\",\r\n"
            + "          \"properties\": {\r\n"
            + "            \"foo-prop\": {\r\n"
            + "              \"const\": 1,\r\n"
            + "              \"title\": \"foo-prop-title\"\r\n"
            + "            }\r\n"
            + "          },\r\n"
            + "          \"additionalProperties\": { \"type\": \"boolean\" }\r\n"
            + "        }\r\n"
            + "      ]\r\n"
            + "    },\r\n"
            + "    \"bar\": { \"$ref\": \"#/$defs/bar\" }\r\n"
            + "  },\r\n"
            + "  \"$defs\": {\r\n"
            + "    \"bar\": {\r\n"
            + "      \"type\": \"object\",\r\n"
            + "      \"title\": \"bar-title\",\r\n"
            + "      \"properties\": {\r\n"
            + "        \"bar-prop\": {\r\n"
            + "          \"type\": \"integer\",\r\n"
            + "          \"minimum\": 10,\r\n"
            + "          \"title\": \"bar-prop-title\"\r\n"
            + "        }\r\n"
            + "      }\r\n"
            + "    }\r\n"
            + "  }\r\n"
            + "}";
    
    String inputData1 = "{\r\n"
            + "  \"foo\": { \"foo-prop\": \"not 1\", \"other-prop\": false },\r\n"
            + "  \"bar\": { \"bar-prop\": 2 }\r\n"
            + "}";
    
    String inputData2 = "{\r\n"
            + "  \"foo\": {\r\n"
            + "    \"foo-prop\": 1,\r\n"
            + "    \"unspecified-prop\": true\r\n"
            + "  },\r\n"
            + "  \"bar\": { \"bar-prop\": 20 }\r\n"
            + "}";
    @Test
    void annotationCollectionList() throws JacksonException {
        SchemaRegistry factory = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12);
        Schema schema = factory.getSchema(schemaData);
        
        String inputData = inputData1;
        
        OutputUnit outputUnit = schema.validate(inputData, InputFormat.JSON, OutputFormat.LIST, executionConfiguration -> {
            executionConfiguration.executionConfig(executionConfig -> executionConfig
					.annotationCollectionEnabled(true).annotationCollectionFilter(keyword -> true));
		});
        String output = JsonMapperFactory.getInstance().writeValueAsString(outputUnit);
        String expected = "{\"valid\":false,\"details\":[{\"valid\":false,\"evaluationPath\":\"/properties/foo/allOf/0\",\"schemaLocation\":\"https://json-schema.org/schemas/example#/properties/foo/allOf/0\",\"instanceLocation\":\"/foo\",\"errors\":{\"required\":\"required property 'unspecified-prop' not found\"}},{\"valid\":false,\"evaluationPath\":\"/properties/foo/allOf/1/properties/foo-prop\",\"schemaLocation\":\"https://json-schema.org/schemas/example#/properties/foo/allOf/1/properties/foo-prop\",\"instanceLocation\":\"/foo/foo-prop\",\"errors\":{\"const\":\"must be the constant value '1'\"},\"droppedAnnotations\":{\"title\":\"foo-prop-title\"}},{\"valid\":false,\"evaluationPath\":\"/properties/bar/$ref/properties/bar-prop\",\"schemaLocation\":\"https://json-schema.org/schemas/example#/$defs/bar/properties/bar-prop\",\"instanceLocation\":\"/bar/bar-prop\",\"errors\":{\"minimum\":\"must have a minimum value of 10\"},\"droppedAnnotations\":{\"title\":\"bar-prop-title\"}},{\"valid\":false,\"evaluationPath\":\"/properties/foo/allOf/1\",\"schemaLocation\":\"https://json-schema.org/schemas/example#/properties/foo/allOf/1\",\"instanceLocation\":\"/foo\",\"droppedAnnotations\":{\"properties\":[\"foo-prop\"],\"title\":\"foo-title\",\"additionalProperties\":[\"foo-prop\",\"other-prop\"]}},{\"valid\":false,\"evaluationPath\":\"/properties/bar/$ref\",\"schemaLocation\":\"https://json-schema.org/schemas/example#/$defs/bar\",\"instanceLocation\":\"/bar\",\"droppedAnnotations\":{\"properties\":[\"bar-prop\"],\"title\":\"bar-title\"}},{\"valid\":false,\"evaluationPath\":\"\",\"schemaLocation\":\"https://json-schema.org/schemas/example#\",\"instanceLocation\":\"\",\"droppedAnnotations\":{\"properties\":[\"foo\",\"bar\"],\"title\":\"root\"}}]}";
        assertEquals(expected, output);
    }

    @Test
    void annotationCollectionHierarchical() throws JacksonException {
        SchemaRegistry factory = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12);
        Schema schema = factory.getSchema(schemaData);

        String inputData = inputData1;
        
        OutputUnit outputUnit = schema.validate(inputData, InputFormat.JSON, OutputFormat.HIERARCHICAL, executionConfiguration -> {
            executionConfiguration.executionConfig(executionConfig -> executionConfig
					.annotationCollectionEnabled(true).annotationCollectionFilter(keyword -> true));
		});
        String output = JsonMapperFactory.getInstance().writeValueAsString(outputUnit);
        String expected = "{\"valid\":false,\"evaluationPath\":\"\",\"schemaLocation\":\"https://json-schema.org/schemas/example#\",\"instanceLocation\":\"\",\"droppedAnnotations\":{\"properties\":[\"foo\",\"bar\"],\"title\":\"root\"},\"details\":[{\"valid\":false,\"evaluationPath\":\"/properties/foo/allOf/0\",\"schemaLocation\":\"https://json-schema.org/schemas/example#/properties/foo/allOf/0\",\"instanceLocation\":\"/foo\",\"errors\":{\"required\":\"required property 'unspecified-prop' not found\"}},{\"valid\":false,\"evaluationPath\":\"/properties/foo/allOf/1\",\"schemaLocation\":\"https://json-schema.org/schemas/example#/properties/foo/allOf/1\",\"instanceLocation\":\"/foo\",\"droppedAnnotations\":{\"properties\":[\"foo-prop\"],\"title\":\"foo-title\",\"additionalProperties\":[\"foo-prop\",\"other-prop\"]},\"details\":[{\"valid\":false,\"evaluationPath\":\"/properties/foo/allOf/1/properties/foo-prop\",\"schemaLocation\":\"https://json-schema.org/schemas/example#/properties/foo/allOf/1/properties/foo-prop\",\"instanceLocation\":\"/foo/foo-prop\",\"errors\":{\"const\":\"must be the constant value '1'\"},\"droppedAnnotations\":{\"title\":\"foo-prop-title\"}}]},{\"valid\":false,\"evaluationPath\":\"/properties/bar/$ref\",\"schemaLocation\":\"https://json-schema.org/schemas/example#/$defs/bar\",\"instanceLocation\":\"/bar\",\"droppedAnnotations\":{\"properties\":[\"bar-prop\"],\"title\":\"bar-title\"},\"details\":[{\"valid\":false,\"evaluationPath\":\"/properties/bar/$ref/properties/bar-prop\",\"schemaLocation\":\"https://json-schema.org/schemas/example#/$defs/bar/properties/bar-prop\",\"instanceLocation\":\"/bar/bar-prop\",\"errors\":{\"minimum\":\"must have a minimum value of 10\"},\"droppedAnnotations\":{\"title\":\"bar-prop-title\"}}]}]}";
        assertEquals(expected, output);
    }

    @Test
    void annotationCollectionHierarchical2() throws JacksonException {
        SchemaRegistry factory = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12);
        Schema schema = factory.getSchema(schemaData);

        String inputData = inputData2;
        
        OutputUnit outputUnit = schema.validate(inputData, InputFormat.JSON, OutputFormat.HIERARCHICAL, executionConfiguration -> {
            executionConfiguration.executionConfig(executionConfig -> executionConfig
					.annotationCollectionEnabled(true).annotationCollectionFilter(keyword -> true));
		});
        String output = JsonMapperFactory.getInstance().writeValueAsString(outputUnit);
        String expected = "{\"valid\":true,\"evaluationPath\":\"\",\"schemaLocation\":\"https://json-schema.org/schemas/example#\",\"instanceLocation\":\"\",\"annotations\":{\"properties\":[\"foo\",\"bar\"],\"title\":\"root\"},\"details\":[{\"valid\":true,\"evaluationPath\":\"/properties/foo/allOf/1\",\"schemaLocation\":\"https://json-schema.org/schemas/example#/properties/foo/allOf/1\",\"instanceLocation\":\"/foo\",\"annotations\":{\"properties\":[\"foo-prop\"],\"title\":\"foo-title\",\"additionalProperties\":[\"foo-prop\",\"unspecified-prop\"]},\"details\":[{\"valid\":true,\"evaluationPath\":\"/properties/foo/allOf/1/properties/foo-prop\",\"schemaLocation\":\"https://json-schema.org/schemas/example#/properties/foo/allOf/1/properties/foo-prop\",\"instanceLocation\":\"/foo/foo-prop\",\"annotations\":{\"title\":\"foo-prop-title\"}}]},{\"valid\":true,\"evaluationPath\":\"/properties/bar/$ref\",\"schemaLocation\":\"https://json-schema.org/schemas/example#/$defs/bar\",\"instanceLocation\":\"/bar\",\"annotations\":{\"properties\":[\"bar-prop\"],\"title\":\"bar-title\"},\"details\":[{\"valid\":true,\"evaluationPath\":\"/properties/bar/$ref/properties/bar-prop\",\"schemaLocation\":\"https://json-schema.org/schemas/example#/$defs/bar/properties/bar-prop\",\"instanceLocation\":\"/bar/bar-prop\",\"annotations\":{\"title\":\"bar-prop-title\"}}]}]}";
        assertEquals(expected, output);
    }

    @Test
    void annotationCollectionSharesContainerCopyAcrossOutputUnits() {
        SchemaRegistry factory = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12);
        Schema schema = factory.getSchema("{\"$schema\":\"https://json-schema.org/draft/2020-12/schema\","
                + "\"items\":{\"default\":{\"a\":1}}}");

        OutputUnit outputUnit = schema.validate("[1,2]", InputFormat.JSON, OutputFormat.LIST,
                executionConfiguration -> executionConfiguration.executionConfig(executionConfig -> executionConfig
                        .annotationCollectionEnabled(true).annotationCollectionFilter(keyword -> true)));

        List<OutputUnit> details = outputUnit.getDetails();
        Object first = null;
        Object second = null;
        for (OutputUnit detail : details) {
            Object value = detail.getAnnotations().get("default");
            if (value != null) {
                if (first == null) {
                    first = value;
                } else if (second == null) {
                    second = value;
                }
            }
        }
        assertNotNull(first);
        assertNotNull(second);
        assertSame(first, second);
    }

    enum FormatInput {
        DATE_TIME("date-time"),
        DATE("date"),
        TIME("time"),
        DURATION("duration"),
        EMAIL("email"),
        IDN_EMAIL("idn-email"),
        HOSTNAME("hostname"),
        IDN_HOSTNAME("idn-hostname"),
        IPV4("ipv4"),
        IPV6("ipv6"),
        URI("uri"),
        URI_REFERENCE("uri-reference"),
        IRI("iri"),
        IRI_REFERENCE("iri-reference"),
        UUID("uuid"),
        JSON_POINTER("json-pointer"),
        RELATIVE_JSON_POINTER("relative-json-pointer"),
        REGEX("regex");

        String format;

        FormatInput(String format) {
            this.format = format;
        }
    }

    @ParameterizedTest
    @EnumSource(FormatInput.class)
    void formatAnnotation(FormatInput formatInput) {
        String formatSchema = "{\r\n"
                + "  \"type\": \"string\",\r\n"
                + "  \"format\": \""+formatInput.format+"\"\r\n"
                + "}";
        SchemaRegistry factory = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12);
        Schema schema = factory.getSchema(formatSchema);
        OutputUnit outputUnit = schema.validate("\"inval!i:d^(abc]\"", InputFormat.JSON, OutputFormat.LIST, executionConfiguration -> {
            executionConfiguration.executionConfig(executionConfig -> executionConfig
					.annotationCollectionEnabled(true).annotationCollectionFilter(keyword -> true));
		});
        assertTrue(outputUnit.isValid());
        OutputUnit details = outputUnit.getDetails().get(0);
        assertEquals(formatInput.format, details.getAnnotations().get("format"));
    }

    @ParameterizedTest
    @EnumSource(FormatInput.class)
    void formatAssertion(FormatInput formatInput) {
        String formatSchema = "{\r\n"
                + "  \"type\": \"string\",\r\n"
                + "  \"format\": \""+formatInput.format+"\"\r\n"
                + "}";
        SchemaRegistry factory = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12);
        Schema schema = factory.getSchema(formatSchema);
        OutputUnit outputUnit = schema.validate("\"inval!i:d^(abc]\"", InputFormat.JSON, OutputFormat.LIST, executionConfiguration -> {
            executionConfiguration.executionConfig(executionConfig -> executionConfig
					.annotationCollectionEnabled(true).annotationCollectionFilter(keyword -> true)
					.formatAssertionsEnabled(true));
		});
        assertFalse(outputUnit.isValid());
        OutputUnit details = outputUnit.getDetails().get(0);
        assertEquals(formatInput.format, details.getDroppedAnnotations().get("format"));
        assertNotNull(details.getErrors().get("format"));
    }

    @Test
    void typeUnion() {
        String typeSchema = "{\r\n"
                + "  \"type\": [\"string\",\"array\"]\r\n"
                + "}";
        SchemaRegistry factory = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12);
        Schema schema = factory.getSchema(typeSchema);
        OutputUnit outputUnit = schema.validate("1", InputFormat.JSON, OutputFormat.LIST, executionConfiguration -> {
            executionConfiguration.executionConfig(executionConfig -> executionConfig
					.annotationCollectionEnabled(true).annotationCollectionFilter(keyword -> true));
		});
        assertFalse(outputUnit.isValid());
        OutputUnit details = outputUnit.getDetails().get(0);
        assertNotNull(details.getErrors().get("type"));
    }
    
    @Test
    void unevaluatedProperties() throws JacksonException {
        Map<String, String> external = new HashMap<>();

        String externalSchemaData = "{\r\n"
                + "  \"$schema\": \"http://json-schema.org/draft-07/schema#\",\r\n"
                + "  \"$id\": \"https://www.example.org/point.json\",\r\n"
                + "  \"type\": \"object\",\r\n"
                + "  \"required\": [\r\n"
                + "    \"type\",\r\n"
                + "    \"coordinates\"\r\n"
                + "  ],\r\n"
                + "  \"properties\": {\r\n"
                + "    \"type\": {\r\n"
                + "      \"type\": \"string\",\r\n"
                + "      \"enum\": [\r\n"
                + "        \"Point\"\r\n"
                + "      ]\r\n"
                + "    },\r\n"
                + "    \"coordinates\": {\r\n"
                + "      \"type\": \"array\",\r\n"
                + "      \"minItems\": 2,\r\n"
                + "      \"items\": {\r\n"
                + "        \"type\": \"number\"\r\n"
                + "      }\r\n"
                + "    }\r\n"
                + "  }\r\n"
                + "}";

        external.put("https://www.example.org/point.json", externalSchemaData);

        String schemaData = "{\r\n"
                + "  \"$schema\": \"https://json-schema.org/draft/2020-12/schema\",\r\n"
                + "  \"$ref\": \"https://www.example.org/point.json\",\r\n"
                + "  \"unevaluatedProperties\": false\r\n"
                + "}";

        SchemaRegistry factory = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12,
                builder -> builder.resourceLoaders(resourceLoaders -> resourceLoaders.resources(external)));
        Schema schema = factory.getSchema(schemaData);
        
     // The following checks if the heirarchical output format is correct with multiple unevaluated properties
        String inputData = "{\r\n"
                + "  \"type\": \"Point\",\r\n"
                + "  \"hello\": \"Point\",\r\n"
                + "  \"world\": \"Point\",\r\n"
                + "  \"coordinates\": [1, 1]\r\n"
                + "}";
        OutputUnit outputUnit = schema.validate(inputData, InputFormat.JSON, OutputFormat.HIERARCHICAL,
                executionContext -> executionContext.executionConfig(executionConfig -> executionConfig
    					.annotationCollectionFilter(keyword -> true)));
        String output = JsonMapperFactory.getInstance().writeValueAsString(outputUnit);
        String expected = "{\"valid\":false,\"evaluationPath\":\"\",\"schemaLocation\":\"#\",\"instanceLocation\":\"\",\"errors\":{\"unevaluatedProperties\":[\"property 'hello' is not evaluated and the schema does not allow unevaluated properties\",\"property 'world' is not evaluated and the schema does not allow unevaluated properties\"]},\"droppedAnnotations\":{\"unevaluatedProperties\":[\"hello\",\"world\"]},\"details\":[{\"valid\":false,\"evaluationPath\":\"/$ref\",\"schemaLocation\":\"https://www.example.org/point.json#\",\"instanceLocation\":\"\",\"droppedAnnotations\":{\"properties\":[\"type\",\"coordinates\"]}}]}";
        assertEquals(expected, output);
    }

    /**
     * Test that anyOf doesn't short circuit if annotations are turned on.
     * 
     * @see <a href=
     *      "https://github.com/json-schema-org/json-schema-spec/blob/f8967bcbc6cee27753046f63024b55336a9b1b54/jsonschema-core.md?plain=1#L1717-L1720">anyOf</a>
     * @throws JacksonException the exception
     */
    @Test
    void anyOf() throws JacksonException {
        // Test that any of doesn't short circuit if annotations need to be collected
        String schemaData = "{\r\n"
                + "  \"type\": \"object\",\r\n"
                + "  \"anyOf\": [\r\n"
                + "    {\r\n"
                + "      \"properties\": {\r\n"
                + "        \"foo\": {\r\n"
                + "          \"type\": \"string\"\r\n"
                + "        }\r\n"
                + "      }\r\n"
                + "    },\r\n"
                + "    {\r\n"
                + "      \"properties\": {\r\n"
                + "        \"bar\": {\r\n"
                + "          \"type\": \"integer\"\r\n"
                + "        }\r\n"
                + "      }\r\n"
                + "    }\r\n"
                + "  ]\r\n"
                + "}";
        
        SchemaRegistry factory = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12);
        Schema schema = factory.getSchema(schemaData);
        
        String inputData = "{\r\n"
                + "    \"foo\": \"hello\",\r\n"
                + "    \"bar\": 1\r\n"
                + "}";
        OutputUnit outputUnit = schema.validate(inputData, InputFormat.JSON, OutputFormat.HIERARCHICAL, executionContext -> {
            executionContext.executionConfig(executionConfig -> executionConfig
					.annotationCollectionEnabled(true).annotationCollectionFilter(keyword -> true));
		});
        String output = JsonMapperFactory.getInstance().writeValueAsString(outputUnit);
        String expected = "{\"valid\":true,\"evaluationPath\":\"\",\"schemaLocation\":\"#\",\"instanceLocation\":\"\",\"details\":[{\"valid\":true,\"evaluationPath\":\"/anyOf/0\",\"schemaLocation\":\"#/anyOf/0\",\"instanceLocation\":\"\",\"annotations\":{\"properties\":[\"foo\"]}},{\"valid\":true,\"evaluationPath\":\"/anyOf/1\",\"schemaLocation\":\"#/anyOf/1\",\"instanceLocation\":\"\",\"annotations\":{\"properties\":[\"bar\"]}}]}";
        assertEquals(expected, output);
    }

    @Test
    void listAssertionMapper() {
        String formatSchema = "{\r\n"
                + "  \"type\": \"string\"\r\n"
                + "}";
        SchemaRegistry factory = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12);
        Schema schema = factory.getSchema(formatSchema);
        OutputUnit outputUnit = schema.validate("1234", InputFormat.JSON, new OutputFormat.List(a -> a));
        assertFalse(outputUnit.isValid());
        OutputUnit details = outputUnit.getDetails().get(0);
        Object assertion = details.getErrors().get("type");
        assertInstanceOf(Error.class, assertion);
    }

    @Test
    void assertionMapperKeepsEveryErrorInOrder() {
        Schema schema = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12)
                .getSchema("{\"required\": [\"a\", \"b\"]}");
        OutputUnit list = schema.validate("{}", InputFormat.JSON, new OutputFormat.List(a -> a));
        OutputUnit hierarchical = schema.validate("{}", InputFormat.JSON, new OutputFormat.Hierarchical(a -> a));

        assertRequiredErrors(list.getDetails().get(0));
        assertRequiredErrors(hierarchical);
    }

    private static void assertRequiredErrors(OutputUnit unit) {
        List<?> assertions = assertInstanceOf(List.class, unit.getErrors().get("required"));
        assertEquals(2, assertions.size());
        assertEquals("a", assertInstanceOf(Error.class, assertions.get(0)).getProperty());
        assertEquals("b", assertInstanceOf(Error.class, assertions.get(1)).getProperty());
    }

    @Test
    void assertionMapperKeepsListsAsSeparateValues() {
        assertMappedErrors(error -> List.of(error.getProperty()), List.of(List.of("a"), List.of("b"), List.of("c")));
    }

    @Test
    void assertionMapperKeepsNullValuesInOrder() {
        assertMappedErrors(error -> "b".equals(error.getProperty()) ? "b" : null, Arrays.asList(null, "b", null));
    }

    private static void assertMappedErrors(Function<Error, Object> mapper, List<?> expected) {
        Schema schema = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12)
                .getSchema("{\"required\": [\"a\", \"b\", \"c\"]}");
        OutputUnit list = schema.validate("{}", InputFormat.JSON, new OutputFormat.List(mapper));
        OutputUnit hierarchical = schema.validate("{}", InputFormat.JSON, new OutputFormat.Hierarchical(mapper));

        assertEquals(expected, list.getDetails().get(0).getErrors().get("required"));
        assertEquals(expected, hierarchical.getErrors().get("required"));
    }

    @Test
    void hierarchicalAssertionMapper() {
        String formatSchema = "{\r\n"
                + "  \"type\": \"string\"\r\n"
                + "}";
        SchemaRegistry factory = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12);
        Schema schema = factory.getSchema(formatSchema);
        OutputUnit outputUnit = schema.validate("1234", InputFormat.JSON, new OutputFormat.Hierarchical(a -> a));
        assertFalse(outputUnit.isValid());
        Object assertion = outputUnit.getErrors().get("type");
        assertInstanceOf(Error.class, assertion);
    }

    @ParameterizedTest
    @ValueSource(strings = {"[{\"x\":1},{\"x\":2}]", "[{\"x\":\"a\"},{\"x\":\"b\"}]",
            "[{\"x\":1},{\"x\":\"b\"}]", "[{\"x\":\"a\"},{\"x\":2}]"})
    void hierarchicalOutputGroupsDetailsByArrayItem(String input) {
        Schema schema = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12).getSchema("""
                {"items":{"title":"row","properties":{"x":{"title":"x","type":"integer"}}}}
                """);
        OutputUnit output = schema.validate(input, InputFormat.JSON, OutputFormat.HIERARCHICAL,
                context -> context.executionConfig(config -> config.annotationCollectionEnabled(true)
                        .annotationCollectionFilter(keyword -> true)));
        assertEquals(2, output.getDetails().size());
        for (int i = 0; i < 2; i++) {
            String location = "/" + i;
            OutputUnit row = output.getDetails().stream().filter(unit -> location.equals(unit.getInstanceLocation()))
                    .findFirst().orElseThrow();
            assertEquals("/items", row.getEvaluationPath());
            assertNotNull(row.getDetails());
            assertEquals(1, row.getDetails().size());
            OutputUnit child = row.getDetails().get(0);
            assertEquals(location + "/x", child.getInstanceLocation());
            assertEquals("/items/properties/x", child.getEvaluationPath());
            boolean invalid = JsonMapperFactory.getInstance().readTree(input).get(i).get("x").isString();
            assertEquals(invalid, child.getErrors() != null && child.getErrors().containsKey("type"));
        }
    }

    @Test
    void hierarchicalOutputSkipsUnreportedAncestorsForEachArrayItem() {
        Schema schema = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12).getSchema("""
                {"items":{"title":"row","properties":{"nested":{"items":{"title":"value"}}}}}
                """);
        OutputUnit output = schema.validate("[{\"nested\":[1,2]},{\"nested\":[3,4]}]", InputFormat.JSON,
                OutputFormat.HIERARCHICAL, context -> context.executionConfig(config -> config
                        .annotationCollectionEnabled(true).annotationCollectionFilter("title"::equals)));
        assertTrue(output.isValid());
        assertEquals(2, output.getDetails().size());
        for (int i = 0; i < 2; i++) {
            String location = "/" + i;
            OutputUnit row = output.getDetails().get(i);
            assertEquals(location, row.getInstanceLocation());
            assertNotNull(row.getDetails());
            assertEquals(List.of(location + "/nested/0", location + "/nested/1"),
                    row.getDetails().stream().map(OutputUnit::getInstanceLocation).toList());
            for (OutputUnit child : row.getDetails()) {
                assertEquals("/items/properties/nested/items", child.getEvaluationPath());
                assertEquals("value", child.getAnnotations().get("title"));
            }
        }
    }

    @Test
    void hierarchicalOutputChoosesClosestMatchingInstanceAncestor() {
        NodePath rootPath = new NodePath(PathType.JSON_POINTER);
        NodePath parentPath = rootPath.append("items");
        NodePath childPath = parentPath.append("properties").append("x");
        OutputUnitData data = new OutputUnitData();
        OutputUnitKey outer = new OutputUnitKey(parentPath, SchemaLocation.of("#/items"), rootPath);
        OutputUnitKey inner = new OutputUnitKey(parentPath, SchemaLocation.of("#/items"), rootPath.append(0));
        OutputUnitKey child = new OutputUnitKey(childPath, SchemaLocation.of("#/items/properties/x"),
                rootPath.append(0).append("x"));
        for (OutputUnitKey key : List.of(outer, inner, child)) {
            data.getValid().put(key, true);
            data.getAnnotations().put(key, Map.of("title", "value"));
        }
        OutputUnit output = HierarchicalOutputUnitFormatter.format(new OutputUnit(), data, rootPath);
        assertEquals(2, output.getDetails().size());
        OutputUnit innerUnit = output.getDetails().get(1);
        assertEquals("/0", innerUnit.getInstanceLocation());
        assertNotNull(innerUnit.getDetails());
        assertEquals("/0/x", innerUnit.getDetails().get(0).getInstanceLocation());
    }

    @Test
    void hierarchicalOutputFallsBackToRootWhenNoAncestorIsReported() {
        Schema schema = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12).getSchema("""
                {"items":{"properties":{"x":{"title":"value"}}}}
                """);
        OutputUnit output = schema.validate("[{\"x\":1},{\"x\":2}]", InputFormat.JSON, OutputFormat.HIERARCHICAL,
                context -> context.executionConfig(config -> config.annotationCollectionEnabled(true)
                        .annotationCollectionFilter("title"::equals)));
        assertTrue(output.isValid());
        assertEquals(List.of("/0/x", "/1/x"),
                output.getDetails().stream().map(OutputUnit::getInstanceLocation).toList());
    }
}
