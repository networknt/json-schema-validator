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

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

/**
 * PatternValidatorTest.
 */
class PatternValidatorTest {
    @Test
    void failFast() {
        String schemaData = "{\r\n"
                + "  \"type\": \"string\",\r\n"
                + "  \"pattern\": \"^(\\\\([0-9]{3}\\\\))?[0-9]{3}-[0-9]{4}$\"\r\n"
                + "}";
        String inputData = "\"hello\"";
        Schema schema = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12).getSchema(schemaData);
        boolean result = schema.validate(inputData, InputFormat.JSON, OutputFormat.BOOLEAN);
        assertFalse(result);
    }

    @Test
    void stackOverflowFromPatternIsReportedAsPatternError() {
        // java.util.regex recurses once per iteration of a repeated group, so this
        // value overflows the stack instead of matching. validate() must return a
        // pattern error rather than letting StackOverflowError escape.
        String schemaData = "{\"type\":\"string\",\"pattern\":\"^(a|b)*$\"}";
        Schema schema = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12).getSchema(schemaData);
        String inputData = "\"" + "ab".repeat(2500) + "\"";
        var errors = schema.validate(inputData, InputFormat.JSON);
        assertEquals(1, errors.size());
        assertEquals("pattern", errors.get(0).getKeyword());
    }

    @Test
    void shortValueStillMatchesRepeatedGroupPattern() {
        String schemaData = "{\"type\":\"string\",\"pattern\":\"^(a|b)*$\"}";
        Schema schema = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12).getSchema(schemaData);
        assertTrue(schema.validate("\"abab\"", InputFormat.JSON).isEmpty());
        assertEquals(1, schema.validate("\"abc\"", InputFormat.JSON).size());
    }

}
