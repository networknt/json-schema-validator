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
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.networknt.schema.annotation.Annotation;
import com.networknt.schema.serialization.JsonMapperFactory;

class ContentVocabularyTest {

    private static final ObjectMapper MAPPER = JsonMapperFactory.getInstance();
    private static final String CONTENT_SCHEMA = "{\"contentEncoding\":\"base64\",\"contentMediaType\":\"application/json\","
            + "\"contentSchema\":{\"type\":\"number\"}}";

    private static Stream<SpecificationVersion> modernDrafts() {
        return Stream.of(SpecificationVersion.DRAFT_2019_09, SpecificationVersion.DRAFT_2020_12);
    }

    private static Stream<Arguments> nonStringInstances() {
        return modernDrafts().flatMap(draft -> Stream.of("42", "1.5", "true", "false", "null", "[]", "{}")
                .map(instance -> Arguments.of(draft, instance)));
    }

    @ParameterizedTest
    @MethodSource("nonStringInstances")
    void contentAnnotationsDoNotApplyToNonStrings(SpecificationVersion draft, String instance) throws Exception {
        Schema schema = SchemaRegistry.withDefaultDialect(draft).getSchema(CONTENT_SCHEMA);
        Result result = validate(schema, instance);
        assertTrue(result.getErrors().isEmpty());
        assertTrue(contentAnnotations(result).isEmpty());
    }

    @ParameterizedTest
    @EnumSource(value = SpecificationVersion.class, names = {"DRAFT_2019_09", "DRAFT_2020_12"})
    void contentKeywordsAreOnlyAnnotations(SpecificationVersion draft) throws Exception {
        Schema schema = SchemaRegistry.withDefaultDialect(draft).getSchema(CONTENT_SCHEMA);
        // Neither invalid base64 nor decoded content that fails the content schema
        // may invalidate the enclosing string.
        for (String instance : Arrays.asList("\"not base64!\"", "\"e30=\"", "\"NDI=\"", "\"\"")) {
            Result result = validate(schema, instance);
            assertTrue(result.getErrors().isEmpty());
            assertEquals(MAPPER.readTree(CONTENT_SCHEMA), MAPPER.valueToTree(contentAnnotations(result)));
        }
    }

    @ParameterizedTest
    @MethodSource("modernDrafts")
    void byteArrayPropertyCollectsStringContentAnnotations(SpecificationVersion draft) throws Exception {
        Schema schema = SchemaRegistry.withDefaultDialect(draft).getSchema(
                "{\"properties\":{\"payload\":{\"type\":\"string\",\"contentEncoding\":\"base64\","
                        + "\"contentMediaType\":\"application/json\",\"contentSchema\":{\"type\":\"number\"}}}}");
        JsonNode instance = MAPPER.valueToTree(Collections.singletonMap("payload", new byte[] { '4', '2' }));
        Result result = schema.validate(instance, OutputFormat.RESULT, ContentVocabularyTest::enableAnnotations);
        assertTrue(result.getErrors().isEmpty());
        assertEquals(MAPPER.readTree(CONTENT_SCHEMA), MAPPER.valueToTree(contentAnnotations(result)));
    }

    private static Stream<Arguments> withoutStringSiblingMediaType() {
        return modernDrafts().flatMap(draft -> Stream.of(
                "{\"contentSchema\":{\"type\":\"number\"}}",
                "{\"contentMediaType\":42,\"contentSchema\":true}",
                "{\"contentEncoding\":\"base64\",\"contentSchema\":{\"type\":\"number\"}}",
                "{\"allOf\":[{\"contentMediaType\":\"application/json\"},{\"contentSchema\":{\"type\":\"number\"}}]}",
                "{\"contentMediaType\":\"application/json\",\"allOf\":[{\"contentSchema\":{\"type\":\"number\"}}]}")
                .map(schema -> Arguments.of(draft, schema)));
    }

    @ParameterizedTest
    @MethodSource("withoutStringSiblingMediaType")
    void contentSchemaRequiresMediaTypeInSameSchemaObject(SpecificationVersion draft, String data) throws Exception {
        Schema schema = SchemaRegistry.withDefaultDialect(draft).getSchema(data);
        Result result = validate(schema, "\"42\"");
        assertTrue(result.getErrors().isEmpty());
        assertFalse(contentAnnotations(result).containsKey("contentSchema"));
    }

    private static Stream<Arguments> booleanSchemas() {
        return modernDrafts().flatMap(draft -> Stream.of(true, false)
                .map(value -> Arguments.of(draft, value)));
    }

    @ParameterizedTest
    @MethodSource("booleanSchemas")
    void booleanContentSchemasArePreserved(SpecificationVersion draft, boolean value) throws Exception {
        Schema schema = SchemaRegistry.withDefaultDialect(draft).getSchema(
                "{\"contentMediaType\":\"application/json\",\"contentSchema\":" + value + "}");
        Result result = validate(schema, "\"42\"");
        assertTrue(result.getErrors().isEmpty());
        assertEquals(MAPPER.readTree(Boolean.toString(value)),
                MAPPER.valueToTree(contentAnnotations(result).get("contentSchema")));

        JsonNode output = MAPPER.valueToTree(schema.validate("\"42\"", InputFormat.JSON, OutputFormat.LIST,
                ContentVocabularyTest::enableAnnotations));
        assertEquals(MAPPER.readTree(Boolean.toString(value)),
                output.path("details").get(0).path("annotations").path("contentSchema"));
    }

    @ParameterizedTest
    @EnumSource(value = SpecificationVersion.class, names = {"DRAFT_2019_09", "DRAFT_2020_12"})
    void annotationFilterDoesNotRequireCollectingMediaType(SpecificationVersion draft) throws Exception {
        Schema schema = SchemaRegistry.withDefaultDialect(draft).getSchema(CONTENT_SCHEMA);
        Result result = schema.validate(MAPPER.readTree("\"42\""), OutputFormat.RESULT,
                context -> context.executionConfig(config -> config.annotationCollectionEnabled(true)
                        .annotationCollectionFilter("contentSchema"::equals)));
        assertTrue(result.getErrors().isEmpty());
        assertEquals(Collections.singletonMap("contentSchema", MAPPER.readTree("{\"type\":\"number\"}")),
                contentAnnotations(result));
    }

    @ParameterizedTest
    @EnumSource(value = SpecificationVersion.class, names = {"DRAFT_2019_09", "DRAFT_2020_12"})
    void mixedInstanceLocationsDuringValidatingWalk(SpecificationVersion draft) throws Exception {
        Schema schema = SchemaRegistry.withDefaultDialect(draft).getSchema(
                "{\"items\":" + CONTENT_SCHEMA + "}");
        Result result = schema.walk(MAPPER.readTree("[\"42\",42,\"not base64!\",null]"), true,
                ContentVocabularyTest::enableAnnotations);
        assertTrue(result.getErrors().isEmpty());
        List<String> locations = result.getExecutionContext().getAnnotations().asMap().values().stream()
                .flatMap(List::stream).filter(a -> a.getKeyword().startsWith("content"))
                .map(a -> a.getInstanceLocation().toString()).sorted().collect(Collectors.toList());
        assertEquals(Arrays.asList("/0", "/0", "/0", "/2", "/2", "/2"), locations);
    }

    @ParameterizedTest
    @EnumSource(value = SpecificationVersion.class, names = {"DRAFT_2019_09", "DRAFT_2020_12"})
    void disabledAnnotationCollectionDoesNotValidateContent(SpecificationVersion draft) throws Exception {
        Schema schema = SchemaRegistry.withDefaultDialect(draft).getSchema(CONTENT_SCHEMA);
        Result result = schema.validate(MAPPER.readTree("\"not base64!\""), OutputFormat.RESULT,
                context -> context.executionConfig(config -> config.annotationCollectionEnabled(false)));
        assertTrue(result.getErrors().isEmpty());
        assertTrue(contentAnnotations(result).isEmpty());
    }

    @ParameterizedTest
    @ValueSource(strings = { "", "  ", "\t\r\n" })
    void draft7RejectsMissingJsonValue(String content) throws Exception {
        Schema schema = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_7).getSchema(
                "{\"contentMediaType\":\"application/json\"}");
        assertOnlyError(validate(schema, MAPPER.writeValueAsString(content)), "contentMediaType");
    }

    @ParameterizedTest
    @ValueSource(strings = { "{}", "null", "\"\"" })
    void draft7AcceptsJsonValue(String content) throws Exception {
        Schema schema = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_7).getSchema(
                "{\"contentMediaType\":\"application/json\"}");
        assertTrue(validate(schema, MAPPER.writeValueAsString(content)).getErrors().isEmpty());
    }

    @Test
    void draft7ValidatesBase64JsonContent() throws Exception {
        Schema schema = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_7).getSchema(
                "{\"contentEncoding\":\"base64\",\"contentMediaType\":\"application/json\"}");
        assertOnlyError(validate(schema, "\"not base64!\""), "contentEncoding");
        assertOnlyError(validate(schema, "\"bm90IGpzb24=\""), "contentMediaType");
        assertOnlyError(validate(schema, "\"IA==\""), "contentMediaType"); // Decodes to one space.
        assertOnlyError(validate(schema, "\"\""), "contentMediaType");
        assertTrue(validate(schema, "\"NDI=\"").getErrors().isEmpty());
        assertTrue(contentAnnotations(validate(schema, "42")).isEmpty());
    }

    private static void assertOnlyError(Result result, String keyword) {
        assertEquals(1, result.getErrors().size());
        assertEquals(keyword, result.getErrors().get(0).getKeyword());
    }

    private static Result validate(Schema schema, String instance) throws Exception {
        return schema.validate(MAPPER.readTree(instance), OutputFormat.RESULT, ContentVocabularyTest::enableAnnotations);
    }

    private static void enableAnnotations(ExecutionContext context) {
        context.executionConfig(config -> config.annotationCollectionEnabled(true).annotationCollectionFilter(k -> true));
    }

    private static Map<String, Object> contentAnnotations(Result result) {
        Map<String, Object> annotations = new LinkedHashMap<>();
        for (List<Annotation> entries : result.getExecutionContext().getAnnotations().asMap().values()) {
            for (Annotation annotation : entries) {
                if (annotation.isValid() && annotation.getKeyword().startsWith("content")) {
                    assertFalse(annotations.containsKey(annotation.getKeyword()));
                    annotations.put(annotation.getKeyword(), annotation.getValue());
                }
            }
        }
        return annotations;
    }
}
