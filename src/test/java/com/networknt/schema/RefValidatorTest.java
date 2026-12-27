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
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.Test;

/**
 * Tests for RefValidator.
 */
class RefValidatorTest {
    @Test
    void resolveChildAgainstRootRelativeId() {
        String mainSchema = "{\"$id\":\"/main.json\",\"$ref\":\"child.json\"}";
        SchemaRegistry registry = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12,
                builder -> builder.resourceLoaders(loaders -> loaders.resources(
                        Collections.singletonMap("/child.json", "{\"type\":\"integer\"}"))));
        Schema schema = registry.getSchema(mainSchema);
        assertTrue(schema.validate("1", InputFormat.JSON).isEmpty());
        assertEquals(1, schema.validate("\"string\"", InputFormat.JSON).size());
    }

    @Test
    void resolveSamePathDotSlash() {
        String mainSchema = "{\r\n"
                + "  \"$id\": \"https://www.example.com/schema/test.json\",\r\n"
                + "  \"$ref\": \"./integer.json\"\r\n"
                + "}";

        String otherSchema = "{\r\n"
                + "  \"type\": \"integer\"\r\n"
                + "}";

        SchemaRegistry factory = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12,
                builder -> builder.resourceLoaders(resourceLoaders -> resourceLoaders.resources(
                        Collections.singletonMap("https://www.example.com/schema/integer.json", otherSchema))));
        Schema jsonSchema = factory.getSchema(mainSchema);
        List<Error> messages = jsonSchema.validate("\"string\"", InputFormat.JSON);
        assertEquals(1, messages.size());
    }

    @Test
    void resolveSamePath() {
        String mainSchema = "{\r\n"
                + "  \"$id\": \"https://www.example.com/schema/test.json\",\r\n"
                + "  \"$ref\": \"integer.json\"\r\n"
                + "}";

        String otherSchema = "{\r\n"
                + "  \"type\": \"integer\"\r\n"
                + "}";

        SchemaRegistry factory = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12,
                builder -> builder.resourceLoaders(resourceLoaders -> resourceLoaders.resources(
                        Collections.singletonMap("https://www.example.com/schema/integer.json", otherSchema))));
        Schema jsonSchema = factory.getSchema(mainSchema);
        List<Error> messages = jsonSchema.validate("\"string\"", InputFormat.JSON);
        assertEquals(1, messages.size());
    }

    @Test
    void resolveParent() {
        String mainSchema = "{\r\n"
                + "  \"$id\": \"https://www.example.com/schema/test.json\",\r\n"
                + "  \"$ref\": \"../integer.json\"\r\n"
                + "}";
        
        String otherSchema = "{\r\n"
                + "  \"type\": \"integer\"\r\n"
                + "}";

        SchemaRegistry factory = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12,
                builder -> builder.resourceLoaders(resourceLoaders -> resourceLoaders.resources(
                        Collections.singletonMap("https://www.example.com/integer.json", otherSchema))));
        Schema jsonSchema = factory.getSchema(mainSchema);
        List<Error> messages = jsonSchema.validate("\"string\"", InputFormat.JSON);
        assertEquals(1, messages.size());
    }

    @Test
    void resolveComplex() {
        String mainSchema = "{\r\n"
                + "  \"$id\": \"https://www.example.com/schema/test.json\",\r\n"
                + "  \"$ref\": \"./hello/././world/../integer.json\"\r\n"
                + "}";
        
        String otherSchema = "{\r\n"
                + "  \"type\": \"integer\"\r\n"
                + "}";

        SchemaRegistry factory = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12,
                builder -> builder.resourceLoaders(resourceLoaders -> resourceLoaders.resources(
                        Collections.singletonMap("https://www.example.com/schema/hello/integer.json", otherSchema))));
        Schema jsonSchema = factory.getSchema(mainSchema);
        List<Error> messages = jsonSchema.validate("\"string\"", InputFormat.JSON);
        assertEquals(1, messages.size());
    }

    @Test
    void resolveNetworkPath() {
        String mainSchema = "{\r\n"
                + "  \"$id\": \"https://www.example.com/schema/test.json\",\r\n"
                + "  \"$ref\": \"//www.example.org/integer.json\"\r\n"
                + "}";

        String otherSchema = "{\r\n"
                + "  \"type\": \"integer\"\r\n"
                + "}";

        SchemaRegistry factory = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12,
                builder -> builder.resourceLoaders(resourceLoaders -> resourceLoaders.resources(
                        Collections.singletonMap("https://www.example.org/integer.json", otherSchema))));
        Schema jsonSchema = factory.getSchema(mainSchema);
        List<Error> messages = jsonSchema.validate("\"string\"", InputFormat.JSON);
        assertEquals(1, messages.size());
    }

    @Test
    void resolveRootPathWithDotSegmentsToEmbeddedSchema() {
        String mainSchema = "{\r\n"
                + "  \"$id\": \"https://a.com/x.json\",\r\n"
                + "  \"$ref\": \"/a/../c.json\",\r\n"
                + "  \"$defs\": {\r\n"
                + "    \"c\": {\r\n"
                + "      \"$id\": \"https://a.com/a/../c.json\",\r\n"
                + "      \"type\": \"integer\"\r\n"
                + "    }\r\n"
                + "  }\r\n"
                + "}";

        assertResolvesLocallyToInteger(mainSchema);
    }

    @Test
    void resolveRootIdWithDotSegments() {
        assertResolvesLocallyToInteger(
                "{\r\n"
                + "  \"$id\": \"https://a.com/a/../c.json\",\r\n"
                + "  \"$ref\": \"https://a.com/a/../c.json#/$defs/t\",\r\n"
                + "  \"$defs\": { \"t\": { \"type\": \"integer\" } }\r\n"
                + "}");
    }

    private void assertResolvesLocallyToInteger(String mainSchema) {
        SchemaRegistry factory = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12,
                builder -> builder.resourceLoaders(loaders -> loaders.values(values -> values.add(0, iri -> {
                    throw new AssertionError("Unexpected load of " + iri);
                }))));
        Schema schema = factory.getSchema(mainSchema);
        assertTrue(schema.validate("1", InputFormat.JSON).isEmpty());
        assertEquals(1, schema.validate("\"string\"", InputFormat.JSON).size());
    }

    @Test
    void classPathSlash() {
        SchemaRegistry factory = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2019_09);
        Schema schema = factory.getSchema(SchemaLocation.of("classpath:/schema/main/main.json"));
        String inputData = "{\r\n"
                + "  \"fields\": {\r\n"
                + "    \"ids\": {\r\n"
                + "      \"value\": {\r\n"
                + "        \"value\": 1\r\n"
                + "      }\r\n"
                + "    }\r\n"
                + "  }\r\n"
                + "}";
        assertFalse(schema.validate(inputData, InputFormat.JSON, OutputFormat.BOOLEAN));
    }

    @Test
    void classPathNoSlash() {
        SchemaRegistry factory = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2019_09);
        Schema schema = factory.getSchema(SchemaLocation.of("classpath:schema/main/main.json"));
        String inputData = "{\r\n"
                + "  \"fields\": {\r\n"
                + "    \"ids\": {\r\n"
                + "      \"value\": {\r\n"
                + "        \"value\": 1\r\n"
                + "      }\r\n"
                + "    }\r\n"
                + "  }\r\n"
                + "}";
        assertFalse(schema.validate(inputData, InputFormat.JSON, OutputFormat.BOOLEAN));
    }
    
    @Test
    void refSiblingId07AndBelow() {
        String schemaData = "{\r\n"
                + "  \"$id\": \"http://localhost:1234/sibling_id/base/\",\r\n"
                + "  \"definitions\": {\r\n"
                + "    \"foo\": {\r\n"
                + "      \"$id\": \"http://localhost:1234/sibling_id/foo.json\",\r\n"
                + "      \"type\": \"string\"\r\n"
                + "    },\r\n"
                + "    \"base_foo\": {\r\n"
                + "      \"$comment\": \"this canonical uri is http://localhost:1234/sibling_id/base/foo.json\",\r\n"
                + "      \"$id\": \"foo.json\",\r\n"
                + "      \"type\": \"number\"\r\n"
                + "    }\r\n"
                + "  },\r\n"
                + "  \"allOf\": [\r\n"
                + "    {\r\n"
                + "      \"$comment\": \"$ref resolves to http://localhost:1234/sibling_id/base/foo.json, not http://localhost:1234/sibling_id/foo.json\",\r\n"
                + "      \"$id\": \"http://localhost:1234/sibling_id/\",\r\n"
                + "      \"$ref\": \"foo.json\"\r\n"
                + "    }\r\n"
                + "  ]\r\n"
                + "}";
        SchemaRegistry factory = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_7);
        Schema schema = factory.getSchema(schemaData);
        String inputData = "1";
        assertTrue(schema.validate(inputData, InputFormat.JSON, OutputFormat.BOOLEAN));
    }

    @Test
    void refSiblingId201909AndAbove() {
        String schemaData = "{\r\n"
                + "  \"$id\": \"http://localhost:1234/sibling_id/base/\",\r\n"
                + "  \"definitions\": {\r\n"
                + "    \"foo\": {\r\n"
                + "      \"$id\": \"http://localhost:1234/sibling_id/foo.json\",\r\n"
                + "      \"type\": \"string\"\r\n"
                + "    },\r\n"
                + "    \"base_foo\": {\r\n"
                + "      \"$comment\": \"this canonical uri is http://localhost:1234/sibling_id/base/foo.json\",\r\n"
                + "      \"$id\": \"foo.json\",\r\n"
                + "      \"type\": \"number\"\r\n"
                + "    }\r\n"
                + "  },\r\n"
                + "  \"allOf\": [\r\n"
                + "    {\r\n"
                + "      \"$comment\": \"$ref resolves to http://localhost:1234/sibling_id/base/foo.json, not http://localhost:1234/sibling_id/foo.json\",\r\n"
                + "      \"$id\": \"http://localhost:1234/sibling_id/\",\r\n"
                + "      \"$ref\": \"foo.json\"\r\n"
                + "    }\r\n"
                + "  ]\r\n"
                + "}";
        SchemaRegistry factory = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2019_09);
        Schema schema = factory.getSchema(schemaData);
        String inputData = "\"a\"";
        assertTrue(schema.validate(inputData, InputFormat.JSON, OutputFormat.BOOLEAN));
    }

    @Test
    void refSiblingIdInner201909AndAbove() {
        String schemaData = "{\r\n"
                + "  \"$schema\": \"https://json-schema.org/draft/2020-12/schema\",\r\n"
                + "  \"$id\": \"http://example.com/schema-relative-uri-defs1.json\",\r\n"
                + "  \"properties\": {\r\n"
                + "    \"foo\": {\r\n"
                + "      \"$id\": \"schema-relative-uri-defs2.json\",\r\n"
                + "      \"$defs\": {\r\n"
                + "        \"inner\": {\r\n"
                + "          \"properties\": {\r\n"
                + "            \"bar\": {\r\n"
                + "              \"type\": \"string\"\r\n"
                + "            }\r\n"
                + "          }\r\n"
                + "        }\r\n"
                + "      },\r\n"
                + "      \"$ref\": \"#/$defs/inner\"\r\n"
                + "    }\r\n"
                + "  },\r\n"
                + "  \"$ref\": \"schema-relative-uri-defs2.json\"\r\n"
                + "}";
        SchemaRegistry factory = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2019_09);
        Schema schema = factory.getSchema(schemaData);
        String inputData = "{\r\n"
                + "  \"foo\": {\r\n"
                + "    \"bar\": \"a\"\r\n"
                + "  },\r\n"
                + "  \"bar\": \"a\"\r\n"
                + "}";
        assertTrue(schema.validate(inputData, InputFormat.JSON, OutputFormat.BOOLEAN));
    }
}
