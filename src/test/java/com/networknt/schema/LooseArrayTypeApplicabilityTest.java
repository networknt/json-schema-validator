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

import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import tools.jackson.databind.JsonNode;
import com.networknt.schema.annotation.Annotation;
import com.networknt.schema.dialect.Dialect;
import com.networknt.schema.dialect.Dialects;
import com.networknt.schema.keyword.NonValidationKeyword;
import com.networknt.schema.serialization.JsonMapperFactory;
import com.networknt.schema.vocabulary.Vocabulary;

class LooseArrayTypeApplicabilityTest {
    private static Schema schema(SpecificationVersion version, boolean loose, String text) {
        return SchemaRegistry.withDefaultDialect(version, builder -> builder.schemaRegistryConfig(
                SchemaRegistryConfig.builder().typeLoose(loose).build())).getSchema(text);
    }

    static Stream<SpecificationVersion> allDrafts() {
        return Stream.of(SpecificationVersion.DRAFT_4, SpecificationVersion.DRAFT_6,
                SpecificationVersion.DRAFT_7, SpecificationVersion.DRAFT_2019_09,
                SpecificationVersion.DRAFT_2020_12);
    }

    static Stream<Arguments> allowedScalars() {
        return allDrafts().flatMap(draft -> Stream.of(
                Arguments.of(draft, "[\"string\",\"array\"]", "\"abc\""),
                Arguments.of(draft, "[\"array\",\"string\"]", "\"abc\""),
                Arguments.of(draft, "[\"integer\",\"array\"]", "5"),
                Arguments.of(draft, "[\"number\",\"array\"]", "5"),
                Arguments.of(draft, "[\"number\",\"array\"]", "5.5"),
                Arguments.of(draft, "[\"boolean\",\"array\"]", "true"),
                Arguments.of(draft, "[\"boolean\",\"array\"]", "\"true\""),
                Arguments.of(draft, "[\"integer\",\"array\"]", "\"5\""),
                Arguments.of(draft, "[\"null\",\"array\"]", "null"),
                Arguments.of(draft, "[\"object\",\"array\"]", "{}"),
                Arguments.of(draft, "\"string\"", "\"abc\""),
                Arguments.of(draft, "[\"string\",\"number\"]", "\"abc\"")));
    }

    @ParameterizedTest
    @MethodSource("allowedScalars")
    void explicitNonArrayAlternativesPreventArrayConstraints(SpecificationVersion draft, String type, String input) {
        String text = "{\"type\":" + type + ",\"minItems\":2,\"maxItems\":0";
        if (draft != SpecificationVersion.DRAFT_2020_12) {
            text += ",\"items\":{\"type\":\"null\",\"enum\":[\"never\"]}";
        }
        Schema schema = schema(draft, true, text + "}");
        assertTrue(schema.validate(input, InputFormat.JSON).isEmpty());
        assertTrue(schema.walk(input, InputFormat.JSON, true).getErrors().isEmpty());
    }

    @ParameterizedTest
    @MethodSource("allDrafts")
    void singletonCountsRemainWhenArrayIsOnlyMatchingType(SpecificationVersion draft) {
        for (String type : new String[] { "\"array\"", "[\"boolean\",\"array\"]" }) {
            String text = "{\"type\":" + type + ",\"minItems\":2,\"maxItems\":0}";
            Schema loose = schema(draft, true, text);
            assertEquals(2, loose.validate("5", InputFormat.JSON).size());
            assertEquals(2, loose.walk("5", InputFormat.JSON, true).getErrors().size());
            assertEquals(2, loose.validate("[5]", InputFormat.JSON).size());
        }
        Schema untyped = schema(draft, true, "{\"minItems\":2,\"maxItems\":0}");
        assertEquals(2, untyped.validate("5", InputFormat.JSON).size());
        assertEquals(2, untyped.walk("5", InputFormat.JSON, true).getErrors().size());
        Schema strict = schema(draft, false, "{\"type\":[\"string\",\"array\"],\"minItems\":2,\"maxItems\":0}");
        assertTrue(strict.validate("\"abc\"", InputFormat.JSON).isEmpty());
        assertTrue(strict.walk("\"abc\"", InputFormat.JSON, true).getErrors().isEmpty());
        assertEquals(2, strict.validate("[5]", InputFormat.JSON).size());
    }

    @Test
    void legacyItemsStillApplyWhenNoOtherTypeMatchesOrTypeIsAbsent() {
        for (String text : new String[] { "{\"items\":{\"type\":\"integer\"}}",
                "{\"type\":[\"boolean\",\"array\"],\"items\":{\"type\":\"integer\"}}" }) {
            Schema schema = schema(SpecificationVersion.DRAFT_7, true, text);
            assertEquals(1, schema.validate("\"abc\"", InputFormat.JSON).size());
            assertEquals(1, schema.walk("\"abc\"", InputFormat.JSON, true).getErrors().size());
            assertTrue(schema.validate("5", InputFormat.JSON).isEmpty());
        }
        Schema schema = schema(SpecificationVersion.DRAFT_7, true,
                "{\"type\":[\"string\",\"array\"],\"items\":[{\"type\":\"integer\"}]}");
        assertTrue(schema.validate("\"abc\"", InputFormat.JSON).isEmpty());
        assertTrue(schema.walk("\"abc\"", InputFormat.JSON, true).getErrors().isEmpty());
        assertEquals(1, schema.validate("[\"abc\"]", InputFormat.JSON).size());
        assertEquals(1, schema.walk("[\"abc\"]", InputFormat.JSON, true).getErrors().size());
    }

    @Test
    void jacksonBinaryValueUsesSameTypeClassificationAsTypeValidator() {
        Schema schema = schema(SpecificationVersion.DRAFT_7, true,
                "{\"type\":[\"array\",\"integer\",\"string\"],\"minItems\":2,\"items\":{\"type\":\"integer\"}}");
        JsonNode binary = JsonMapperFactory.getInstance().valueToTree(new byte[] { 1, 2, 3 });
        assertTrue(schema.validate(binary).isEmpty());
        assertTrue(schema.walk(binary, true).getErrors().isEmpty());
        Schema arrayOrInteger = schema(SpecificationVersion.DRAFT_7, true,
                "{\"type\":[\"array\",\"integer\"],\"minItems\":2}");
        assertEquals(1, arrayOrInteger.validate(binary).size());
        assertEquals(1, arrayOrInteger.walk(binary, true).getErrors().size());
    }

    @Test
    void scalarAlternativeDoesNotCollectItemsAnnotation() {
        Schema schema = schema(SpecificationVersion.DRAFT_2019_09, true,
                "{\"type\":[\"array\",\"string\"],\"items\":{}}");
        for (boolean walk : new boolean[] { false, true }) {
            for (String input : new String[] { "\"abc\"", "[\"abc\"]" }) {
                Result result = walk
                        ? schema.walk(input, InputFormat.JSON, true,
                                context -> context.executionConfig(config -> config.annotationCollectionEnabled(true)
                                        .annotationCollectionFilter(keyword -> true)))
                        : schema.validate(input, InputFormat.JSON, OutputFormat.RESULT,
                                context -> context.executionConfig(config -> config.annotationCollectionEnabled(true)
                                        .annotationCollectionFilter(keyword -> true)));
                assertTrue(result.getErrors().isEmpty());
                List<Annotation> items = result.getExecutionContext().getAnnotations().asMap().values().stream()
                        .flatMap(List::stream).filter(annotation -> "items".equals(annotation.getKeyword()))
                        .collect(Collectors.toList());
                if (input.startsWith("[")) {
                    assertEquals(1, items.size());
                    assertEquals(Boolean.TRUE, items.get(0).getValue());
                } else {
                    assertEquals(0, items.size());
                }
            }
        }
    }

    @Test
    void recursiveArrayUnionTerminatesOnAllowedScalar() {
        Schema schema = schema(SpecificationVersion.DRAFT_7, true,
                "{\"type\":[\"integer\",\"array\"],\"items\":{\"$ref\":\"#\"}}");
        assertTrue(schema.validate("[[5]]", InputFormat.JSON,
                context -> context.executionConfig(config -> config.maxEvaluationDepth(16))).isEmpty());
        assertTrue(schema.walk("[[5]]", InputFormat.JSON, true,
                context -> context.executionConfig(config -> config.maxEvaluationDepth(16))).getErrors().isEmpty());
    }

    @Test
    void nullableDialectAlreadyAllowsNull() {
        Dialect dialect = Dialect.builder(Dialects.getDraft202012())
                .keyword(new NonValidationKeyword("nullable")).build();
        Schema schema = SchemaRegistry.withDialect(dialect, builder -> builder.schemaRegistryConfig(
                SchemaRegistryConfig.builder().typeLoose(true).build()))
                .getSchema("{\"type\":\"array\",\"nullable\":true,\"minItems\":2}");
        assertTrue(schema.validate("null", InputFormat.JSON).isEmpty());
        assertTrue(schema.walk("null", InputFormat.JSON, true).getErrors().isEmpty());
    }
    @Test
    void annotationOnlyTypeDoesNotSuppressLegacyItems() {
        Dialect dialect = Dialect.builder(Dialects.getDraft201909())
                .vocabularies(vocabularies -> vocabularies.remove(Vocabulary.DRAFT_2019_09_VALIDATION.getId()))
                .build();
        SchemaRegistry registry = SchemaRegistry.withDialect(dialect, builder -> builder.schemaRegistryConfig(
                SchemaRegistryConfig.builder().typeLoose(true).build()));
        for (String type : new String[] { "\"string\"", "[\"array\",\"integer\"]" }) {
            Schema schema = registry.getSchema("{\"type\":" + type + ",\"items\":false}");
            for (String input : new String[] { "5", "[5]" }) {
                List<Error> validation = schema.validate(input, InputFormat.JSON);
                assertEquals(1, validation.size());
                assertEquals("false", validation.get(0).getKeyword());
                assertEquals(validation, schema.walk(input, InputFormat.JSON, true).getErrors());
            }
        }
    }
}
