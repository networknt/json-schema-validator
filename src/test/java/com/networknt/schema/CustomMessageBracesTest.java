package com.networknt.schema;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import com.networknt.schema.output.OutputUnit;

/**
 * A custom message with braces that are not MessageFormat arguments must be
 * reported as written instead of failing when the message is read.
 */
class CustomMessageBracesTest {
    private static Schema schema(String message) {
        SchemaRegistryConfig config = SchemaRegistryConfig.builder().errorMessageKeyword("errorMessage").build();
        SchemaRegistry registry = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12,
                builder -> builder.schemaRegistryConfig(config));
        return registry.getSchema("{\"type\":\"string\",\"errorMessage\":{\"type\":\"" + message + "\"}}");
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', quoteCharacter = '"', value = {
            "Use the form {name}@{domain}",
            "Do not type {",
            "Expected {0,number} items"
    })
    void reportsMessageAsWritten(String message) {
        List<Error> errors = schema(message).validate("1", InputFormat.JSON);
        assertEquals(message, errors.get(0).getMessage());
    }

    @Test
    void listOutputContainsMessage() {
        OutputUnit output = schema("Use the form {name}").validate("1", InputFormat.JSON, OutputFormat.LIST);
        assertEquals("Use the form {name}", output.getDetails().get(0).getErrors().get("type"));
    }

    @Test
    void stillFormatsArguments() {
        List<Error> errors = schema("got {0}, ''{1}'' wanted").validate("1", InputFormat.JSON);
        assertEquals("got integer, 'string' wanted", errors.get(0).getMessage());
    }
}
