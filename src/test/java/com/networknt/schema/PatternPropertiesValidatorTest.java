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

import tools.jackson.databind.JsonNode;
import com.networknt.schema.output.OutputUnit;
import com.networknt.schema.regex.JoniRegularExpressionFactory;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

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

    @Test
    void subschemaWithId() {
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
        assertTrue(schema.validate("{\"valid_a\": \"a\", \"other\": 1}", InputFormat.JSON).isEmpty());

        List<Error> errors = schema.validate("{\"valid_a\": 1}", InputFormat.JSON);
        assertEquals(1, errors.size());
        Error error = errors.get(0);
        assertEquals("/patternProperties/^valid_/type", error.getEvaluationPath().toString());
        assertEquals("https://www.example.org/value#/type", error.getSchemaLocation().toString());
        assertEquals("/valid_a", error.getInstanceLocation().toString());
    }
}
