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
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

import com.networknt.schema.ExecutionConfig;
import com.networknt.schema.ExecutionContext;
import com.networknt.schema.InputFormat;
import com.networknt.schema.OutputFormat;
import com.networknt.schema.Result;
import com.networknt.schema.Schema;
import com.networknt.schema.SchemaRegistry;
import com.networknt.schema.SpecificationVersion;
import com.networknt.schema.annotation.Annotation;
import com.networknt.schema.annotation.Annotations;
import com.networknt.schema.dialect.Dialect;
import com.networknt.schema.dialect.Dialects;
import com.networknt.schema.format.Format;

class PropertyNamesAnnotationTest {
    private static Stream<Arguments> cases() {
        return Stream.of(SpecificationVersion.DRAFT_6, SpecificationVersion.DRAFT_7,
                SpecificationVersion.DRAFT_2019_09, SpecificationVersion.DRAFT_2020_12)
                .flatMap(draft -> Stream.of(false, true).map(walk -> Arguments.of(draft, walk)));
    }

    @ParameterizedTest
    @MethodSource("cases")
    void propertyNamesDoesNotAnnotatePropertyValues(SpecificationVersion draft, boolean walk) {
        Schema schema = SchemaRegistry.withDefaultDialect(draft).getSchema(
                "{\"propertyNames\":{\"const\":\"foo\",\"title\":\"Foo\"}}");
        Result result = evaluate(schema, "{\"foo\":42}", walk);
        assertTrue(result.getErrors().isEmpty());
        assertTrue(titles(result).isEmpty());
    }

    @ParameterizedTest
    @MethodSource("cases")
    void valueAnnotationsArePreservedAfterWalkingNames(SpecificationVersion draft, boolean walk) {
        Schema schema = SchemaRegistry.withDefaultDialect(draft).getSchema(
                "{\"propertyNames\":{\"allOf\":[{\"title\":\"name\",\"minLength\":1}]},"
                        + " \"properties\":{\"foo\":{\"title\":\"first\"},\"bar\":{\"title\":\"second\"}}}");
        Result result = evaluate(schema, "{\"foo\":42,\"bar\":true}", walk);
        assertTrue(result.getErrors().isEmpty());
        assertEquals(Arrays.asList("first", "second"),
                titles(result).stream().sorted().collect(Collectors.toList()));
        assertTrue(result.getExecutionContext().getExecutionConfig().isAnnotationCollectionEnabled());
    }

    @ParameterizedTest
    @MethodSource("cases")
    void nameAssertionsStillReportTheirErrors(SpecificationVersion draft, boolean walk) {
        Schema schema = SchemaRegistry.withDefaultDialect(draft).getSchema(
                "{\"propertyNames\":{\"minLength\":4,\"title\":\"name\"}}");
        Result result = evaluate(schema, "{\"foo\":42}", walk);
        assertEquals(1, result.getErrors().size());
        assertEquals("propertyNames", result.getErrors().get(0).getKeyword());
        assertEquals("foo", result.getErrors().get(0).getProperty());
        assertTrue(result.getExecutionContext().getAnnotations().asMap().isEmpty());
        assertTrue(result.getExecutionContext().getExecutionConfig().isAnnotationCollectionEnabled());
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void customFormatSeesOriginalExecutionConfig(boolean walk) {
        class NameConfig extends ExecutionConfig {
            final String allowedName;

            NameConfig(String allowedName) {
                super(ExecutionConfig.builder().annotationCollectionEnabled(true).annotationCollectionFilter(k -> true)
                        .formatAssertionsEnabled(true));
                this.allowedName = allowedName;
            }
        }
        NameConfig config = new NameConfig("foo");
        Dialect dialect = Dialect.builder("urn:test:property-names", Dialects.getDraft202012())
                .format(new Format() {
                    @Override
                    public String getName() {
                        return "allowed-name";
                    }

                    @Override
                    public boolean matches(ExecutionContext context, String value) {
                        assertSame(config, context.getExecutionConfig());
                        return ((NameConfig) context.getExecutionConfig()).allowedName.equals(value);
                    }
                }).build();
        Schema schema = SchemaRegistry.withDialect(dialect).getSchema(
                "{\"propertyNames\":{\"format\":\"allowed-name\"}}");
        ExecutionContext context = new ExecutionContext(config);
        Result result = evaluate(schema, context, "{\"foo\":42,\"bar\":true}", walk);
        assertEquals(1, result.getErrors().size());
        assertEquals("bar", result.getErrors().get(0).getProperty());
        assertSame(config, context.getExecutionConfig());
        assertTrue(context.getAnnotations().asMap().isEmpty());
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void containsAnnotationsForNamesStayIsolatedEvenWhenRequiredForEvaluation(boolean walk) {
        Schema schema = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12).getSchema(
                "{\"propertyNames\":{\"contains\":true,\"minContains\":1,\"maxContains\":2,\"unevaluatedItems\":false},"
                        + " \"properties\":{\"foo\":{\"title\":\"value\"}}}");
        for (boolean collect : Arrays.asList(false, true)) {
            ExecutionContext context = schema.createExecutionContext();
            context.executionConfig(c -> c.annotationCollectionEnabled(collect).annotationCollectionFilter(k -> true));
            Result result = evaluate(schema, context, "{\"foo\":42}", walk);
            assertTrue(result.getErrors().isEmpty());
            List<String> keywords = context.getAnnotations().asMap().values().stream().flatMap(List::stream)
                    .filter(a -> "/foo".equals(a.getInstanceLocation().toString()))
                    .map(Annotation::getKeyword).collect(Collectors.toList());
            assertEquals(collect ? Collections.singletonList("title") : Collections.emptyList(), keywords);
        }
    }

    @Test
    void restoresCallerAnnotationsWhenNameEvaluationThrows() {
        Schema schema = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12).getSchema(
                "{\"propertyNames\":{\"title\":\"name\"}}");
        ExecutionContext context = schema.createExecutionContext();
        Annotations caller = context.getAnnotations();
        IllegalStateException failure = new IllegalStateException("annotation filter failed");
        context.executionConfig(c -> c.annotationCollectionEnabled(true).annotationCollectionFilter(keyword -> {
            if ("title".equals(keyword)) {
                throw failure;
            }
            return true;
        }));

        assertSame(failure, assertThrows(IllegalStateException.class,
                () -> evaluate(schema, context, "{\"foo\":42}", false)));
        assertSame(caller, context.getAnnotations());
    }

    private static Result evaluate(Schema schema, String input, boolean walk) {
        ExecutionContext context = schema.createExecutionContext();
        context.executionConfig(c -> c.annotationCollectionEnabled(true).annotationCollectionFilter(k -> true));
        return evaluate(schema, context, input, walk);
    }

    private static Result evaluate(Schema schema, ExecutionContext context, String input, boolean walk) {
        return walk ? schema.walk(context, input, InputFormat.JSON, OutputFormat.RESULT, true)
                : schema.validate(context, input, InputFormat.JSON, OutputFormat.RESULT);
    }

    private static List<String> titles(Result result) {
        return result.getExecutionContext().getAnnotations().asMap().values().stream()
                .flatMap(List::stream).filter(a -> "title".equals(a.getKeyword()) && a.isValid())
                .map(a -> (String) a.getValue()).collect(Collectors.toList());
    }
}
