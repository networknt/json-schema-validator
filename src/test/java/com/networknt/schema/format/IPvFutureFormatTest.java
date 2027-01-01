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
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.URI;
import java.net.URISyntaxException;
import java.net.URLEncoder;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;

class IPvFutureFormatTest {
    @ParameterizedTest
    @CsvSource(value = {
            // IPvFuture = "v" 1*HEXDIG "." 1*( unreserved / sub-delims / ":" )
            "uri | http://[v1.fe80::a+en1]/p | true",
            "uri | http://[VF.a]:8080/p?q#f | true",
            "uri | http://user:pass@[v7.x]/ | true",
            "uri | http://[v1.x] | true",
            "uri-reference | //[v1.x]/p | true",
            "iri | http://[v1.x]/ƒøø | true",
            "iri | http://u@[v1.x]:8080/ƒøø | true",
            "iri-reference | //u@[v1.x]:/p | true",
            "uri-reference | //u@[v1.x]:8080/p | true",
            "iri-reference | //[v1.x]/p | true",
            "uri | http://[v1.x]#a[b | false",
            "uri | http://[v1.x]#a]b | false",
            "uri | http://[v1.x]#a%5Bb%5D | true",
            "uri-reference | http://[v1.x]#a[b | false",
            "uri-reference | http://[v1.x]#a]b | false",
            "uri-reference | http://[v1.x]#a%5Bb%5D | true",
            "iri | http://[v1.x]#a[b | false",
            "iri | http://[v1.x]#a]b | false",
            "iri | http://[v1.x]#a%5Bb%5D | true",
            "iri-reference | http://[v1.x]#a[b | false",
            "iri-reference | http://[v1.x]#a]b | false",
            "iri-reference | http://[v1.x]#a%5Bb%5D | true",
            "iri | http://\uE000@[v1.x]/ | false",
            "iri | http://\uFDD0@[v1.x]/ | false",
            "iri | http://é@[v1.x]/ | true",
            "iri | http://[v1.x]/?q=\uE000 | true",
            "iri | http://[v1.x]/?q=x#\uE000 | false",
            "iri-reference | http://\uE000@[v1.x]/ | false",
            "iri-reference | http://\uFDD0@[v1.x]/ | false",
            "iri-reference | http://é@[v1.x]/ | true",
            "iri-reference | http://[v1.x]/?q=\uE000 | true",
            "iri-reference | http://[v1.x]/?q=x#\uE000 | false",
            "uri | http://[v1.x]:abc/p | false",
            "uri | http://[v1.x]y/p | false",
            "uri | http://[v.x]/p | false",
            "uri | http://[vg.x]/p | false",
            "uri | http://[v1.]/p | false",
            "uri | http://[v1x]/p | false",
            "uri | http://[v1.x/y]/p | false",
            "uri | http://[v1.%41]/p | false",
            "iri | http://[v1.ƒ]/ | false",
            "uri | http://[v1.x]/a[b | false",
            "uri | [v1.x] | false"
    }, delimiter = '|')
    void authority(String name, String value, boolean valid) {
        for (Format format : new Format[] { new UriFormat(), new UriReferenceFormat(), new IriFormat(),
                new IriReferenceFormat() }) {
            if (format.getName().equals(name)) {
                assertEquals(valid, format.matches(null, value));
                return;
            }
        }
        throw new AssertionError(name);
    }

    static Stream<Arguments> bidiCases() {
        Stream.Builder<Arguments> cases = Stream.builder();
        for (Format format : new Format[] { new IriFormat(), new IriReferenceFormat() }) {
            for (String template : new String[] { "http://u%s@[v1.x]/", "http://[v1.x]/a%sb",
                    "http://[v1.x]/?q=%s", "http://[v1.x]/#%s" }) {
                for (int cp : new int[] { 0x200E, 0x200F, 0x202A, 0x202B, 0x202C, 0x202D, 0x202E,
                        0x061C, 0x2066, 0x2067, 0x2068, 0x2069 }) {
                    cases.add(Arguments.of(format, template, cp));
                }
            }
        }
        return cases.build();
    }

    @ParameterizedTest
    @MethodSource("bidiCases")
    void rejectsOnlyLiteralBidiFormatting(Format format, String template, int codePoint) throws Exception {
        String control = Character.toString((char) codePoint);
        assertTrue(format.matches(null, String.format(template, URLEncoder.encode(control, "UTF-8"))));
        assertFalse(format.matches(null, String.format(template, control)));
    }

    @Test
    void exceptionIndexPointsIntoIPvFutureValue() {
        String value = "http://[v1.x]/ééa b";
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

    @Test
    void subclassGetsIPvFutureValueUnchanged() {
        String value = "http://[v1.x]/a b";
        URISyntaxException[] exception = new URISyntaxException[1];
        AbstractRFC3986Format format = new UriReferenceFormat() {
            @Override
            protected boolean handleException(URISyntaxException e) {
                exception[0] = e;
                return super.handleException(e);
            }
        };
        assertFalse(format.matches(null, value));
        assertEquals(value, exception[0].getInput());
        assertEquals(15, exception[0].getIndex());
        assertEquals(' ', value.charAt(exception[0].getIndex()));
    }

    @Test
    void subclassDoesNotSeeIPvFutureAsIPv6() {
        // a custom format for the IPv6 host [::] only
        AbstractRFC3986Format format = new AbstractRFC3986Format() {
            @Override
            protected boolean validate(URI uri) {
                return "[::]".equals(uri.getHost());
            }

            @Override
            public String getName() {
                return "unspecified-host-uri";
            }
        };
        assertTrue(format.matches(null, "http://[::]/"));
        assertFalse(format.matches(null, "http://[v1.x]/"));
    }

    @Test
    void iriSubclassDoesNotSeeIPvFutureAsIPv6() {
        IriFormat format = new IriFormat() {
            @Override
            protected boolean validate(URI uri) {
                return "[::]".equals(uri.getHost());
            }

            @Override
            public String getName() {
                return "unspecified-host-iri";
            }
        };
        assertTrue(format.matches(null, "http://[::]/\u00E9"));
        assertFalse(format.matches(null, "http://[v1.x]/\u00E9"));
    }

    @Test
    void subclassGetsIPvFutureAuthority() {
        String[] authority = new String[2];
        AbstractRFC3986Format format = new UriFormat() {
            @Override
            protected boolean validate(URI uri) {
                authority[0] = uri.getHost();
                authority[1] = uri.getAuthority();
                return super.validate(uri);
            }
        };
        assertTrue(format.matches(null, "http://[v1.fe80::a+en1]/p"));
        assertNull(authority[0]);
        assertEquals("[v1.fe80::a+en1]", authority[1]);
    }

    @ParameterizedTest
    @CsvSource({
            "http://[v1.x]/, true",
            "http://u@[v1.x]/, false",
            "http://[v1.x]:8080/, false",
            "http://u@[v1.x]:8080/, false",
            "http://u:p@[v1.x]:/, false"
    })
    void subclassKeepsUserInfoAndPortRestrictions(String value, boolean valid) {
        // validate(URI) cannot see the userinfo or the port of an IPvFuture authority
        AbstractRFC3986Format format = new UriFormat() {
            @Override
            protected boolean validate(URI uri) {
                return super.validate(uri) && uri.getUserInfo() == null && uri.getPort() == -1;
            }
        };
        assertEquals(valid, format.matches(null, value));
        assertTrue(format.matches(null, "http://[::1]/"));
        assertFalse(format.matches(null, "http://u@[::1]:8080/"));
    }

    @ParameterizedTest
    @CsvSource({
            "http://[v1.x]/\u00E9, true",
            "http://u@[v1.x]/\u00E9, false",
            "http://[v1.x]:8080/\u00E9, false",
            "http://u@[v1.x]:8080/\u00E9, false"
    })
    void iriSubclassKeepsUserInfoAndPortRestrictions(String value, boolean valid) {
        AbstractRFC3986Format format = new IriFormat() {
            @Override
            protected boolean validate(URI uri) {
                return super.validate(uri) && uri.getUserInfo() == null && uri.getPort() == -1;
            }
        };
        assertEquals(valid, format.matches(null, value));
    }

    @ParameterizedTest
    @CsvSource(value = {
            "http://[v1.x]/ | null | [v1.x] | null",
            "http://u:p%41@[VF.fe80::a+en1]:8080/p?q | u:p%41 | [VF.fe80::a+en1] | 8080",
            "//@[v1.x]:/ | '' | [v1.x] | ''",
            "http://u@[v1.x]?q | u | [v1.x] | null"
    }, delimiter = '|', nullValues = "null")
    void subclassGetsIPvFutureParts(String value, String userInfo, String host, String port) {
        String[] parts = new String[3];
        AbstractRFC3986Format format = new UriReferenceFormat() {
            @Override
            protected boolean validateIpFuture(URI uri, String actualUserInfo, String actualHost,
                    String actualPort) {
                parts[0] = actualUserInfo;
                parts[1] = actualHost;
                parts[2] = actualPort;
                return validate(uri);
            }
        };
        assertTrue(format.matches(null, value));
        assertEquals(userInfo, parts[0]);
        assertEquals(host, parts[1]);
        assertEquals(port, parts[2]);
    }
}
