package com.networknt.schema;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import com.fasterxml.jackson.databind.JsonNode;

class JsonPointerReferenceDecodingTest {
    private static final String DEFINITIONS =
            "{\"a\":{\"$defs\":{\"b\":{\"type\":\"integer\"}}},"
            + "\"a/$defs/b\":{\"type\":\"string\"},"
            + "\"a/b\":{\"title\":\"slash\"},\"a~2\":{\"title\":\"tilde-two\"},"
            + "\"a~\":{\"title\":\"tilde\"},\"\uFFFD\":{\"title\":\"replacement\"},"
            + "\"%2F\":{\"title\":\"percent\"},\"a+b\":{\"title\":\"plus\"},\"caf\u00E9\":{\"title\":\"accent\"},"
            + "\"\uD83D\uDE00\":{\"title\":\"emoji\"},\"\":{\"title\":\"empty\"}}";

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
        assertEquals("/$defs/a/$defs/b", SchemaLocation.Fragment.ofReference(ref).toString());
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
        assertEquals(pointer, SchemaLocation.Fragment.ofReference(ref).toString());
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

    @ParameterizedTest
    @ValueSource(strings = {"#/properties/a~b", "#/properties/%E9"})
    void legacyNestedIdentifiersRemainLenient(String id) {
        Schema schema = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_7)
                .getSchema("{\"$id\":\"http://example.com/root.json\",\"properties\":{\"a~b\":{"
                        + "\"$id\":\"" + id + "\",\"type\":\"integer\"}}}");
        assertTrue(schema.validate("{\"a~b\":1}", InputFormat.JSON).isEmpty());
        assertEquals(1, schema.validate("{\"a~b\":false}", InputFormat.JSON).size());
    }

    @ParameterizedTest
    @CsvSource({"https://e.com/a#/x~y, /x~0y", "https://e.com/a#/%E9, /\uFFFD"})
    void rootIdentifiersAndPublicLocationsRemainLenient(String id, String pointer) {
        Schema schema = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_7)
                .getSchema("{\"$id\":\"" + id + "\",\"type\":\"integer\"}");
        assertTrue(schema.validate("1", InputFormat.JSON).isEmpty());
        assertEquals(1, schema.validate("false", InputFormat.JSON).size());
        assertEquals(pointer, SchemaLocation.of(id).getFragment().toString());
    }

    @Test
    void encodedLeadingSlashOnlyAppliesToUriFragments() {
        Schema schema = registry().getSchema("{\"$id\":\"https://e.com/a\","
                + "\"$defs\":{\"b\":{\"type\":\"integer\"}}}");
        assertNull(schema.getRefSchemaNode("https://e.com/a%2F$defs%2Fb"));
        assertEquals(schema.getSchemaNode().at("/$defs/b"), schema.getRefSchemaNode("https://e.com/a#%2F$defs%2Fb"));
        assertEquals(schema.getSchemaNode().at("/$defs/b"), schema.getRefSchemaNode("/$defs/b"));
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

    @ParameterizedTest
    @CsvSource({ "$ref, false", "$ref, true", "$dynamicRef, false", "$dynamicRef, true" })
    void externalPointerCacheKeepsOverlappingDocumentPathsSeparate(String keyword, boolean reverse) {
        Map<String, String> documents = new HashMap<>();
        documents.put("https://e.com/sub/p.json", "{\"$defs\":{\"T\":{\"type\":\"integer\"}}}");
        documents.put("https://e.com/sub/sub/p.json", "{\"$defs\":{\"T\":{\"type\":\"string\"}}}");
        SchemaRegistry registry = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12,
                builder -> builder.resourceLoaders(loaders -> loaders.resources(documents)));
        String a = "\"a\":{\"" + keyword + "\":\"sub/p.json#%2F$defs%2FT\"}";
        String b = "\"b\":{\"" + keyword + "\":\"https://e.com/sub/sub/p.json#%2F$defs%2FT\"}";
        Schema schema = registry.getSchema("{\"$id\":\"https://e.com/main.json\",\"properties\":{"
                + (reverse ? b + "," + a : a + "," + b) + "}}");
        String valid = "{\"a\":1,\"b\":\"s\"}";
        String wrongB = "{\"a\":1,\"b\":2}";
        String wrongA = "{\"a\":\"s\",\"b\":\"s\"}";
        assertAll(
                () -> assertTrue(schema.validate(valid, InputFormat.JSON).isEmpty()),
                () -> assertEquals(1, schema.validate(wrongB, InputFormat.JSON).size()),
                () -> assertEquals(1, schema.validate(wrongA, InputFormat.JSON).size()),
                () -> assertTrue(schema.walk(valid, InputFormat.JSON, true).getErrors().isEmpty()),
                () -> assertEquals(1, schema.walk(wrongB, InputFormat.JSON, true).getErrors().size()),
                () -> assertEquals(1, schema.walk(wrongA, InputFormat.JSON, true).getErrors().size()));
    }

    @ParameterizedTest
    @ValueSource(strings = { "#/definitions/T", "#%2Fdefinitions%2FT" })
    void draft7EmbeddedResourcesKeepTheirOwnPointerCacheKeys(String fragment) {
        Schema schema = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_7).getSchema(String.format(
                "{\"$id\":\"https://e.com/main.json\","
                + "\"definitions\":{"
                + "\"A\":{\"$id\":\"https://e.com/a.json\",\"definitions\":{\"T\":{\"type\":\"integer\"}}},"
                + "\"B\":{\"$id\":\"https://e.com/b.json\",\"definitions\":{\"T\":{\"type\":\"string\"}}}"
                + "},"
                + "\"properties\":{"
                + "\"a\":{\"$ref\":\"https://e.com/a.json%s\"},"
                + "\"b\":{\"$ref\":\"https://e.com/b.json%s\"}}}", fragment, fragment));
        assertTrue(schema.validate("{\"a\":1,\"b\":\"s\"}", InputFormat.JSON).isEmpty());
        assertEquals(1, schema.validate("{\"a\":1,\"b\":2}", InputFormat.JSON).size());
    }

    @ParameterizedTest
    @CsvSource({ "DRAFT_7, false", "DRAFT_7, true", "DRAFT_2020_12, false", "DRAFT_2020_12, true" })
    void pointerTraversalAndCacheKeyUseTheSameBase(SpecificationVersion draft, boolean reverse) {
        String a = "\"a\":{\"$id\":\"child.json\",\"$ref\":\"#%2Fdefinitions%2FT\","
                + "\"definitions\":{\"T\":{\"type\":\"string\"}}}";
        String b = "\"b\":{\"$ref\":\"#%2Fdefinitions%2FT\"}";
        Schema schema = SchemaRegistry.withDefaultDialect(draft).getSchema(
                "{\"$id\":\"https://e.com/main.json\",\"definitions\":{\"T\":{\"type\":\"integer\"}},"
                + "\"properties\":{" + (reverse ? b + "," + a : a + "," + b) + "}}");
        String valid = draft == SpecificationVersion.DRAFT_7 ? "{\"a\":1,\"b\":2}" : "{\"a\":\"s\",\"b\":2}";
        String invalid = draft == SpecificationVersion.DRAFT_7 ? "{\"a\":\"s\",\"b\":\"s\"}" : "{\"a\":1,\"b\":\"s\"}";
        assertAll(
                () -> assertTrue(schema.validate(valid, InputFormat.JSON).isEmpty()),
                () -> assertEquals(2, schema.validate(invalid, InputFormat.JSON).size()),
                () -> assertTrue(schema.walk(valid, InputFormat.JSON, true).getErrors().isEmpty()),
                () -> assertEquals(2, schema.walk(invalid, InputFormat.JSON, true).getErrors().size()));
    }

    @ParameterizedTest
    @CsvSource({ "#%2F0, ''", "#%2F0, #", "#/0, ''", "#/0, #" })
    void arrayPointerDoesNotMakeTheDocumentAValidSchema(String pointer, String suffix) {
        String uri = "https://e.com/doc";
        SchemaRegistry registry = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12,
                builder -> builder.schemaRegistryConfig(SchemaRegistryConfig.builder().preloadSchema(false).build())
                        .resourceLoaders(loaders -> loaders.resources(Collections.singletonMap(uri,
                                "[{\"type\":\"integer\"}]"))));
        Schema schema = registry.getSchema("{\"properties\":{\"item\":{\"$ref\":\"" + uri + pointer
                + "\"},\"whole\":{\"$ref\":\"" + uri + suffix + "\"}}}");
        assertTrue(schema.validate("{\"item\":1}", InputFormat.JSON).isEmpty());
        assertEquals(1, schema.validate("{\"item\":\"s\"}", InputFormat.JSON).size());
        SchemaException error = assertThrows(SchemaException.class,
                () -> schema.validate("{\"whole\":1}", InputFormat.JSON));
        assertTrue(error.getMessage().contains("must be object or boolean"));
        assertTrue(error.getMessage().contains("ARRAY"));
        assertThrows(SchemaException.class, () -> schema.walk("{\"whole\":1}", InputFormat.JSON, true));
        assertTrue(schema.validate("{\"item\":1}", InputFormat.JSON).isEmpty());
    }

    @Test
    void localDocumentReferenceInsideAnArrayCannotSelectTheContainer() {
        String uri = "https://e.com/doc";
        SchemaRegistry registry = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12,
                builder -> builder.resourceLoaders(loaders -> loaders.resources(
                        Collections.singletonMap(uri, "[{\"$ref\":\"#\"}]"))));
        Schema schema = registry.getSchema("{\"$ref\":\"" + uri + "#%2F0\"}");
        SchemaException error = assertThrows(SchemaException.class, () -> schema.validate("1", InputFormat.JSON));
        assertTrue(error.getMessage().contains("ARRAY"));
    }

    @Test
    void directReferenceToContainerIdUsesTheOriginalDocument() {
        Map<String, String> documents = new HashMap<>();
        documents.put("https://e.com/doc", "{\"$id\":\"sub/id\",\"type\":\"string\","
                + "\"$defs\":{\"T\":{\"type\":\"integer\"}}}");
        documents.put("https://e.com/sub/id", "{\"type\":\"integer\"}");
        SchemaRegistry registry = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12,
                builder -> builder.resourceLoaders(loaders -> loaders.resources(documents)));
        Schema schema = registry.getSchema("{\"properties\":{"
                + "\"item\":{\"$ref\":\"https://e.com/doc#%2F$defs%2FT\"},"
                + "\"whole\":{\"$ref\":\"https://e.com/sub/id\"}}}");
        assertTrue(schema.validate("{\"item\":1,\"whole\":\"s\"}", InputFormat.JSON).isEmpty());
        assertEquals(1, schema.validate("{\"whole\":1}", InputFormat.JSON).size());
    }

    @Test
    void invalidExternalPointerReportsOriginalRelativeReference() {
        String ref = "sub/p.json#%2F$defs%2Fbad~2";
        SchemaRegistry registry = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12,
                builder -> builder.resourceLoaders(loaders -> loaders.resources(
                        Collections.singletonMap("https://e.com/sub/p.json", "{}"))));
        Schema schema = registry.getSchema("{\"$id\":\"https://e.com/main.json\",\"$ref\":\"" + ref + "\"}");
        InvalidSchemaRefException error = assertThrows(InvalidSchemaRefException.class,
                () -> schema.validate("1", InputFormat.JSON));
        assertTrue(error.getMessage().contains(ref));
    }

    @Test
    void dynamicRefUsesTheSamePointerResolution() {
        Schema schema = registry().getSchema("{\"$defs\":{\"a\":{\"type\":\"integer\"}},"
                + "\"$dynamicRef\":\"#%2F$defs%2Fa\"}");
        assertTrue(schema.validate("1", InputFormat.JSON).isEmpty());
        assertEquals(1, schema.validate("\"text\"", InputFormat.JSON).size());
    }

    @ParameterizedTest
    @CsvSource({
            "https://e.com/a#, https://e.com/a#%2F$defs%2Fb",
            "https://e.com/a#, https://e.com/a#/$defs/b",
            "#, #%2F$defs%2Fb",
            "#, #/$defs/b" })
    void lookupPreservesFragmentMarkerInSchemaIdentifier(String id, String ref) {
        Schema schema = registry().getSchema("{\"$id\":\"" + id + "\","
                + "\"$defs\":{\"b\":{\"type\":\"integer\"}},\"$ref\":\"" + ref + "\"}");
        assertTrue(schema.validate("1", InputFormat.JSON).isEmpty());
        assertEquals(1, schema.validate("\"text\"", InputFormat.JSON).size());
        assertSame(schema.getSchemaNode().at("/$defs/b"), schema.getRefSchemaNode(ref));
    }

    @ParameterizedTest
    @ValueSource(strings = { "https://e.com/a/~user", "https://e.com/a/$defs/b",
            "https://e.com/a/%FF", "https://e.com/a%2F$defs%2Fb", "https://e.com/ab#/$defs/b" })
    void uriPathSuffixIsNotAJsonPointer(String ref) {
        Schema schema = registry().getSchema("{\"$id\":\"https://e.com/a\","
                + "\"$defs\":{\"b\":{\"type\":\"integer\"}},\"~user\":true}");
        assertNull(schema.getRefSchemaNode(ref));
        assertSame(schema.getSchemaNode().at("/$defs/b"), schema.getRefSchemaNode("/$defs/b"));
        assertSame(schema.getSchemaNode().at("/$defs/b"), schema.getRefSchemaNode("https://e.com/a#/$defs/b"));
    }
    @Test
    void barePointerIsNotStrippedAsAnIdPrefix() {
        Schema schema = registry().getSchema("{\"$id\":\"/$defs\","
                + "\"$defs\":{\"b\":{\"type\":\"integer\"}}}");
        assertSame(schema.getSchemaNode().at("/$defs/b"), schema.getRefSchemaNode("/$defs/b"));
    }

    @ParameterizedTest
    @ValueSource(strings = { "/schema", "/schema#", "/" })
    void rootRelativeDocumentReferencesTakePrecedenceOverBarePointers(String id) {
        Schema schema = registry().getSchema("{\"$id\":\"" + id + "\","
                + "\"$defs\":{\"b\":{\"type\":\"string\"}}}");
        String documentId = id.endsWith("#") ? id.substring(0, id.length() - 1) : id;
        JsonNode root = schema.getSchemaNode();
        JsonNode definition = root.at("/$defs/b");

        assertAll(
                () -> assertSame(root, schema.getRefSchemaNode(documentId)),
                () -> assertSame(root, schema.getRefSchemaNode(documentId + "#")),
                () -> assertSame(definition, schema.getRefSchemaNode(documentId + "#/$defs/b")),
                () -> assertSame(definition, schema.getRefSchemaNode(documentId + "#%2F$defs%2Fb")),
                () -> assertSame(definition, schema.getRefSchemaNode("#/$defs/b")),
                () -> assertSame(definition, schema.getRefSchemaNode("/$defs/b")));
    }

    @ParameterizedTest
    @ValueSource(strings = { "https://e.com/a", "https://e.com/a#" })
    void documentReferenceWithOrWithoutEmptyFragmentReturnsRoot(String id) {
        Schema schema = registry().getSchema("{\"$id\":\"" + id + "\"}");
        assertSame(schema.getSchemaNode(), schema.getRefSchemaNode("https://e.com/a"));
        assertSame(schema.getSchemaNode(), schema.getRefSchemaNode("https://e.com/a#"));
        assertSame(schema.getSchemaNode(), schema.getRefSchemaNode("#"));
    }

    @ParameterizedTest
    @CsvSource({
            "/other/~user#/$defs/b, https://e.com/other/~user",
            "//e.com/other/~user#/$defs/b, https://e.com/other/~user",
            "/other/%FF#/$defs/b, https://e.com/other/%FF",
            "/other/~user#%2F$defs%2Fb, https://e.com/other/~user" })
    void rootRelativeUriPathsAreNotDecodedAsPointers(String ref, String externalUri) {
        SchemaRegistry registry = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12,
                builder -> builder.resourceLoaders(loaders -> loaders.resources(Collections.singletonMap(
                        externalUri, "{\"$defs\":{\"b\":{\"type\":\"integer\"}}}"))));
        Schema schema = registry.getSchema("{\"$id\":\"https://e.com/~user\",\"$ref\":\"" + ref + "\","
                + "\"$defs\":{\"b\":{\"title\":\"local\"},\"x#y\":{\"title\":\"hash\"}}}");
        assertTrue(schema.validate("1", InputFormat.JSON).isEmpty());
        assertEquals(1, schema.validate("\"text\"", InputFormat.JSON).size());
        assertNull(schema.getRefSchemaNode(ref));
        assertSame(schema.getSchemaNode().at("/$defs/b"), schema.getRefSchemaNode("/$defs/b"));
        assertSame(schema.getSchemaNode().at("/$defs/x#y"), schema.getRefSchemaNode("/$defs/x#y"));
        assertThrows(InvalidSchemaRefException.class, () -> schema.getRefSchemaNode("#/$defs/~user"));
    }

    @ParameterizedTest
    @ValueSource(strings = { "/other/~user#anchor", "/other/%FF#", "/other/~user#/%FF", "//e.com/~user#anchor" })
    void ambiguousRootRelativeUriWithoutLocalPointerReturnsNull(String ref) {
        Schema schema = registry().getSchema("{\"$id\":\"https://e.com/~user\"}");
        assertNull(schema.getRefSchemaNode(ref));
    }

    @Test
    void ambiguousHashInLocalPointerStillSupportsNestedAndEncodedKeys() {
        Schema schema = registry().getSchema("{\"$id\":\"https://e.com/a\",\"$defs\":{"
                + "\"x#y\":{\"title\":\"hash\"},\"x#\":{\"$defs\":{\"b\":{\"title\":\"nested\"}}},"
                + "\"x~y#z\":{\"title\":\"tilde and hash\"}}}");
        assertSame(schema.getSchemaNode().at("/$defs/x#y"), schema.getRefSchemaNode("/$defs/x#y"));
        assertSame(schema.getSchemaNode().at("/$defs/x#/$defs/b"), schema.getRefSchemaNode("/$defs/x#/$defs/b"));
        assertSame(schema.getSchemaNode().at("/$defs/x#y"), schema.getRefSchemaNode("/$defs/x%23y"));
        assertSame(schema.getSchemaNode().at("/$defs/x~0y#z"), schema.getRefSchemaNode("/$defs/x~0y#z"));
        assertThrows(InvalidSchemaRefException.class, () -> schema.getRefSchemaNode("/$defs/x~y#z"));
        assertThrows(InvalidSchemaRefException.class, () -> schema.getRefSchemaNode("#/$defs/x~y#z"));
    }

    @Test
    void literalHashInBarePointerPreservesLegacyDocumentFallback() {
        String uri = "https://example.com/legacy-hash";
        SchemaRegistry registry = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_4,
                builder -> builder.resourceLoaders(loaders -> loaders.resources(Collections.singletonMap(
                        uri, "{\"id\":\"" + uri + "\",\"definitions\":{\"x#y\":{\"title\":\"remote hash\"}}}"))));
        Schema schema = registry.getSchema("{\"id\":\"" + uri + "\"}");
        assertEquals("remote hash", schema.getRefSchemaNode("/definitions/x#y").get("title").asText());
    }

    @ParameterizedTest
    @CsvSource({
            "/other/~user, https://e.com/other/~user",
            "//e.com/other/~user, https://e.com/other/~user",
            "/other/%FF, https://e.com/other/%FF",
            "//e.com/other/%FF, https://e.com/other/%FF" })
    void fragmentlessRelativeDocumentPathsAreNotDecodedAsPointers(String path, String externalUri) {
        SchemaRegistry registry = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12,
                builder -> builder.resourceLoaders(loaders -> loaders.resources(Collections.singletonMap(
                        externalUri, "{\"type\":\"integer\"}"))));
        for (String ref : new String[] { path, path + "#" }) {
            Schema schema = registry.getSchema("{\"$id\":\"https://e.com/~user\",\"$ref\":\"" + ref + "\","
                    + "\"$defs\":{\"b\":{\"title\":\"local\"},\"~user\":{\"title\":\"tilde\"},"
                    + "\"\\uFFFD\":{\"title\":\"replacement\"}}}");
            assertTrue(schema.validate("1", InputFormat.JSON).isEmpty());
            assertEquals(1, schema.validate("\"text\"", InputFormat.JSON).size());
            assertNull(schema.getRefSchemaNode(ref));
            assertSame(schema.getSchemaNode().at("/$defs/b"), schema.getRefSchemaNode("/$defs/b"));
            assertSame(schema.getSchemaNode().at("/$defs/~0user"), schema.getRefSchemaNode("/$defs/~0user"));
            assertThrows(InvalidSchemaRefException.class, () -> schema.getRefSchemaNode("/$defs/~user"));
            assertThrows(InvalidSchemaRefException.class, () -> schema.getRefSchemaNode("/$defs/%FF"));
            assertThrows(InvalidSchemaRefException.class, () -> schema.getRefSchemaNode("#/$defs/missing~user"));
        }
    }

    @ParameterizedTest
    @ValueSource(strings = { "%GG", "%-0", "%+1", "%\uFF13\uFF11", "%", "%F", "%FF/%-0" })
    void malformedPercentSyntaxIsStillRejectedRatherThanTreatedAsUriPath(String escape) {
        Schema schema = registry().getSchema("{\"$id\":\"https://e.com/a\"}");
        for (String ref : new String[] { "/other/" + escape, "/other/" + escape + "#", "#/other/" + escape }) {
            InvalidSchemaRefException error = assertThrows(InvalidSchemaRefException.class,
                    () -> schema.getRefSchemaNode(ref), ref);
            assertTrue(error.getMessage().contains(ref));
            assertInstanceOf(IllegalArgumentException.class, error.getCause());
        }
    }

    @ParameterizedTest
    @ValueSource(strings = { "https://e.com/b#/$defs/b", "other.json#/$defs/b", "https://e.com/b", "other.json" })
    void unrelatedDocumentsDoNotSelectTheCurrentRoot(String ref) {
        Schema schema = registry().getSchema("{\"$id\":\"https://e.com/a\",\"$defs\":{\"b\":true}}");
        assertNull(schema.getRefSchemaNode(ref));
        assertSame(schema.getSchemaNode(), schema.getRefSchemaNode(""));
    }

    @Test
    void lookupDistinguishesSameDocumentReferencesFromBarePointers() {
        Schema schema = registry().getSchema(SchemaLocation.of("https://e.com/root.json"),
                "{\"$id\":\"a\",\"a\":false,\"$defs\":{\"b\":true}}", InputFormat.JSON);
        JsonNode root = schema.getSchemaNode();
        for (String document : new String[] { "a", "./a", "https://e.com/a" }) {
            assertSame(root, schema.getRefSchemaNode(document));
            assertSame(root.at("/$defs/b"), schema.getRefSchemaNode(document + "#/$defs/b"));
        }
        assertSame(root.at("/a"), schema.getRefSchemaNode("/a"));
        assertNull(schema.getRefSchemaNode("https://e.com/b#/$defs/b"));
    }

    @Test
    void barePointerDecodesExactlyOnce() {
        Schema schema = registry().getSchema("{\"$defs\":" + DEFINITIONS + "}");
        assertSame(schema.getSchemaNode().at("/$defs/%2F"), schema.getRefSchemaNode("/$defs/%252F"));
        assertSame(schema.getSchemaNode().at("/$defs/a+b"), schema.getRefSchemaNode("/$defs/a+b"));
        assertSame(schema.getSchemaNode().at("/$defs/a~1b"), schema.getRefSchemaNode("/$defs/a%7E1b"));
    }
}
