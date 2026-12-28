/*
 * Copyright (c) 2026 the original author or authors.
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
package com.networknt.schema.keyword;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.stream.Stream;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import com.networknt.schema.ExecutionContext;
import com.networknt.schema.InputFormat;
import com.networknt.schema.OutputFormat;
import com.networknt.schema.Result;
import com.networknt.schema.Schema;
import com.networknt.schema.SchemaRegistry;
import com.networknt.schema.SpecificationVersion;

class PropertyNamesAnnotationTest {
    private static Stream<Arguments> cases() {
        return Stream.of(SpecificationVersion.DRAFT_6, SpecificationVersion.DRAFT_7,
                SpecificationVersion.DRAFT_2019_09, SpecificationVersion.DRAFT_2020_12)
                .flatMap(draft -> Stream.of(false, true).map(walk -> Arguments.of(draft, walk)));
    }

    @ParameterizedTest
    @MethodSource("cases")
    void propertyNamesDoesNotAnnotatePropertyValues(SpecificationVersion draft, boolean walk) {
        Schema schema = SchemaRegistry.withDefaultDialect(draft).getSchema("""
                {"propertyNames":{"const":"foo","title":"Foo"}}
                """);
        Result result = evaluate(schema, "{\"foo\":42}", walk);
        assertTrue(result.getErrors().isEmpty());
        assertTrue(titles(result).isEmpty());
    }

    @ParameterizedTest
    @MethodSource("cases")
    void valueAnnotationsArePreservedAfterWalkingNames(SpecificationVersion draft, boolean walk) {
        Schema schema = SchemaRegistry.withDefaultDialect(draft).getSchema("""
                {"propertyNames":{"allOf":[{"title":"name","minLength":1}]},
                 "properties":{"foo":{"title":"first"},"bar":{"title":"second"}}}
                """);
        Result result = evaluate(schema, "{\"foo\":42,\"bar\":true}", walk);
        assertTrue(result.getErrors().isEmpty());
        assertEquals(List.of("first", "second"), titles(result).stream().sorted().toList());
        assertTrue(result.getExecutionContext().getExecutionConfig().isAnnotationCollectionEnabled());
    }

    @ParameterizedTest
    @MethodSource("cases")
    void nameAssertionsStillReportTheirErrors(SpecificationVersion draft, boolean walk) {
        Schema schema = SchemaRegistry.withDefaultDialect(draft).getSchema("""
                {"propertyNames":{"minLength":4,"title":"name"}}
                """);
        Result result = evaluate(schema, "{\"foo\":42}", walk);
        assertEquals(1, result.getErrors().size());
        assertEquals("propertyNames", result.getErrors().get(0).getKeyword());
        assertEquals("foo", result.getErrors().get(0).getProperty());
        assertTrue(result.getExecutionContext().getExecutionConfig().isAnnotationCollectionEnabled());
    }

    private static Result evaluate(Schema schema, String input, boolean walk) {
        ExecutionContext context = schema.createExecutionContext();
        context.executionConfig(c -> c.annotationCollectionEnabled(true).annotationCollectionFilter(k -> true));
        return walk ? schema.walk(context, input, InputFormat.JSON, OutputFormat.RESULT, true)
                : schema.validate(context, input, InputFormat.JSON, OutputFormat.RESULT);
    }

    private static List<String> titles(Result result) {
        return result.getExecutionContext().getAnnotations().asMap().values().stream()
                .flatMap(List::stream).filter(a -> "title".equals(a.getKeyword()) && a.isValid())
                .map(a -> (String) a.getValue()).toList();
    }
}
