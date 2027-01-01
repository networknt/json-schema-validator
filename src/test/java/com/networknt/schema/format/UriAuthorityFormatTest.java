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

import java.util.List;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import com.networknt.schema.Error;
import com.networknt.schema.InputFormat;
import com.networknt.schema.Schema;
import com.networknt.schema.SchemaRegistry;
import com.networknt.schema.SpecificationVersion;

/**
 * Tests the RFC 3986 section 3.2 authority checks shared by the uri, uri-reference, iri and iri-reference formats.
 */
class UriAuthorityFormatTest {

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            // port = *DIGIT
            "uri | http://example.com:8080/p | true",
            "uri | http://example.com:/p | true",
            "uri | http://example.com:abc/p | false",
            "uri | http://example.com:80a/p | false",
            "uri | http://[::1]:8080/p | true",
            // userinfo = *( unreserved / pct-encoded / sub-delims / ":" )
            "uri | http://user:pass@example.com/p | true",
            "uri | http://us%40er@example.com/p | true",
            "uri | http://a@b@example.com/p | false",
            // reg-name: a registry-based name that java.net.URI cannot parse as a server is still valid
            "uri | http://a_b.example/p | true",
            "uri | http://087.10.0.1/ | true",
            // IP-literal = "[" ( IPv6address / IPvFuture ) "]"
            "uri | http://[2001:db8::7]/p | true",
            "uri | http://[::ffff:1.2.3.4]/p | true",
            "uri | http://[::ffff:01.2.3.4]/p | false",
            "uri | http://[fe80::1%25en1]/p | false",
            "uri | http://2001:db8::1/p | false",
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
            "uri | [v1.x] | false",
            // no authority, or an empty one
            "uri | http:// | true",
            "uri | about: | true",
            "uri | urn:example:resource | true",
            "uri-reference | //example.com:abc/p | false",
            "uri-reference | //a@b@example.com/ | false",
            "uri-reference | //[::ffff:192.168.0.01]/p | false",
            "uri-reference | //example.com:8080/p | true",
            "uri-reference | /p | true",
            // ucschar is allowed in the userinfo and the host of an IRI only
            "iri | http://â@ƒøø.ßår/ | true",
            "iri | http://â@b@ƒøø.ßår/ | false",
            "iri | http://ƒøø.ßår:abc/path | false",
            "iri | http://ƒøø.ßår:8080/path | true",
            "iri-reference | //ƒøø.ßår/p | true",
            "iri-reference | //ƒøø.ßår:abc/p | false",
            "uri | http://ƒøø.ßår/ | false",
            // a percent-encoded "::" is a valid reg-name, not an IPv6 address
            "uri | http://1%3A%3A2/ | true",
            "iri | http://1%3A%3A2/ | true",
            "iri-reference | //1%3A%3A2/ | true",
            // RFC 3987 section 4.1 forbids bidirectional formatting characters anywhere in an IRI
            "iri | http://ex\u202Eample/ | false",
            "iri | http://ex\u200Fample/ | false",
            "iri-reference | //ex\u202Aample/p | false",
            "iri | http://example.com/a\u202Eb | false",
            "iri | http://example.com/?q=\u200F | false",
            "iri-reference | /a\u202Db | false",
            "iri | http://example.com/#\u202A | false",
            "iri-reference | http://example.com/?q=\u200F | false",
            "iri-reference | http://example.com/#\u202A | false",
            "uri | http://example.com/a\u202Eb | false",
            "iri | http://a\u202Eb@example.com/ | false",
            "iri | http://example.com/a%E2%80%AEb | true",
            // Unicode bidi characters added after RFC 3987: ALM and the isolates
            "iri | http://ex\u2067ample/ | false",
            "iri-reference | /a\u061Cb | false",
            "iri | http://example.com/a\u2069b | false",
            "uri | http://example.com/a%E2%80%AEb | true",
    })
    void authority(String format, String value, boolean valid) {
        Schema schema = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12)
                .getSchema("{\"format\":\"" + format + "\"}");
        List<Error> messages = schema.validate("\"" + value + "\"", InputFormat.JSON,
                executionContext -> executionContext
                        .executionConfig(executionConfig -> executionConfig.formatAssertionsEnabled(true)));
        assertEquals(valid, messages.isEmpty(), () -> format + " " + value + ": " + messages);
    }
}
