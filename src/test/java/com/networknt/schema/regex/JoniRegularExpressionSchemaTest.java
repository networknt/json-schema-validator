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
package com.networknt.schema.regex;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import com.networknt.schema.Error;
import com.networknt.schema.InputFormat;
import com.networknt.schema.Schema;
import com.networknt.schema.SchemaException;
import com.networknt.schema.SchemaRegistry;
import com.networknt.schema.SchemaRegistryConfig;
import com.networknt.schema.SpecificationVersion;

/**
 * Tests for JoniRegularExpressionFactory through a schema.
 */
class JoniRegularExpressionSchemaTest {
    private static final SchemaRegistry REGISTRY = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12,
            builder -> builder.schemaRegistryConfig(SchemaRegistryConfig.builder()
                    .regularExpressionFactory(JoniRegularExpressionFactory.getInstance()).build()));

    @ParameterizedTest
    @ValueSource(strings = { "(?#comment)a", "(?i)abc" })
    void invalidGroupShouldFailToLoadPattern(String regex) {
        assertThrows(SchemaException.class, () -> REGISTRY.getSchema("{\"pattern\":\"" + regex + "\"}"));
    }

    @ParameterizedTest
    @ValueSource(strings = { "(?#comment)a", "(?i)abc" })
    void invalidGroupShouldFailToLoadPatternProperties(String regex) {
        assertThrows(SchemaException.class,
                () -> REGISTRY.getSchema("{\"patternProperties\":{\"" + regex + "\":{}}}"));
    }

    @ParameterizedTest
    @ValueSource(strings = { "(?i:abc)", "(?m:^abc$)" })
    void validGroupShouldLoad(String regex) {
        assertDoesNotThrow(() -> REGISTRY.getSchema("{\"pattern\":\"" + regex + "\"}"));
        assertDoesNotThrow(() -> REGISTRY.getSchema("{\"patternProperties\":{\"" + regex + "\":{}}}"));
    }

    @ParameterizedTest
    @ValueSource(strings = { "(?#comment)a", "(?i)abc" })
    void regexFormatShouldReportInvalidGroupOnlyWithAssertions(String regex) {
        Schema schema = REGISTRY.getSchema("{\"format\":\"regex\"}");
        String instance = "\"" + regex + "\"";
        assertTrue(schema.validate(instance, InputFormat.JSON).isEmpty());
        List<Error> errors = schema.validate(instance, InputFormat.JSON, executionContext -> executionContext
                .executionConfig(executionConfig -> executionConfig.formatAssertionsEnabled(true)));
        assertEquals(1, errors.size());
        assertEquals("format", errors.get(0).getKeyword());
    }

    @ParameterizedTest
    @ValueSource(strings = { "a\\nb", "a\\rb", "a\\u2028b", "a\\u2029b", "a\\r\\nb" })
    void dollarShouldMatchBeforeLineTerminatorOnlyInMultilineGroup(String value) {
        String instance = "\"" + value + "\"";
        assertTrue(REGISTRY.getSchema("{\"pattern\":\"(?m:^a.*$)\"}").validate(instance, InputFormat.JSON).isEmpty());
        assertFalse(REGISTRY.getSchema("{\"pattern\":\"^a.*$\"}").validate(instance, InputFormat.JSON).isEmpty());
    }

    @ParameterizedTest
    @ValueSource(strings = { "a\\n", "a\\r", "a\\u2028", "a\\u2029", "a\\r\\n" })
    void caretShouldMatchAfterFinalLineTerminatorOnlyInMultilineGroup(String value) {
        String instance = "\"" + value + "\"";
        assertTrue(REGISTRY.getSchema("{\"pattern\":\"(?m:^.*)$\"}").validate(instance, InputFormat.JSON).isEmpty());
        assertTrue(REGISTRY.getSchema("{\"pattern\":\"(?m:^$)\"}").validate(instance, InputFormat.JSON).isEmpty());
        assertFalse(REGISTRY.getSchema("{\"pattern\":\"^.*$\"}").validate(instance, InputFormat.JSON).isEmpty());
        assertFalse(REGISTRY.getSchema("{\"pattern\":\"(?m:(?-m:^.*))$\"}").validate(instance, InputFormat.JSON)
                .isEmpty());
    }

    @ParameterizedTest
    @ValueSource(strings = { "a\\r b", "a\\u2028 b", "a\\u2029 b", "a\\n b", "a\\r\\n b" })
    void dotAfterAssertionShouldMatchAfterLineTerminator(String value) {
        String instance = "\"" + value + "\"";
        assertTrue(REGISTRY.getSchema("{\"pattern\":\"\\\\b.*b\"}").validate(instance, InputFormat.JSON).isEmpty());
        assertFalse(REGISTRY.getSchema("{\"pattern\":\"^.*b\"}").validate(instance, InputFormat.JSON).isEmpty());
    }

    @ParameterizedTest
    @CsvSource({ "(?ms:^(?=a).*$), b\\na, true", "(?ms:^(?=a).*$), ba, false", "(?ms:(?=a).*$), ba, true",
            "(?ms:(?=a).*$), b, false" })
    void dotAllDotAfterAssertionShouldMatchAtLaterPosition(String regex, String value, boolean valid) {
        Schema schema = REGISTRY.getSchema("{\"pattern\":\"" + regex + "\"}");
        assertEquals(valid, schema.validate("\"" + value + "\"", InputFormat.JSON).isEmpty());
    }

    @ParameterizedTest
    @ValueSource(strings = { "\\n", "\\r", "\\u2028", "\\u2029" })
    void dotShouldMatchLineTerminatorInDotAllGroup(String value) {
        String instance = "\"" + value + "\"";
        assertTrue(REGISTRY.getSchema("{\"pattern\":\"^(?s:.)$\"}").validate(instance, InputFormat.JSON).isEmpty());
        assertFalse(REGISTRY.getSchema("{\"pattern\":\"^.$\"}").validate(instance, InputFormat.JSON).isEmpty());
    }
}
