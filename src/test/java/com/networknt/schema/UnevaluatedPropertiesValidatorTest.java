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
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;

import tools.jackson.databind.JsonNode;
import com.networknt.schema.dialect.Dialect;
import com.networknt.schema.dialect.Dialects;
import com.networknt.schema.keyword.AbstractKeyword;
import com.networknt.schema.keyword.AbstractKeywordValidator;
import com.networknt.schema.keyword.KeywordValidator;
import com.networknt.schema.output.OutputUnit;
import com.networknt.schema.path.NodePath;

/**
 * UnevaluatedPropertiesValidatorTest.
 */
class UnevaluatedPropertiesValidatorTest {
    /**
     * Issue 962.
     */
    @Test
    void annotationsOnlyDroppedAtTheEndOfSchemaProcessing() {
        String schemaData = "{\r\n"
                + "  \"type\": \"object\",\r\n"
                + "  \"required\": [\r\n"
                + "    \"key1\"\r\n"
                + "  ],\r\n"
                + "  \"properties\": {\r\n"
                + "    \"key1\": {\r\n"
                + "      \"type\": \"string\"\r\n"
                + "    },\r\n"
                + "    \"key2\": {\r\n"
                + "      \"type\": \"string\"\r\n"
                + "    },\r\n"
                + "    \"key3\": {\r\n"
                + "      \"type\": \"string\"\r\n"
                + "    }\r\n"
                + "  },\r\n"
                + "  \"unevaluatedProperties\": false\r\n"
                + "}";
        String inputData = "{\r\n"
                + "    \"key2\": \"value2\",\r\n"
                + "    \"key3\": \"value3\",\r\n"
                + "    \"key4\": \"value4\"\r\n"
                + "}";
        Schema schema = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12).getSchema(schemaData);
        List<Error> messages = schema.validate(inputData, InputFormat.JSON);
        assertEquals(2, messages.size());
        List<Error> assertions = messages.stream().collect(Collectors.toList());
        assertEquals("required", assertions.get(0).getKeyword());
        assertEquals("key1", assertions.get(0).getProperty());
        assertEquals("unevaluatedProperties", assertions.get(1).getKeyword());
        assertEquals("key4", assertions.get(1).getProperty());
    }

    /**
     * Issue 967.
     */
    @Test
    void subschemaProcessing() {
        String schemaData = "{\r\n"
                + "  \"$schema\": \"https://json-schema.org/draft/2019-09/schema\",\r\n"
                + "  \"$defs\" : {\r\n"
                + "    \"subschema\": {\r\n"
                + "      \"type\": \"object\",\r\n"
                + "      \"required\": [\"group\"],\r\n"
                + "      \"properties\": {\r\n"
                + "        \"group\": {\r\n"
                + "          \"type\": \"object\",\r\n"
                + "          \"additionalProperties\": false,\r\n"
                + "          \"required\": [\"parentprop\"],\r\n"
                + "          \"properties\": {\r\n"
                + "            \"parentprop\": {\r\n"
                + "              \"type\": \"string\"\r\n"
                + "            }\r\n"
                + "          }\r\n"
                + "        }\r\n"
                + "      }\r\n"
                + "    }\r\n"
                + "  },\r\n"
                + "  \"type\": \"object\",\r\n"
                + "  \"unevaluatedProperties\": false,\r\n"
                + "  \"allOf\": [\r\n"
                + "    {\"properties\": { \"group\" : {\"type\":\"object\"} } },\r\n"
                + "    {\"$ref\": \"#/$defs/subschema\"}\r\n"
                + "  ],\r\n"
                + "  \"required\": [\"childprop\"],\r\n"
                + "  \"properties\": {\r\n"
                + "    \"childprop\": {\r\n"
                + "      \"type\": \"string\"\r\n"
                + "    }\r\n"
                + "  }\r\n"
                + "}";
        String inputData = "{\r\n"
                + "  \"childprop\": \"something\",\r\n"
                + "  \"group\": {\r\n"
                + "     \"parentprop\":\"something\",\r\n"
                + "     \"notallowed\": false\r\n"
                + "  }\r\n"
                + "}";
        Schema schema = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2019_09).getSchema(schemaData);
        List<Error> messages = schema.validate(inputData, InputFormat.JSON);
        assertEquals(1, messages.size());
        List<Error> assertions = messages.stream().collect(Collectors.toList());
        assertEquals("additionalProperties", assertions.get(0).getKeyword());
        assertEquals("notallowed", assertions.get(0).getProperty());
    }

    @Test
    void unevaluatedPropertiesSchema() {
        String schemaData = "{\r\n"
                + "  \"oneOf\": [\r\n"
                + "    { \r\n"
                + "      \"type\" : \"object\" ,\r\n"
                + "      \"properties\" : {\r\n"
                + "        \"prop\" : { \"type\" : \"integer\" }\r\n"
                + "      }\r\n"
                + "    }\r\n"
                + "  ],\r\n"
                + "  \"unevaluatedProperties\" : { \"type\" : \"string\" }\r\n"
                + "}";
        String inputData = "{\r\n"
                + "  \"prop\": 1,\r\n"
                + "  \"group\": {\r\n"
                + "     \"parentprop\":\"something\",\r\n"
                + "     \"notallowed\": false\r\n"
                + "  }\r\n"
                + "}";
        Schema schema = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2019_09).getSchema(schemaData);
        List<Error> messages = schema.validate(inputData, InputFormat.JSON);
        assertEquals(1, messages.size());
        List<Error> assertions = messages.stream().collect(Collectors.toList());
        assertEquals("type", assertions.get(0).getKeyword());
        assertEquals("/unevaluatedProperties/type", assertions.get(0).getEvaluationPath().toString());
    }

    @Test
    void ref() {
        String schemaData = "{\r\n"
                + "    \"definitions\": {\r\n"
                + "        \"other\": {\r\n"
                + "            \"type\": \"object\",\r\n"
                + "            \"properties\": {\r\n"
                + "                \"surfboard\": {\r\n"
                + "                    \"type\": \"string\"\r\n"
                + "                }\r\n"
                + "            }\r\n"
                + "        }\r\n"
                + "    },\r\n"
                + "    \"allOf\": [\r\n"
                + "        {\r\n"
                + "            \"$ref\": \"#/definitions/other\"\r\n"
                + "        },\r\n"
                + "        {\r\n"
                + "            \"properties\": {\r\n"
                + "                \"wheels\": {},\r\n"
                + "                \"headlights\": {}\r\n"
                + "            }\r\n"
                + "        },\r\n"
                + "        {\r\n"
                + "            \"properties\": {\r\n"
                + "                \"pontoons\": {}\r\n"
                + "            }\r\n"
                + "        },\r\n"
                + "        {\r\n"
                + "            \"properties\": {\r\n"
                + "                \"wings\": {}\r\n"
                + "            }\r\n"
                + "        }\r\n"
                + "    ],\r\n"
                + "    \"unevaluatedProperties\": false\r\n"
                + "}";
        String inputData = "{ \"pontoons\": {}, \"wheels\": {}, \"surfboard\": \"2\" }";
        Schema schema = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2019_09).getSchema(schemaData);
        List<Error> messages = schema.validate(inputData, InputFormat.JSON);
        assertEquals(0, messages.size());
    }

    @Test
    void nestedRef() {
        String schemaData = "{\r\n"
                + "  \"$schema\": \"https://json-schema.org/draft/2019-09/schema\",\r\n"
                + "  \"type\": \"object\",\r\n"
                + "  \"allOf\": [ { \"$ref\": \"https://www.example.org/PrimaryDeviceConfiguration.json#PrimaryDeviceConfiguration\" } ],\r\n"
                + "  \"properties\": {\r\n"
                + "    \"__type\": { \"const\": \"dk.cachet.carp.common.application.devices.Smartphone\" }\r\n"
                + "  },\r\n"
                + "  \"unevaluatedProperties\": false\r\n"
                + "}";
        String primaryDeviceConfiguration =  "{\r\n"
                + "  \"$schema\": \"https://json-schema.org/draft/2019-09/schema\",\r\n"
                + "    \"PrimaryDeviceConfiguration\": {\r\n"
                + "      \"$anchor\": \"PrimaryDeviceConfiguration\",\r\n"
                + "      \"allOf\": [ { \"$ref\": \"DeviceConfiguration.json#DeviceConfiguration\" } ],\r\n"
                + "      \"properties\": {\r\n"
                + "        \"isPrimaryDevice\": { \"const\": true }\r\n"
                + "      },\r\n"
                + "      \"required\": [ \"isPrimaryDevice\" ]\r\n"
                + "    }\r\n"
                + "  }";
        String deviceConfiguration = "{\r\n"
                + "  \"$schema\": \"https://json-schema.org/draft/2019-09/schema\",\r\n"
                + "    \"DeviceConfiguration\": {\r\n"
                + "      \"properties\": {\r\n"
                + "        \"roleName\": { \"type\": \"string\" }\r\n"
                + "      }\r\n"
                + "    }\r\n"
                + "}";
        Map<String, String> schemas = new HashMap<>();
        schemas.put("https://www.example.org/PrimaryDeviceConfiguration.json", primaryDeviceConfiguration);
        schemas.put("https://www.example.org/DeviceConfiguration.json", deviceConfiguration);
        Schema schema = SchemaRegistry
                .withDefaultDialect(SpecificationVersion.DRAFT_2019_09,
                        builder -> builder.resourceLoaders(resourceLoaders -> resourceLoaders.resources(schemas)))
                .getSchema(schemaData);
        String inputData = "{ \"isPrimaryDevice\": true, \"roleName\": \"hello\" }";
        OutputUnit outputUnit = schema.validate(inputData, InputFormat.JSON, OutputFormat.HIERARCHICAL,
                executionContext -> {
                    executionContext.executionConfig(executionConfig -> executionConfig
        					.annotationCollectionEnabled(false).annotationCollectionFilter(keyword -> true));
        		});
        assertTrue(outputUnit.isValid());
    }

    /**
     * Walking with validation drops the annotations of a failed branch, just as
     * validation does, so unevaluatedProperties sees the same evaluated properties
     * in both.
     */
    @Test
    void walkMatchesValidateWhenAFailedBranchDropsPropertyAnnotations() {
        String schemaData = "{\"anyOf\":[{\"properties\":{\"a\":{}},\"required\":[\"z\"]},"
                + "{\"properties\":{\"b\":{}}}],\"unevaluatedProperties\":false}";
        String inputData = "{\"a\":1,\"b\":2}";
        Schema schema = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12).getSchema(schemaData);

        List<String> validated = errorSignatures(schema.validate(inputData, InputFormat.JSON));
        List<String> walked = errorSignatures(schema.walk(inputData, InputFormat.JSON, true).getErrors());

        assertEquals(1, validated.size());
        assertEquals(validated, walked);
    }

    private static List<String> errorSignatures(List<Error> errors) {
        return errors.stream().map(error -> error.getKeyword() + "|" + error.getInstanceLocation() + "|"
                + error.getEvaluationPath() + "|" + error.getProperty() + "|" + error.getMessage())
                .collect(Collectors.toList());
    }

    @Test
    void schemaNodeAnnotationNamedPropertiesDoesNotMarkPropertiesEvaluated() {
        String schemaData = "{\r\n"
                + "  \"$schema\": \"https://json-schema.org/draft/2020-12/schema\",\r\n"
                + "  \"properties\": true,\r\n"
                + "  \"unevaluatedProperties\": false\r\n"
                + "}";
        Dialect dialect = Dialect.builder(Dialects.getDraft202012())
                .keyword(new EvaluatedPropertiesAnnotationKeyword()).build();
        Schema schema = SchemaRegistry.withDialect(dialect).getSchema(schemaData);
        List<Error> messages = schema.validate("{\"a\":1}", InputFormat.JSON,
                executionContext -> executionContext.executionConfig(executionConfig -> executionConfig
                        .annotationCollectionEnabled(true).annotationCollectionFilter(keyword -> true)));
        assertEquals(1, messages.size());
        assertEquals("unevaluatedProperties", messages.get(0).getKeyword());
        assertEquals("a", messages.get(0).getProperty());
    }

    /**
     * Reports a {@code Set} under the name {@code properties}, but marks it as a
     * schema-node annotation. This is the value type and keyword name that
     * {@code unevaluatedProperties} consumes, so only the flag keeps it from counting
     * as an evaluated-properties annotation.
     */
    private static final class EvaluatedPropertiesAnnotationKeyword extends AbstractKeyword {
        private EvaluatedPropertiesAnnotationKeyword() {
            super("properties");
        }

        @Override
        public KeywordValidator newValidator(SchemaLocation schemaLocation, JsonNode schemaNode,
                Schema parentSchema, SchemaContext schemaContext) {
            return new AbstractKeywordValidator(this, schemaNode, schemaLocation) {
                @Override
                public void validate(ExecutionContext executionContext, JsonNode node, JsonNode rootNode,
                        NodePath instanceLocation) {
                    if (collectAnnotations(executionContext)) {
                        putAnnotation(executionContext, annotation -> annotation.instanceLocation(instanceLocation)
                                .value(Collections.singleton("a")).schemaNodeAnnotation(true));
                    }
                }
            };
        }
    }
}
