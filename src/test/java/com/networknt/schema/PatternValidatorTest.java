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

    // Runs validation on a thread with a small stack so the overflow is
    // deterministic regardless of the test runner's stack size, and returns
    // whatever it threw (or null if validation completed).
    private static Throwable validateOnSmallStack(Schema schema, String inputData) throws InterruptedException {
        Throwable[] thrown = new Throwable[1];
        Thread thread = new Thread(null, () -> {
            try {
                schema.validate(inputData, InputFormat.JSON);
            } catch (Throwable t) {
                thrown[0] = t;
            }
        }, "small-stack-pattern-test", 256 * 1024);
        thread.start();
        thread.join();
        return thrown[0];
    }

    @Test
    void stackOverflowFromPatternThrowsSchemaException() throws InterruptedException {
        // java.util.regex recurses once per iteration of a repeated group, so this
        // value overflows the stack instead of matching. The overflow must not be
        // reported as an ordinary pattern mismatch: a caller cannot tell that apart
        // from a real non-match, and the value actually satisfies the pattern.
        String schemaData = "{\"type\":\"string\",\"pattern\":\"^(a|b)*$\"}";
        Schema schema = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12).getSchema(schemaData);
        String inputData = "\"" + "ab".repeat(2500) + "\"";
        Throwable thrown = validateOnSmallStack(schema, inputData);
        assertInstanceOf(SchemaException.class, thrown);
        assertTrue(thrown.getMessage().contains("^(a|b)*$"));
    }

    @Test
    void stackOverflowInsideNotDoesNotAcceptForbiddenValue() throws InterruptedException {
        // Returning false on overflow would let "not" treat it as a real
        // non-match and accept a value the schema forbids.
        String schemaData = "{\"not\":{\"pattern\":\"^(a|b)*$\"}}";
        Schema schema = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12).getSchema(schemaData);
        String inputData = "\"" + "ab".repeat(2500) + "\"";
        Throwable thrown = validateOnSmallStack(schema, inputData);
        assertInstanceOf(SchemaException.class, thrown);
    }

    @Test
    void shortValueStillMatchesRepeatedGroupPattern() {
        String schemaData = "{\"type\":\"string\",\"pattern\":\"^(a|b)*$\"}";
        Schema schema = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12).getSchema(schemaData);
        assertTrue(schema.validate("\"abab\"", InputFormat.JSON).isEmpty());
        assertEquals(1, schema.validate("\"abc\"", InputFormat.JSON).size());
    }

}
