package com.networknt.schema;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Collections;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class JsonPointerReferenceDecodingTest {
    private static final String DEFINITIONS = """
            {"a":{"$defs":{"b":{"type":"integer"}}},
             "a/$defs/b":{"type":"string"},
             "a/b":true,"a~2":true,"a~":true,"\uFFFD":true,
             "%2F":true,"a+b":true,"caf\u00E9":true,
             "\uD83D\uDE00":true,"":true}
            """;

    private static SchemaRegistry registry() {
        return SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12);
    }

    private static Schema schema(String ref) {
        return registry().getSchema("{\"$defs\":" + DEFINITIONS + ",\"$ref\":\"" + ref + "\"}");
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "#/$defs/a%2F$defs%2Fb", "#%2F$defs%2Fa%2F$defs%2Fb",
            "#%2f$defs/a/$defs/b", "#/$defs/a/$defs/b" })
    void decodeDelimitersBeforeSplitting(String ref) {
        Schema schema = schema(ref);
        assertTrue(schema.validate("1", InputFormat.JSON).isEmpty());
        assertEquals(1, schema.validate("\"text\"", InputFormat.JSON).size());
        assertEquals(schema.getSchemaNode().at("/$defs/a/$defs/b"), schema.getRefSchemaNode(ref));
        assertEquals("/$defs/a/$defs/b", SchemaLocation.Fragment.of(ref).toString());
    }

    @ParameterizedTest
    @CsvSource({
            "#/$defs/a~1b, /$defs/a~1b",
            "#/$defs/a%7E1b, /$defs/a~1b",
            "#/$defs/a~02, /$defs/a~02",
            "#/$defs/a%7E02, /$defs/a~02",
            "#/$defs/a~0, /$defs/a~0",
            "#/$defs/%252F, /$defs/%2F",
            "#/$defs/a%2Bb, /$defs/a+b",
            "#/$defs/a+b, /$defs/a+b",
            "#/$defs/caf%C3%A9, /$defs/caf\u00E9",
            "#/$defs/%F0%9F%98%80, /$defs/\uD83D\uDE00",
            "#/$defs/%EF%BF%BD, /$defs/\uFFFD",
            "#%2F$defs%2F, /$defs/" })
    void preserveValidPointerTokens(String ref, String pointer) {
        Schema schema = schema(ref);
        assertTrue(schema.validate("1", InputFormat.JSON).isEmpty());
        assertEquals(schema.getSchemaNode().at(pointer), schema.getRefSchemaNode(ref));
        assertEquals(pointer, SchemaLocation.Fragment.of(ref).toString());
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "#/$defs/a~2", "#/$defs/a~", "#/$defs/a%7E2", "#/$defs/a%7E",
            "#/$defs/%FF", "#/$defs/%C0%AF", "#/$defs/%ED%A0%80", "#/$defs/%E2%82",
            "#/$defs/%F4%90%80%80", "#%2F$defs%2F%FF" })
    void malformedPointerCannotSelectAKey(String ref) {
        Schema schema = schema(ref);
        InvalidSchemaRefException validation = assertThrows(InvalidSchemaRefException.class,
                () -> schema.validate("1", InputFormat.JSON));
        assertTrue(validation.getMessage().contains(ref));
        assertInstanceOf(IllegalArgumentException.class, validation.getCause());

        InvalidSchemaRefException lookup = assertThrows(InvalidSchemaRefException.class,
                () -> schema.getRefSchemaNode(ref));
        assertTrue(lookup.getMessage().contains(ref));
        assertInstanceOf(IllegalArgumentException.class, lookup.getCause());
    }

    @Test
    void encodedLeadingSlashSelectsAnExternalDocumentFragment() {
        String uri = "https://example.com/document";
        SchemaRegistry registry = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12,
                builder -> builder.resourceLoaders(loaders -> loaders.resources(
                        Collections.singletonMap(uri, "[{\"type\":\"integer\"}]"))));
        Schema schema = registry.getSchema("{\"$ref\":\"" + uri + "#%2F0\"}");
        assertTrue(schema.validate("1", InputFormat.JSON).isEmpty());
        assertEquals(1, schema.validate("\"text\"", InputFormat.JSON).size());
    }

    @Test
    void dynamicRefUsesTheSamePointerResolution() {
        Schema schema = registry().getSchema("{\"$defs\":{\"a\":{\"type\":\"integer\"}},"
                + "\"$dynamicRef\":\"#%2F$defs%2Fa\"}");
        assertTrue(schema.validate("1", InputFormat.JSON).isEmpty());
        assertEquals(1, schema.validate("\"text\"", InputFormat.JSON).size());
    }
}
