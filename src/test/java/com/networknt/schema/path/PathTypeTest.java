package com.networknt.schema.path;

import static org.junit.jupiter.api.Assertions.*;

import java.time.Duration;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class PathTypeTest {

    @Test
    void rejectNull() {
        Assertions.assertThrowsExactly(IllegalArgumentException.class, () -> {
            PathType.fromJsonPath(null);
        });
    }

    @Test
    void rejectEmptyString() {
        Assertions.assertThrowsExactly(IllegalArgumentException.class, () -> {
            PathType.fromJsonPath("");
        });
    }

    @Test
    void acceptRoot() {
        assertEquals("", PathType.fromJsonPath("$"));
    }

    @Test
    void acceptSimpleIndex() {
        assertEquals("/0", PathType.fromJsonPath("$[0]"));
    }

    @Test
    void acceptSimpleProperty() {
        assertEquals("/a", PathType.fromJsonPath("$.a"));
    }

    @Test
    void acceptEscapedProperty() {
        assertEquals("/a", PathType.fromJsonPath("$['a']"));
    }

    @Test
    void hasSpecialCharacters() {
        assertEquals("/a.b/c-d", PathType.fromJsonPath("$['a.b']['c-d']"));
    }

    @Test
    void acceptNestedProperty() {
        assertEquals("/a/b", PathType.fromJsonPath("$.a.b"));
    }

    @Test
    void acceptPropertyFollowedBySelector() {
        assertEquals("/a/0/b", PathType.fromJsonPath("$.a[0].b"));
        assertEquals("/a/b.c", PathType.fromJsonPath("$.a['b.c']"));
    }

    @Test
    void convertJsonPathToJsonPointer() {
        assertEquals("/items/0/name", PathType.JSON_PATH.convertToJsonPointer("$.items[0].name"));
    }

    @Test
    void roundTripJsonPath() {
        StringBuilder path = new StringBuilder(PathType.JSON_PATH.getRoot());
        StringBuilder pointer = new StringBuilder(PathType.JSON_POINTER.getRoot());
        for (String name : new String[] { "it's", "ab\\", "\\'", "a/b", "a~b", "a]b", "\\n", "é2",
                "", "line\nbreak", "\t", "\r", "\b", "\f", "😀", "😀." }) {
            PathType.JSON_PATH.append(path, name);
            PathType.JSON_POINTER.append(pointer, name);
        }
        assertTimeoutPreemptively(Duration.ofSeconds(2), () ->
                assertEquals(pointer.toString(), PathType.JSON_PATH.convertToJsonPointer(path.toString())));
    }

    @Test
    void escapeBackslashesAndControlsWhenGeneratingJsonPath() {
        StringBuilder path = new StringBuilder("$");
        PathType.JSON_PATH.append(path, "ab\\");
        PathType.JSON_PATH.append(path, "\n\u0001");
        assertEquals("$['ab\\\\']['\\n\\u0001']", path.toString());
        assertEquals("/ab\\/\\n\u0001", PathType.fromJsonPath(path.toString()));
    }

    @Test
    void decodeQuotedNamesBeforeEscapingPointerTokens() {
        assertEquals("/a~1b/a~0b", PathType.fromJsonPath("$['a/b']['a~b']"));
        assertEquals("/a]b/c", PathType.fromJsonPath("$['a]b'].c"));
        assertEquals("/~0~1~1", PathType.fromJsonPath("$['\\u007e\\u002f\\/']"));
        assertEquals("/a\"b/", PathType.fromJsonPath("$[\"a\\\"b\"]['']"));
        assertEquals("/\\n\\r\\t\\b\\f", PathType.fromJsonPath("$['\\n\\r\\t\\b\\f']"));
        assertEquals("/😀/12", PathType.fromJsonPath("$['\\uD83D\\uDE00'][12]"));
    }

    @Test
    void allowWhitespaceInsideBrackets() {
        assertEquals("/a/0/ b ", PathType.fromJsonPath("$[ 'a' ][\t0\r\n][ \" b \" ]"));
        assertEquals("/\\n", PathType.fromJsonPath("$['\\u000a']"));
    }

    @Test
    void displayUnpairedSurrogatesAsEscapes() {
        StringBuilder path = new StringBuilder("$");
        PathType.JSON_PATH.append(path, "\uD800");
        PathType.JSON_PATH.append(path, "a\uDC00");
        assertEquals("$['\\ud800']['a\\udc00']", path.toString());
    }

    @ParameterizedTest
    @ValueSource(strings = { "$..a", "$.a.", "$.a..b", "$.", "$.*", "$.a~b", "$.a/b", "$.0a",
            "$[ ]", "$[ 01 ]", "$[1 2]", "$[ 0 , 1 ]", "$[\f0]", "$.\uD800", "$['\uDC00']",
            "$['\\u+001']", "$['\\u１２３４']", "$[*]", "$[1:3]", "$[-1]", "$[01]", "$[]", "$[1,2]", "$[a]", "$[", "$[0",
            "$['a'", "$['a'junk]", "$['a]", "$['\\q']", "$['\\u12']", "$['\\u00zz']", "$['\\uD800']",
            "$['\\uDC00']", "$['\\uD800\\u0041']", "$['a\nb']", "$['a\\" })
    void rejectInvalidOrUnsupportedSelectors(String path) {
        assertThrows(IllegalArgumentException.class, () -> PathType.JSON_PATH.convertToJsonPointer(path));
    }
}
