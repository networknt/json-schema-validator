/*
 * Copyright (c) 2023 the original author or authors.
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
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import com.networknt.schema.serialization.JsonMapperFactory;
import com.networknt.schema.walk.KeywordWalkHandler;
import com.networknt.schema.walk.WalkEvent;
import com.networknt.schema.walk.WalkFlow;
import com.networknt.schema.walk.WalkListener;

import com.fasterxml.jackson.databind.node.ObjectNode;

/**
 * AdditionalPropertiesValidatorTest.
 */
class AdditionalPropertiesValidatorTest {
    /**
     * Tests that the message contains the correct values when additional properties
     * schema is false.
     */
    @Test
    void messageFalse() {
        String schemaData = "{\r\n"
                + "  \"$id\": \"https://www.example.org/schema\",\r\n"
                + "  \"type\": \"object\",\r\n"
                + "  \"properties\": {\r\n"
                + "    \"foo\": {\r\n"
                + "      \"type\": \"string\"\r\n"
                + "    }\r\n"
                + "  },\r\n"
                + "  \"additionalProperties\": false\r\n"
                + "}";
        SchemaRegistry factory = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12);
        Schema schema = factory.getSchema(schemaData);
        String inputData = "{\r\n"
                + "  \"foo\":\"hello\",\r\n"
                + "  \"bar\":\"world\"\r\n"
                + "}";
        List<Error> messages = schema.validate(inputData, InputFormat.JSON);
        assertFalse(messages.isEmpty());
        Error message = messages.iterator().next();
        assertEquals("/additionalProperties", message.getEvaluationPath().toString());
        assertEquals("https://www.example.org/schema#/additionalProperties", message.getSchemaLocation().toString());
        assertEquals("", message.getInstanceLocation().toString());
        assertEquals("false", message.getSchemaNode().toString());
        assertEquals("{\"foo\":\"hello\",\"bar\":\"world\"}", message.getInstanceNode().toString());
        assertEquals(": property 'bar' is not defined in the schema and the schema does not allow additional properties", message.toString());
        assertEquals("bar", message.getProperty());
    }
    
    /**
     * Tests that the message contains the correct values when additional properties
     * schema has a schema with type.
     */
    @Test
    void messageSchema() {
        String schemaData = "{\r\n"
                + "  \"$id\": \"https://www.example.org/schema\",\r\n"
                + "  \"type\": \"object\",\r\n"
                + "  \"properties\": {\r\n"
                + "    \"foo\": {\r\n"
                + "      \"type\": \"string\"\r\n"
                + "    }\r\n"
                + "  },\r\n"
                + "  \"additionalProperties\": { \"type\": \"number\" }\r\n"
                + "}";
        SchemaRegistry factory = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12);
        Schema schema = factory.getSchema(schemaData);
        String inputData = "{\r\n"
                + "  \"foo\":\"hello\",\r\n"
                + "  \"bar\":\"world\"\r\n"
                + "}";
        List<Error> messages = schema.validate(inputData, InputFormat.JSON);
        assertFalse(messages.isEmpty());
        Error message = messages.iterator().next();
        assertEquals("/additionalProperties/type", message.getEvaluationPath().toString());
        assertEquals("https://www.example.org/schema#/additionalProperties/type", message.getSchemaLocation().toString());
        assertEquals("/bar", message.getInstanceLocation().toString());
        assertEquals("\"number\"", message.getSchemaNode().toString());
        assertEquals("\"world\"", message.getInstanceNode().toString());
        assertEquals("/bar: string found, number expected", message.toString());
        assertNull(message.getProperty());
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void listenerCanAddAPropertyWhileWalkingAdditionalProperties(boolean validate) {
        Schema schema = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12).getSchema(
                "{\"properties\":{\"known\":true},\"patternProperties\":{\"^matched\":true},"
                + "\"additionalProperties\":{\"type\":\"integer\"}}");
        ObjectNode input = JsonMapperFactory.getInstance().createObjectNode()
                .put("first", 1).put("known", 2).put("matched", 3).put("last", false);
        List<String> visits = new ArrayList<>();
        WalkListener listener = new WalkListener() {
            @Override
            public WalkFlow onWalkStart(WalkEvent event) {
                visits.add(event.getInstanceLocation().toString());
                if ("/first".equals(event.getInstanceLocation().toString())) {
                    ((ObjectNode) event.getRootNode()).put("added", false);
                }
                return WalkFlow.CONTINUE;
            }

            @Override
            public void onWalkEnd(WalkEvent event, List<Error> errors) {
            }
        };

        Result result = schema.walk(input, validate, context -> context.walkConfig(config ->
                config.keywordWalkHandler(KeywordWalkHandler.builder().keywordWalkListener("type", listener).build())));
        assertEquals(Arrays.asList("/first", "/last"), visits);
        assertTrue(input.has("added"));
        assertEquals(validate ? 1 : 0, result.getErrors().size());
        if (validate) {
            assertEquals("/last", result.getErrors().get(0).getInstanceLocation().toString());
        }
    }
}
