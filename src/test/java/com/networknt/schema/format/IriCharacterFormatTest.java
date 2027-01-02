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
package com.networknt.schema.format;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.net.URISyntaxException;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * Tests that iri and iri-reference allow only the non-ASCII characters RFC 3987 allows: {@code ucschar}, and
 * {@code iprivate} in the query.
 */
class IriCharacterFormatTest {
    private static final Format IRI = new IriFormat();
    private static final Format IRI_REFERENCE = new IriReferenceFormat();
    private static final Format URI = new UriFormat();
    private static final Format URI_REFERENCE = new UriReferenceFormat();

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "http://x/\u00E9?\u00E9#\u00E9 | true",
            // iprivate only in the query
            "http://x/?q=\uE000 | true",
            "http://x/?q=\uDB80\uDC00 | true",
            "http://x/\uE000 | false",
            "http://x/\uDB80\uDC00 | false",
            "http://x/?a#\uE000 | false",
            "http://\uE000.example/ | false",
            // noncharacters and lone surrogates
            "http://x/\uFDD0 | false",
            "http://x/?q=\uFFFE | false",
            "http://x/\uD800 | false",
            "about:#\uFFFF | false",
            // ucschar boundaries: U+FFEF, and no U+FFF0 to U+FFFD
            "http://x/\uFFEF | true",
            "http://x/\uFFF0 | false",
            "http://x/a\uFFFDb | false",
            // supplementary planes: emoji, U+xFFFE, and no U+E0000 to U+E0FFF
            "http://x/\uD83D\uDE00 | true",
            "http://x/\uD83F\uDFFE | false",
            "http://x/\uDB40\uDD00 | false",
            "http://x/\uDB43\uDFFF | false",
            "http://x/\uDB44\uDC00 | true",
            // the upper end of iprivate
            "http://x/?\uDBFF\uDFFD | true",
            "http://x/?\uDBFF\uDFFE | false",
            // the lower end of U+FDF0 to U+FFEF, and the end of the plane-15 iprivate range
            "http://x/\uFDEF | false",
            "http://x/\uFDF0 | true",
            "http://x/?\uDBBF\uDFFD | true",
            "http://x/?\uDBBF\uDFFE | false",
            // Unicode space characters are ucschar, although java.net.URI cannot parse them
            "http://x/a\u00A0b | true",
            "http://x/a\u2028b | true",
            "http://x/a\u3000b?\u3000#\u3000 | true",
            "http://a\u00A0b/ | true",
            "http://\u3000@example.com/ | true",
            "about:#\u00A0 | true",
            "http://x/a b | false",
            "http://x/a\u0085b | false",
            "http://x/\u00A0\u202E | false",
            // where ucschar is not allowed: the port, an IP-literal and the scheme
            "http://x:\u00A080/ | false",
            "http://[\u3000::1]/ | false",
            "h\u00A0ttp://x/ | false",
    })
    void iri(String value, boolean valid) {
        assertEquals(valid, IRI.matches(null, value), value);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "?\uE000 | true",
            "#\uFFFE | false",
            "/a\uE000 | false",
            "/a\u00E9 | true",
            "/a\u00A0b | true",
            "//a\u3000b/c\u2028d | true",
            "/a\u0085b | false",
    })
    void iriReference(String value, boolean valid) {
        assertEquals(valid, IRI_REFERENCE.matches(null, value), value);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "http://x/a\u00A0b",
            "http://a\u3000b/",
            "about:#\u2028",
    })
    void uriRejectsSpaceChars(String value) {
        assertFalse(URI.matches(null, value), value);
        assertFalse(URI_REFERENCE.matches(null, value), value);
    }

    @Test
    void exceptionIndexPointsIntoValue() {
        String value = "http://x/\u3000\u3000a b";
        URISyntaxException[] exception = new URISyntaxException[1];
        Format format = new IriFormat() {
            @Override
            protected boolean handleException(URISyntaxException e) {
                exception[0] = e;
                return super.handleException(e);
            }
        };
        assertFalse(format.matches(null, value));
        assertEquals(value, exception[0].getInput());
        assertEquals(12, exception[0].getIndex());
        assertEquals(' ', value.charAt(exception[0].getIndex()));
    }

    @Test
    void exceptionIndexPointsIntoIPvFutureValue() {
        String value = "http://[v1.x]/\u3000\u3000a b";
        URISyntaxException[] exception = new URISyntaxException[1];
        Format format = new IriFormat() {
            @Override
            protected boolean handleException(URISyntaxException e) {
                exception[0] = e;
                return super.handleException(e);
            }
        };
        assertFalse(format.matches(null, value));
        assertEquals(value, exception[0].getInput());
        assertEquals(17, exception[0].getIndex());
        assertEquals(' ', value.charAt(exception[0].getIndex()));
    }
}
