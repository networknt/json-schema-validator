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

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import com.networknt.schema.dialect.Dialect;
import com.networknt.schema.dialect.Dialects;
import com.networknt.schema.keyword.AnnotationKeyword;

/**
 * UnevaluatedItemsValidatorTest.
 */
class UnevaluatedItemsValidatorTest {
    @Test
    void unevaluatedItemsFalse() {
        String schemaData = "{\r\n"
                + "  \"oneOf\": [\r\n"
                + "    { \r\n"
                + "      \"type\" : \"array\" ,\r\n"
                + "      \"prefixItems\" : [\r\n"
                + "        { \"type\" : \"integer\" }\r\n"
                + "      ]\r\n"
                + "    }\r\n"
                + "  ],\r\n"
                + "  \"unevaluatedItems\" : false\r\n"
                + "}";
        String inputData = "[1,2,3]";
        Schema schema = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12).getSchema(schemaData);
        List<Error> messages = schema.validate(inputData, InputFormat.JSON);
        assertEquals(2, messages.size());
        List<Error> assertions = messages.stream().collect(Collectors.toList());
        assertEquals("unevaluatedItems", assertions.get(0).getKeyword());
        assertEquals("", assertions.get(0).getInstanceLocation().toString());
        assertEquals("/unevaluatedItems", assertions.get(0).getEvaluationPath().toString());
        assertEquals("unevaluatedItems", assertions.get(1).getKeyword());
        assertEquals("", assertions.get(1).getInstanceLocation().toString());
        assertEquals("/unevaluatedItems", assertions.get(1).getEvaluationPath().toString());
    }

    @Test
    void unevaluatedItemsSchema() {
        String schemaData = "{\r\n"
                + "  \"oneOf\": [\r\n"
                + "    { \r\n"
                + "      \"type\" : \"array\" ,\r\n"
                + "      \"prefixItems\" : [\r\n"
                + "        { \"type\" : \"integer\" }\r\n"
                + "      ]\r\n"
                + "    }\r\n"
                + "  ],\r\n"
                + "  \"unevaluatedItems\" : { \"type\" : \"string\" }\r\n"
                + "}";
        String inputData = "[1,2,3]";
        Schema schema = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12).getSchema(schemaData);
        List<Error> messages = schema.validate(inputData, InputFormat.JSON);
        assertEquals(2, messages.size());
        List<Error> assertions = messages.stream().collect(Collectors.toList());
        assertEquals("type", assertions.get(0).getKeyword());
        assertEquals("/1", assertions.get(0).getInstanceLocation().toString());
        assertEquals("/unevaluatedItems/type", assertions.get(0).getEvaluationPath().toString());
        assertEquals("type", assertions.get(1).getKeyword());
        assertEquals("/2", assertions.get(1).getInstanceLocation().toString());
        assertEquals("/unevaluatedItems/type", assertions.get(1).getEvaluationPath().toString());
    }

    static Stream<Arguments> unknownKeywordThatSharesApplicatorName() {
        String additionalItemsRoot = "{\r\n"
                + "  \"$schema\" : \"https://json-schema.org/draft/2019-09/schema\",\r\n"
                + "  \"$id\" : \"https://www.example.org/root-unknown-additional-items.json\",\r\n"
                + "  \"$ref\" : \"sub-2020-additional-items.json\",\r\n"
                + "  \"unevaluatedItems\" : false\r\n"
                + "}";
        String additionalItemsSub = "{\r\n"
                + "  \"$schema\" : \"https://json-schema.org/draft/2020-12/schema\",\r\n"
                + "  \"$id\" : \"https://www.example.org/sub-2020-additional-items.json\",\r\n"
                + "  \"additionalItems\" : true\r\n"
                + "}";
        String containsRoot = "{\r\n"
                + "  \"$schema\" : \"https://json-schema.org/draft/2020-12/schema\",\r\n"
                + "  \"$id\" : \"https://www.example.org/root-unknown-contains.json\",\r\n"
                + "  \"allOf\" : [ { \"$ref\" : \"sub-draft4-contains.json\" } ],\r\n"
                + "  \"unevaluatedItems\" : false\r\n"
                + "}";
        String containsSub = "{\r\n"
                + "  \"$schema\" : \"http://json-schema.org/draft-04/schema#\",\r\n"
                + "  \"id\" : \"https://www.example.org/sub-draft4-contains.json\",\r\n"
                + "  \"contains\" : false\r\n"
                + "}";
        return Stream.of(
                Arguments.of("unknown additionalItems in a 2020-12 subschema",
                        "https://www.example.org/root-unknown-additional-items.json",
                        Map.of("https://www.example.org/root-unknown-additional-items.json", additionalItemsRoot,
                                "https://www.example.org/sub-2020-additional-items.json", additionalItemsSub),
                        "[1,2]"),
                Arguments.of("unknown contains in a Draft 4 subschema",
                        "https://www.example.org/root-unknown-contains.json",
                        Map.of("https://www.example.org/root-unknown-contains.json", containsRoot,
                                "https://www.example.org/sub-draft4-contains.json", containsSub),
                        "[1,2]"));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("unknownKeywordThatSharesApplicatorName")
    void annotationCollectionDoesNotChangeUnknownKeywordResult(String description, String rootIri,
            Map<String, String> schemas, String inputData) {
        List<String> withoutAnnotations = validateUnknownKeywordSchema(rootIri, schemas, inputData, false);
        List<String> withAnnotations = validateUnknownKeywordSchema(rootIri, schemas, inputData, true);
        assertEquals(2, withoutAnnotations.size());
        assertEquals(withoutAnnotations, withAnnotations);
    }

    static Stream<Arguments> documentContainerRootFieldThatSharesApplicatorName() {
        String rootIri = "https://www.example.org/root-container-additional-items.json";
        String containerIri = "https://www.example.org/container-2020-additional-items.json";
        String root = "{\r\n"
                + "  \"$schema\" : \"https://json-schema.org/draft/2019-09/schema\",\r\n"
                + "  \"$id\" : \"" + rootIri + "\",\r\n"
                + "  \"allOf\" : [\r\n"
                + "    { \"$ref\" : \"container-2020-additional-items.json#/$defs/x\" },\r\n"
                + "    { \"$ref\" : \"container-2020-additional-items.json\" }\r\n"
                + "  ],\r\n"
                + "  \"unevaluatedItems\" : false\r\n"
                + "}";
        String container = "{\r\n"
                + "  \"$schema\" : \"https://json-schema.org/draft/2020-12/schema\",\r\n"
                + "  \"$id\" : \"" + containerIri + "\",\r\n"
                + "  \"additionalItems\" : true,\r\n"
                + "  \"$defs\" : { \"x\" : {} }\r\n"
                + "}";
        return Stream.of(Arguments.of("unknown additionalItems root field of a document container", rootIri,
                Map.of(rootIri, root, containerIri, container), "[1,2]"));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("documentContainerRootFieldThatSharesApplicatorName")
    void annotationCollectionDoesNotChangeDocumentContainerRootFieldResult(String description, String rootIri,
            Map<String, String> schemas, String inputData) {
        List<String> withoutAnnotations = validateUnknownKeywordSchema(rootIri, schemas, inputData, false);
        List<String> withAnnotations = validateUnknownKeywordSchema(rootIri, schemas, inputData, true);
        assertEquals(2, withoutAnnotations.size());
        assertEquals(withoutAnnotations, withAnnotations);
    }

    /**
     * Walking with validation drops the annotations of a failed branch, just as
     * validation does, so unevaluatedItems sees the same evaluated items in both.
     */
    @Test
    void walkMatchesValidateWhenAFailedBranchDropsItemAnnotations() {
        String schemaData = "{\"anyOf\":[{\"items\":true,\"minItems\":3},{\"prefixItems\":[true]}],"
                + "\"unevaluatedItems\":false}";
        String inputData = "[1,2]";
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
    void annotationCollectionDoesNotChangeRegisteredAnnotationKeywordResult() {
        String rootIri = "https://www.example.org/root-registered-additional-items.json";
        String subIri = "https://www.example.org/sub-registered-additional-items.json";
        String root = "{\r\n"
                + "  \"$schema\" : \"https://json-schema.org/draft/2019-09/schema\",\r\n"
                + "  \"$id\" : \"" + rootIri + "\",\r\n"
                + "  \"$ref\" : \"" + subIri + "\",\r\n"
                + "  \"unevaluatedItems\" : false\r\n"
                + "}";
        String sub = "{\r\n"
                + "  \"$schema\" : \"https://json-schema.org/draft/2020-12/schema\",\r\n"
                + "  \"$id\" : \"" + subIri + "\",\r\n"
                + "  \"additionalItems\" : true\r\n"
                + "}";
        Dialect custom = Dialect.builder(Dialects.getDraft202012())
                .keyword(new AnnotationKeyword("additionalItems")).build();
        SchemaRegistry schemaRegistry = SchemaRegistry.withDialects(
                List.of(Dialects.getDraft201909(), custom),
                builder -> builder.schemas(Map.of(rootIri, root, subIri, sub)));
        List<String> withoutAnnotations = validateUnknownKeywordSchema(schemaRegistry, rootIri, "[1,2]", false);
        List<String> withAnnotations = validateUnknownKeywordSchema(schemaRegistry, rootIri, "[1,2]", true);
        assertEquals(2, withoutAnnotations.size());
        assertEquals(withoutAnnotations, withAnnotations);
    }

    private List<String> validateUnknownKeywordSchema(String rootIri, Map<String, String> schemas, String inputData,
            boolean collectAnnotations) {
        SchemaRegistry schemaRegistry = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2019_09,
                builder -> builder.schemas(schemas));
        return validateUnknownKeywordSchema(schemaRegistry, rootIri, inputData, collectAnnotations);
    }

    private List<String> validateUnknownKeywordSchema(SchemaRegistry schemaRegistry, String rootIri, String inputData,
            boolean collectAnnotations) {
        Schema schema = schemaRegistry.getSchema(SchemaLocation.of(rootIri));
        return schema.validate(inputData, InputFormat.JSON,
                executionContext -> executionContext.executionConfig(config -> config
                        .annotationCollectionEnabled(collectAnnotations).annotationCollectionFilter(keyword -> true)))
                .stream().map(error -> error.getKeyword() + "|" + error.getInstanceLocation() + "|"
                        + error.getEvaluationPath())
                .collect(Collectors.toList());
    }

    static Stream<Arguments> containsArguments() {
        String contains = "{\"contains\":{\"type\":\"string\"},\"unevaluatedItems\":false}";
        String tuple = "\":[true],\"contains\":{\"type\":\"string\"},\"unevaluatedItems\":{\"type\":\"integer\"}}";
        return Stream.of(
                // "contains" only evaluates items since Draft 2020-12
                Arguments.of(SpecificationVersion.DRAFT_2019_09, contains, "[\"a\"]", 1),
                Arguments.of(SpecificationVersion.DRAFT_2020_12, contains, "[\"a\"]", 0),
                Arguments.of(SpecificationVersion.DRAFT_2019_09, contains, "[\"a\",1]", 2),
                Arguments.of(SpecificationVersion.DRAFT_2020_12, contains, "[\"a\",1]", 1),
                Arguments.of(SpecificationVersion.DRAFT_2019_09, "{\"items" + tuple, "[\"a\",1,\"b\"]", 1),
                Arguments.of(SpecificationVersion.DRAFT_2019_09, "{\"items" + tuple, "[\"a\",1,2]", 0),
                Arguments.of(SpecificationVersion.DRAFT_2020_12, "{\"prefixItems" + tuple, "[\"a\",1,\"b\"]", 0));
    }

    @ParameterizedTest
    @MethodSource("containsArguments")
    void containsEvaluatesItemsSinceDraft202012(SpecificationVersion version, String schemaData, String inputData,
            int expectedErrors) {
        Schema schema = SchemaRegistry.withDefaultDialect(version).getSchema(schemaData);
        List<Error> messages = schema.validate(inputData, InputFormat.JSON);
        assertEquals(expectedErrors, messages.size(), () -> messages.toString());
    }
}
