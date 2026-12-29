/*
 * Copyright (c) 2023 the original author or authors.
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

import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import com.networknt.schema.path.NodePath;
import com.networknt.schema.path.PathType;

class SchemaLocationTest {

    @Test
    void ofAbsoluteIri() {
        SchemaLocation schemaLocation = SchemaLocation.of("https://json-schema.org/draft/2020-12/schema");
        assertEquals("https://json-schema.org/draft/2020-12/schema", schemaLocation.getAbsoluteIri().toString());
        assertEquals(0, schemaLocation.getFragment().getNameCount());
        assertEquals("https://json-schema.org/draft/2020-12/schema#", schemaLocation.toString());
    }

    @Test
    void ofAbsoluteIriWithJsonPointer() {
        SchemaLocation schemaLocation = SchemaLocation.of("https://json-schema.org/draft/2020-12/schema#/properties/0");
        assertEquals("https://json-schema.org/draft/2020-12/schema", schemaLocation.getAbsoluteIri().toString());
        assertEquals(2, schemaLocation.getFragment().getNameCount());
        assertEquals("https://json-schema.org/draft/2020-12/schema#/properties/0", schemaLocation.toString());
        assertEquals("/properties/0", schemaLocation.getFragment().toString());
    }

    @Test
    void ofAbsoluteIriWithAnchor() {
        SchemaLocation schemaLocation = SchemaLocation.of("https://example.com/schemas/address#street_address");
        assertEquals("https://example.com/schemas/address", schemaLocation.getAbsoluteIri().toString());
        assertEquals(1, schemaLocation.getFragment().getNameCount());
        assertEquals("https://example.com/schemas/address#street_address", schemaLocation.toString());
        assertEquals("street_address", schemaLocation.getFragment().toString());
    }

    @Test
    void ofDocument() {
        assertEquals(SchemaLocation.DOCUMENT, SchemaLocation.of("#"));
    }

    @Test
    void document() {
        assertEquals(SchemaLocation.DOCUMENT.toString(), "#");
    }

    @Test
    void schemaLocationResolveDocument() {
        SchemaLocation schemaLocation = SchemaLocation.of("https://example.com/schemas/address#street_address");
        assertEquals("https://example.com/schemas/address#", SchemaLocation.resolve(schemaLocation, "#"));
    }

    @Test
    void schemaLocationResolveDocumentPointer() {
        SchemaLocation schemaLocation = SchemaLocation.of("https://example.com/schemas/address#street_address");
        assertEquals("https://example.com/schemas/address#/allOf/12/properties",
                SchemaLocation.resolve(schemaLocation, "#/allOf/12/properties"));
    }

    @Test
    void schemaLocationResolveHashInFragment() {
        SchemaLocation schemaLocation = SchemaLocation.of("https://example.com/schemas/address#street_address");
        assertEquals(
                "https://example.com/schemas/address#/paths/~1subscribe/post/callbacks/myEvent/{request.body#~1callbackUrl}/post/requestBody/content/application~1json/schema",
                SchemaLocation.resolve(schemaLocation,
                        "#/paths/~1subscribe/post/callbacks/myEvent/{request.body#~1callbackUrl}/post/requestBody/content/application~1json/schema"));
    }

    @Test
    void schemaLocationResolvePathHashInFragment() {
        SchemaLocation schemaLocation = SchemaLocation.of("https://example.com/schemas/address#street_address");
        assertEquals(
                "https://example.com/schemas/hello#/paths/~1subscribe/post/callbacks/myEvent/{request.body#~1callbackUrl}/post/requestBody/content/application~1json/schema",
                SchemaLocation.resolve(schemaLocation,
                        "hello#/paths/~1subscribe/post/callbacks/myEvent/{request.body#~1callbackUrl}/post/requestBody/content/application~1json/schema"));
    }

    @Test
    void schemaLocationResolveEmptyString() {
        SchemaLocation schemaLocation = SchemaLocation.of("https://example.com/schemas/address#street_address");
        assertEquals("https://example.com/schemas/address#", SchemaLocation.resolve(schemaLocation, ""));
    }

    @Test
    void schemaLocationResolveRelative() {
        SchemaLocation schemaLocation = SchemaLocation.of("https://example.com/schemas/address#street_address");
        assertEquals("https://example.com/schemas/test#", SchemaLocation.resolve(schemaLocation, "test"));
    }

    @Test
    void schemaLocationResolveRelativeIndex() {
        SchemaLocation schemaLocation = SchemaLocation.of("https://example.com/schemas/address/#street_address");
        assertEquals("https://example.com/schemas/address/test#", SchemaLocation.resolve(schemaLocation, "test"));
    }

    @Test
    void resolveDocument() {
        SchemaLocation schemaLocation = SchemaLocation.of("https://example.com/schemas/address#street_address");
        assertEquals("https://example.com/schemas/address#", schemaLocation.resolve("#").toString());
    }

    @Test
    void resolveDocumentPointer() {
        SchemaLocation schemaLocation = SchemaLocation.of("https://example.com/schemas/address#street_address");
        assertEquals("https://example.com/schemas/address#/allOf/10/properties",
                schemaLocation.resolve("#/allOf/10/properties").toString());
    }

    @Test
    void resolveHashInFragment() {
        SchemaLocation schemaLocation = SchemaLocation.of("https://example.com/schemas/address#street_address");
        assertEquals(
                "https://example.com/schemas/address#/paths/~1subscribe/post/callbacks/myEvent/{request.body#~1callbackUrl}/post/requestBody/content/application~1json/schema",
                schemaLocation.resolve(
                        "#/paths/~1subscribe/post/callbacks/myEvent/{request.body#~1callbackUrl}/post/requestBody/content/application~1json/schema")
                        .toString());
    }

    @Test
    void resolvePathHashInFragment() {
        SchemaLocation schemaLocation = SchemaLocation.of("https://example.com/schemas/address#street_address");
        assertEquals(
                "https://example.com/schemas/hello#/paths/~1subscribe/post/callbacks/myEvent/{request.body#~1callbackUrl}/post/requestBody/content/application~1json/schema",
                schemaLocation.resolve(
                        "hello#/paths/~1subscribe/post/callbacks/myEvent/{request.body#~1callbackUrl}/post/requestBody/content/application~1json/schema")
                        .toString());
    }

    @Test
    void resolveEmptyString() {
        SchemaLocation schemaLocation = SchemaLocation.of("https://example.com/schemas/address#street_address");
        assertEquals("https://example.com/schemas/address#", schemaLocation.resolve("").toString());
    }

    @Test
    void resolveRelative() {
        SchemaLocation schemaLocation = SchemaLocation.of("https://example.com/schemas/address#street_address");
        assertEquals("https://example.com/schemas/test#", schemaLocation.resolve("test").toString());
    }

    @Test
    void resolveRelativeIndex() {
        SchemaLocation schemaLocation = SchemaLocation.of("https://example.com/schemas/address/#street_address");
        assertEquals("https://example.com/schemas/address/test#", schemaLocation.resolve("test").toString());
    }

    @Test
    void resolveNull() {
        SchemaLocation schemaLocation = new SchemaLocation(null);
        assertEquals("test#", schemaLocation.resolve("test").toString());
    }

    @Test
    void build() {
        SchemaLocation schemaLocation = SchemaLocation.builder().absoluteIri("https://example.com/schemas/address/")
                .fragment("/allOf/10/properties").build();
        assertEquals("https://example.com/schemas/address/#/allOf/10/properties", schemaLocation.toString());
        assertEquals("https://example.com/schemas/address/", schemaLocation.getAbsoluteIri().toString());
        assertEquals("/allOf/10/properties", schemaLocation.getFragment().toString());
    }

    @Test
    void append() {
        SchemaLocation schemaLocation = SchemaLocation.builder().absoluteIri("https://example.com/schemas/address/")
                .build().append("allOf").append(10).append("properties");
        assertEquals("https://example.com/schemas/address/#/allOf/10/properties", schemaLocation.toString());
        assertEquals("https://example.com/schemas/address/", schemaLocation.getAbsoluteIri().toString());
        assertEquals("/allOf/10/properties", schemaLocation.getFragment().toString());
    }

    @Test
    void anchorFragment() {
        assertTrue(SchemaLocation.Fragment.isAnchorFragment("#test"));
        assertFalse(SchemaLocation.Fragment.isAnchorFragment("#"));
        assertFalse(SchemaLocation.Fragment.isAnchorFragment("#/allOf/10/properties"));
        assertFalse(SchemaLocation.Fragment.isAnchorFragment(""));
    }

    @Test
    void jsonPointerFragment() {
        assertTrue(SchemaLocation.Fragment.isJsonPointerFragment("#/allOf/10/properties"));
        assertFalse(SchemaLocation.Fragment.isJsonPointerFragment("#"));
        assertFalse(SchemaLocation.Fragment.isJsonPointerFragment("#test"));
    }

    @Test
    void fragment() {
        assertTrue(SchemaLocation.Fragment.isFragment("#/allOf/10/properties"));
        assertTrue(SchemaLocation.Fragment.isFragment("#test"));
        assertFalse(SchemaLocation.Fragment.isFragment("test"));
    }

    @Test
    void documentFragment() {
        assertFalse(SchemaLocation.Fragment.isDocumentFragment("#/allOf/10/properties"));
        assertFalse(SchemaLocation.Fragment.isDocumentFragment("#test"));
        assertFalse(SchemaLocation.Fragment.isDocumentFragment("test"));
        assertTrue(SchemaLocation.Fragment.isDocumentFragment("#"));
    }

    @Test
    void shouldLoadEscapedFragment() {
        SchemaRegistry factory = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12);
        Schema schema = factory.getSchema(SchemaLocation
                .of("classpath:schema/example-escaped.yaml#/paths/~1users/post/requestBody/application~1json/schema"));
        List<Error> result = schema.validate("1", InputFormat.JSON);
        assertFalse(result.isEmpty());
        result = schema.validate("{}", InputFormat.JSON);
        assertTrue(result.isEmpty());
    }

    @Test
    void escapedJsonPointerFragment() {
        NodePath fragment = SchemaLocation.Fragment.of("/paths/~1users/post/requestBody/application~1json/schema");
        assertEquals("/paths/~1users/post/requestBody/application~1json/schema", fragment.toString());
        assertEquals(6, fragment.getNameCount());
        assertEquals("paths", fragment.getName(0));
        assertEquals("/users", fragment.getName(1));
        assertEquals("post", fragment.getName(2));
        assertEquals("requestBody", fragment.getName(3));
        assertEquals("application/json", fragment.getName(4));
        assertEquals("schema", fragment.getName(5));
    }

    @Test
    void ofNull() {
        assertNull(SchemaLocation.of(null));
    }

    @Test
    void ofEmptyString() {
        SchemaLocation schemaLocation = SchemaLocation.of("");
        assertEquals("", schemaLocation.getAbsoluteIri().toString());
        assertEquals("#", schemaLocation.toString());
    }

    @Test
    void newNull() {
        SchemaLocation schemaLocation = new SchemaLocation(null);
        assertEquals("#", schemaLocation.toString());
    }

    @Test
    void equalsEquals() {
        assertEquals(SchemaLocation.of("https://example.com/schemas/address/#street_address"),
                SchemaLocation.of("https://example.com/schemas/address/#street_address"));
    }

    @Test
    void hashCodeEquals() {
        assertEquals(SchemaLocation.of("https://example.com/schemas/address/#street_address").hashCode(),
                SchemaLocation.of("https://example.com/schemas/address/#street_address").hashCode());
    }

    @Test
    void hashInFragment() {
        SchemaLocation location = SchemaLocation.of("https://example.com/example.yaml#/paths/~1subscribe/post/callbacks/myEvent/{request.body#~1callbackUrl}/post/requestBody/content/application~1json/schema");
        assertEquals("/paths/~1subscribe/post/callbacks/myEvent/{request.body#~1callbackUrl}/post/requestBody/content/application~1json/schema", location.getFragment().toString());
    }

    @Test
    void trailingHash() {
        SchemaLocation location = SchemaLocation.of("https://example.com/example.yaml#");
        assertEquals("", location.getFragment().toString());
    }

    @Test
    void equalsEqualsNoFragment() {
        assertEquals(SchemaLocation.of("https://example.com/example.yaml#"),
                SchemaLocation.of("https://example.com/example.yaml"));
    }

    @Test
    void equalsEqualsNoFragmentToString() {
        assertEquals(SchemaLocation.of("https://example.com/example.yaml#").toString(),
                SchemaLocation.of("https://example.com/example.yaml").toString());
    }

    @Test
    void toStringHonorsRequestedPathType() {
        SchemaLocation location = SchemaLocation.of("#/properties/required");
        assertEquals("#/properties/required", location.toString());
        assertEquals("#/properties/required", location.toString(PathType.JSON_POINTER));
        assertEquals("$.properties.required", location.toString(PathType.JSON_PATH));
    }

    @Test
    void toStringKeepsAnchorFragments() {
        SchemaLocation location = SchemaLocation.of("https://example.com/schema#anchor");
        assertEquals("https://example.com/schema#anchor", location.toString());
        assertEquals("https://example.com/schema#anchor", location.toString(PathType.JSON_PATH));
        assertEquals("https://example.com/schema#anchor", location.toString(PathType.JSON_POINTER));
    }

    @Test
    void toStringEscapesEmptyPropertyNamesForJsonPath() {
        SchemaLocation location = SchemaLocation.of("#/properties/");
        assertEquals("#/properties/", location.toString());
        assertEquals("$.properties['']", location.toString(PathType.JSON_PATH));
    }

    @Test
    void ofKeepsNumberLikeAndEmptyTokens() {
        for (String location : List.of("#/properties/01", "#/properties/00", "#/$defs/20240101000", "#/$defs/1/")) {
            assertEquals(location, SchemaLocation.of(location).toString());
        }
    }

    @Test
    void refToPropertyWithLeadingZero() {
        Schema schema = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12)
                .getSchema("{\"properties\":{\"01\":{\"type\":\"string\"}},\"items\":{\"$ref\":\"#/properties/01\"}}");
        assertEquals(1, schema.validate("[1]", InputFormat.JSON).size());
    }

    @Test
    void refToNumericAnchor() {
        Schema schema = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_4)
                .getSchema("{\"definitions\":{\"target\":{\"id\":\"#123\",\"type\":\"string\"}},\"$ref\":\"#123\"}");
        assertTrue(schema.validate("\"valid\"", InputFormat.JSON).isEmpty());
        assertEquals(1, schema.validate("1", InputFormat.JSON).size());
        assertEquals("#123", SchemaLocation.of("#123").toString());
    }

    @Test
    void getRefSchemaNodePreservesLiteralPlus() {
        Schema schema = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12)
                .getSchema("{\"$defs\":{\"a+b\":true,\"a+b c\":false}}");
        assertEquals(schema.getSchemaNode().at("/$defs/a+b"), schema.getRefSchemaNode("#/$defs/a+b"));
        assertEquals(schema.getSchemaNode().at("/$defs/a+b c"), schema.getRefSchemaNode("#/$defs/a+b%20c"));
    }

    @Test
    void refToEncodedArrayIndex() {
        assertResolvesToStringSchema("\"prefixItems\":[true,{\"type\":\"string\"}]", "#/prefixItems/%31");
    }

    @Test
    void refToEncodedPointerEscapes() {
        assertResolvesToStringSchema("\"$defs\":{\"a/b~c\":{\"type\":\"string\"}}", "#/$defs/a%7E1b%7E0c");
    }

    @Test
    void refPreservesPlusAlongsidePercentEscape() {
        assertResolvesToStringSchema("\"$defs\":{\"a+b c\":{\"type\":\"string\"}}", "#/$defs/a+b%20c");
    }

    private static void assertResolvesToStringSchema(String definitions, String ref) {
        Schema schema = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12)
                .getSchema("{" + definitions + ",\"$ref\":\"" + ref + "\"}");
        assertTrue(schema.validate("\"valid\"", InputFormat.JSON).isEmpty());
        assertEquals(1, schema.validate("1", InputFormat.JSON).size());
    }

    @Test
    void refRejectsLeadingZeroInArrayIndex() {
        Schema schema = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12)
                .getSchema("{\"allOf\":[true,true],\"$ref\":\"#/allOf/01\"}");
        assertThrows(InvalidSchemaRefException.class, () -> schema.validate("1", InputFormat.JSON));
    }

    @ParameterizedTest
    @ValueSource(strings = { "#/$defs/bad%", "#/$defs/bad%2", "#/$defs/bad%GG" })
    void malformedPercentEscapeInRef(String ref) {
        Schema schema = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12)
                .getSchema("{\"$defs\":{},\"$ref\":\"" + ref + "\"}");
        InvalidSchemaRefException exception = assertThrows(InvalidSchemaRefException.class,
                () -> schema.validate("1", InputFormat.JSON));
        assertTrue(exception.getMessage().contains(ref));
        assertInstanceOf(IllegalArgumentException.class, exception.getCause());
    }

    @ParameterizedTest
    @ValueSource(strings = { "#/$defs/bad%", "#/$defs/bad%2", "#/$defs/bad%GG" })
    void malformedPercentEscapeInRefSchemaNode(String ref) {
        Schema schema = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12)
                .getSchema("{\"$defs\":{}}");
        InvalidSchemaRefException exception = assertThrows(InvalidSchemaRefException.class,
                () -> schema.getRefSchemaNode(ref));
        assertTrue(exception.getMessage().contains(ref));
        assertInstanceOf(IllegalArgumentException.class, exception.getCause());
    }

    @Test
    void encodedPercentResolvesLiteralPercent() {
        Schema schema = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12)
                .getSchema("{\"$defs\":{\"bad%\":false},\"$ref\":\"#/$defs/bad%25\"}");
        assertEquals(1, schema.validate("1", InputFormat.JSON).size());
        assertEquals(schema.getSchemaNode().at("/$defs/bad%"), schema.getRefSchemaNode("#/$defs/bad%25"));
    }

    @ParameterizedTest
    @CsvSource({ "DRAFT_2020_12, $defs, false", "DRAFT_2020_12, $defs, true",
            "DRAFT_7, definitions, false", "DRAFT_7, definitions, true" })
    void distinguishPercentEncodedDefinitionNames(SpecificationVersion version, String keyword, boolean reverse) {
        String space = "\"a b\":{\"type\":\"string\"}";
        String percent = "\"a%20b\":{\"type\":\"integer\"}";
        String definitions = reverse ? percent + "," + space : space + "," + percent;
        Schema schema = SchemaRegistry.withDefaultDialect(version).getSchema("{\"" + keyword + "\":{" + definitions
                + "},\"properties\":{\"space\":{\"$ref\":\"#/" + keyword + "/a%20b\"},"
                + "\"percent\":{\"$ref\":\"#/" + keyword + "/a%2520b\"}}}");

        assertTrue(schema.validate("{\"space\":\"ok\",\"percent\":42}", InputFormat.JSON).isEmpty());
        assertEquals(1, schema.validate("{\"space\":42}", InputFormat.JSON).size());
        assertEquals(1, schema.validate("{\"percent\":\"wrong\"}", InputFormat.JSON).size());
    }

    @Test
    void literalPercentInDefinitionDoesNotMaskMalformedRef() {
        Schema schema = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12)
                .getSchema("{\"$defs\":{\"100%\":true},\"$ref\":\"#/$defs/100%\"}");
        InvalidSchemaRefException exception = assertThrows(InvalidSchemaRefException.class,
                () -> schema.validate("1", InputFormat.JSON));
        assertTrue(exception.getMessage().contains("#/$defs/100%"));
        assertInstanceOf(IllegalArgumentException.class, exception.getCause());
    }

    @Test
    void definitionCacheEscapesOnlyThePointer() {
        String id = "https://example.com/a%20b";
        Schema schema = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12)
                .getSchema("{\"$id\":\"" + id + "\",\"$defs\":{\"outer%\":{\"$defs\":{\"inner%\":true}}}}");
        schema.initializeValidators();
        Schema nested = schema.getSchemaContext().getSchemaReferences().get(id + "#/$defs/outer%25/$defs/inner%25");
        assertNotNull(nested);
        assertEquals(id + "#/$defs/outer%/$defs/inner%", nested.getSchemaLocation().toString());
    }

    @ParameterizedTest
    @CsvSource({ "n, %0A", "t, %09", "r, %0D", "b, %08", "f, %0C" })
    void distinguishControlCharactersFromLiteralBackslashes(String escape, String encoded) {
        String literal = "\\\\" + escape;
        String control = "\\" + escape;
        Schema schema = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12)
                .getSchema("{\"$defs\":{\"" + literal + "\":true,\"" + control + "\":false},"
                        + "\"properties\":{\"literal\":{\"$ref\":\"#/$defs/" + literal + "\"},"
                        + "\"encoded\":{\"$ref\":\"#/$defs/%5C" + escape + "\"},"
                        + "\"control\":{\"$ref\":\"#/$defs/" + encoded + "\"}}}");
        assertTrue(schema.validate("{\"literal\":1,\"encoded\":1}", InputFormat.JSON).isEmpty());
        assertEquals(1, schema.validate("{\"control\":1}", InputFormat.JSON).size());
    }

    @Test
    void encodedNameDoesNotMatchMissingDecodedDefinition() {
        Schema schema = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12)
                .getSchema("{\"$defs\":{\"Pick%3CA%3E\":true},\"$ref\":\"#/$defs/Pick%3CA%3E\"}");
        assertThrows(InvalidSchemaRefException.class, () -> schema.validate("1", InputFormat.JSON));
    }
}
