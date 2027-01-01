package com.networknt.schema;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import com.networknt.schema.output.OutputUnit;

/**
 * A custom message with braces that are not MessageFormat arguments must be
 * reported as written instead of failing when the message is read.
 */
class CustomMessageBracesTest {
    private static SchemaRegistry registry() {
        SchemaRegistryConfig config = SchemaRegistryConfig.builder().errorMessageKeyword("errorMessage").build();
        return SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12,
                builder -> builder.schemaRegistryConfig(config));
    }

    private static Schema schema(String message) {
        return registry().getSchema("{\"type\":\"string\",\"errorMessage\":{\"type\":\"" + message + "\"}}");
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', quoteCharacter = '"', value = {
            "Use the form {name}@{domain}",
            "Do not type {",
            "Got {0}, use {name}",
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
    void malformedChoicePreservesBuilderMessage() {
        String message = "Expected {1,choice,zero} items";
        Error error = Error.builder().message(message).arguments("items", 2).build();
        assertEquals(message, error.getMessage());
    }

    @ParameterizedTest
    @ValueSource(strings = { "Got {1,choice,zero} items", "Got {1,choice,0#{1,choice,zero}|1#some} items" })
    void malformedChoicePreservesMessageInBothOutputFormats(String message) {
        Schema schema = registry().getSchema("{\"minItems\":2,\"errorMessage\":{\"minItems\":\"" + message + "\"}}");
        OutputUnit list = schema.validate("[]", InputFormat.JSON, OutputFormat.LIST);
        assertEquals(message, list.getDetails().get(0).getErrors().get("minItems"));
        OutputUnit hierarchical = schema.validate("[]", InputFormat.JSON, OutputFormat.HIERARCHICAL);
        assertEquals(message, hierarchical.getErrors().get("minItems"));
    }

    @Test
    void ignoresMalformedChoiceInUnselectedBranch() {
        String message = "Got {1,choice,0#{1,choice,zero}|1#some} items";
        Error error = Error.builder().message(message).arguments(2, 1).build();
        assertEquals("Got some items", error.getMessage());
    }

    @Test
    void stillFormatsValidChoices() {
        Error error = Error.builder().message("{0,choice,1#one item|1<{0} items}").arguments(2).build();
        assertEquals("2 items", error.getMessage());
    }

    @Test
    void propagatesArgumentToStringFailureInSelectedChoice() {
        ArrayIndexOutOfBoundsException failure = new ArrayIndexOutOfBoundsException();
        Object argument = new Object() {
            @Override
            public String toString() {
                throw failure;
            }
        };
        Error error = Error.builder().message("{0,choice,0#{1}|1#one}").arguments(0, argument).build();
        assertSame(failure, assertThrows(ArrayIndexOutOfBoundsException.class, error::getMessage));
    }

    @Test
    void propagatesArgumentRetrievalFailure() {
        ArrayIndexOutOfBoundsException failure = new ArrayIndexOutOfBoundsException();
        Error error = new Error.Builder() {
            @Override
            protected Object[] getMessageArguments() {
                throw failure;
            }
        }.message("Got {0}").build();
        assertSame(failure, assertThrows(ArrayIndexOutOfBoundsException.class, error::getMessage));
    }

    @Test
    void stillFormatsArguments() {
        List<Error> errors = schema("got {0}, ''{1}'' wanted").validate("1", InputFormat.JSON);
        assertEquals("got integer, 'string' wanted", errors.get(0).getMessage());
    }
}
