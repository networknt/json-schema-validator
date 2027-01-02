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
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import com.networknt.schema.Error;
import com.networknt.schema.InputFormat;
import com.networknt.schema.Schema;
import com.networknt.schema.SchemaRegistry;
import com.networknt.schema.SpecificationVersion;

/**
 * Tests the values that java.net.URI cannot parse but RFC 3986 allows: an empty authority, or an empty hier-part with
 * or without a fragment.
 */
class UriFallbackFormatTest {

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            // scheme ":" "//" with an empty authority, and scheme ":" with an empty hier-part
            "uri | http:// | true",
            "uri | a+b.c-d9:// | true",
            "uri | about: | true",
            "iri | http:// | true",
            "uri-reference | http:// | true",
            "uri-reference | about: | true",
            "iri-reference | about: | true",
            // the network-path reference "//" has no scheme, so it is not an absolute URI
            "uri | // | false",
            "iri | // | false",
            "uri-reference | // | true",
            "iri-reference | // | true",
            // scheme = ALPHA *( ALPHA / DIGIT / "+" / "-" / "." )
            "uri | 1http:// | false",
            "uri | bar,baz:// | false",
            "uri | ,: | false",
            "uri | :// | false",
            "uri-reference | 1http: | false",
            "uri-reference | 1http:// | false",
            "iri-reference | bar,baz: | false",
            "iri | 1http:// | false",
            "iri | about: | true",
            // the empty scheme that 3.0.9 accepted
            "iri | :// | false",
            "uri-reference | :// | false",
            "iri-reference | :// | false",
            // scheme ":" "#" fragment, with an empty hier-part
            "uri | about:#frag | true",
            "uri | about:# | true",
            "uri-reference | about:#frag | true",
            "uri | about:#a b | false",
            "uri | about:#\u0192 | false",
            "iri | about:#\u0192 | true",
            "iri | about:#a\u202Eb | false",
            // the value is checked as it is: JDK 25 trims the input of the URISyntaxException
            "uri | ' http://' | false",
            "uri | 'about: ' | false",
            "uri-reference | ' // ' | false",
            "iri | ' about:#frag' | false",
    })
    void fallback(String format, String value, boolean valid) {
        Schema schema = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12)
                .getSchema("{\"format\":\"" + format + "\"}");
        List<Error> messages = schema.validate("\"" + value + "\"", InputFormat.JSON,
                executionContext -> executionContext
                        .executionConfig(executionConfig -> executionConfig.formatAssertionsEnabled(true)));
        assertEquals(valid, messages.isEmpty(), () -> format + " " + value + ": " + messages);
    }

    @Test
    void subclassGetsValueUnchanged() {
        String[] input = new String[1];
        AbstractRFC3986Format format = new UriReferenceFormat() {
            @Override
            protected boolean handleException(URISyntaxException e) {
                input[0] = e.getInput();
                return super.handleException(e);
            }
        };
        assertFalse(format.matches(null, "  http:// "));
        assertEquals("  http:// ", input[0]);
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
        AbstractRFC3987Format format = new AbstractRFC3987Format() {
            @Override
            protected boolean validateIri(URI uri) {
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
            protected boolean validateIri(URI uri) {
                return super.validateIri(uri) && uri.getUserInfo() == null && uri.getPort() == -1;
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

    @Test
    void subclassValidatesFallback() {
        // a custom format for absolute https URIs only
        AbstractRFC3986Format format = new AbstractRFC3986Format() {
            @Override
            protected boolean validate(URI uri) {
                return uri.isAbsolute() && "https".equals(uri.getScheme());
            }

            @Override
            public String getName() {
                return "https-uri";
            }
        };
        assertTrue(format.matches(null, "https://"));
        assertFalse(format.matches(null, "//"));
        assertFalse(format.matches(null, "http://"));
        assertFalse(format.matches(null, "ftp:"));
    }
}
