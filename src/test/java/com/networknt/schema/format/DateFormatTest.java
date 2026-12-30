package com.networknt.schema.format;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import com.networknt.schema.InputFormat;
import com.networknt.schema.Schema;
import com.networknt.schema.SchemaRegistry;
import com.networknt.schema.SpecificationVersion;

import com.fasterxml.jackson.databind.node.TextNode;

class DateFormatTest {
    private static final SchemaRegistry REGISTRY = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12);
    private static final Schema DATE = REGISTRY.getSchema("{\"format\":\"date\"}");
    private static final Schema DATE_TIME = REGISTRY.getSchema("{\"format\":\"date-time\"}");

    private static boolean valid(Schema schema, String value) {
        return schema.validate(TextNode.valueOf(value),
                ec -> ec.executionConfig(config -> config.formatAssertionsEnabled(true))).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "0000-01-01", "0000-02-29", "0001-01-01", "0099-12-31",
            "1900-02-28", "2000-02-29", "2024-02-29", "2400-02-29", "9999-12-31"
    })
    void acceptsValidFourDigitDates(String value) {
        assertTrue(DateFormat.isValid(value), value);
        assertTrue(valid(DATE, value), value);

        String timestamp = value + "T00:00:00Z";
        assertTrue(valid(DATE_TIME, timestamp), timestamp);
        assertTrue(DateTimeFormat.JavaTimeOffsetDateTime.isValid(timestamp), timestamp);
        assertTrue(DateTimeFormat.Ethlo.isValid(timestamp), timestamp);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "+00000-01-01", "+00001-01-01", "+02024-02-29",
            "+00002024-02-29", "+00009999-12-31", "+10000-01-01",
            "+2024-02-29", "-0001-01-01", "-0000-01-01",
            "-001-01-01", "10000-01-01", "02024-02-29", "999-01-01",
            "2024-2-29", "2024-02-9", "2024-00-01", "2024-01-00",
            "2024-13-01", "2023-02-29", "1900-02-29", "2024-04-31",
            "2024-02-30", "2024/02/29",
            "\uFF12\uFF10\uFF12\uFF14-02-29", "\u0662\u0660\u0662\u0664-02-29",
            "2024-02-29 ", " 2024-02-29", "2024-02-29\n", ""
    })
    void rejectsNonRfc3339Dates(String value) {
        assertFalse(DateFormat.isValid(value), value);
        assertFalse(valid(DATE, value), value);

        String timestamp = value + "T00:00:00Z";
        assertFalse(valid(DATE_TIME, timestamp), timestamp);
        assertFalse(DateTimeFormat.JavaTimeOffsetDateTime.isValid(timestamp), timestamp);
        assertFalse(DateTimeFormat.Ethlo.isValid(timestamp), timestamp);
    }

    @Test
    void formatAnnotationDoesNotAssertDateGrammar() {
        assertTrue(DATE.validate(TextNode.valueOf("+02024-02-29"),
                ec -> ec.executionConfig(config -> config.formatAssertionsEnabled(false))).isEmpty());
    }

    @ParameterizedTest
    @ValueSource(strings = {"null", "123", "true", "{}", "[]"})
    void dateFormatDoesNotAssertNonStrings(String input) {
        assertTrue(DATE.validate(input, InputFormat.JSON,
                ec -> ec.executionConfig(config -> config.formatAssertionsEnabled(true))).isEmpty());
    }
}
