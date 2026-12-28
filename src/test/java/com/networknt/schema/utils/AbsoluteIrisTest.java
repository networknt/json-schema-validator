/*
 * Copyright (c) 2024 the original author or authors.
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
package com.networknt.schema.utils;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.net.MalformedURLException;
import java.net.URI;
import java.net.URL;
import java.util.Collections;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import com.networknt.schema.AbsoluteIri;

/**
 * Tests for AbsoluteIris.
 */
class AbsoluteIrisTest {
    @Test
    void uri() {
        String result = AbsoluteIris.toUri(AbsoluteIri.of("https://www.example.org/test"));
        assertEquals("https://www.example.org/test", result);
    }

    @Test
    void uriWithQueryString() {
        String result = AbsoluteIris.toUri(AbsoluteIri.of("https://www.example.org/test/?filter[test]=hello"));
        assertEquals("https://www.example.org/test/?filter%5Btest%5D=hello", result);
    }

    @ParameterizedTest
    @ValueSource(strings = { "id=a%20b", "sig=abc%3D", "token=abc==", "q=a=b", "=", "a=&b&&",
            "q=a+b%2fc?x:y", "a=!$&'()*+,;=:@/~", "x%3Dy=%25", "" })
    void preservesRawQuery(String query) {
        String iri = "https://example.com/s.json?" + query;
        assertEquals(iri, AbsoluteIris.toUri(AbsoluteIri.of(iri)));
    }

    @Test
    void escapesOnlyInvalidQueryCharacters() {
        assertEquals("https://example.com/s?filter%5Bx%5D=a%20b+%C3%A9%25zz%25#part",
                AbsoluteIris.toUri(AbsoluteIri.of("https://example.com/s?filter[x]=a b+é%zz%#part")));
    }

    @ParameterizedTest
    @ValueSource(strings = { "/s.json", ":8443/s.json", "/a:b/s.json", "/s.json?q=a:b",
            ":8443/a:b//s.json?sig=abc%3D&token=x==", ":8443?next=https://example.org/a?b=c" })
    void convertsOnlyTheUnicodeHost(String suffix) {
        assertEquals("https://xn--bcher-kva.example" + suffix,
                AbsoluteIris.toUri(AbsoluteIri.of("https://bücher.example" + suffix)));
    }

    @ParameterizedTest
    @ValueSource(strings = { "\uff0f", "\uff1f", "\uff03", "\uff20", "\uff1a", "\uff3b", "\uff3d",
            "\uff3c", "\uff05", "\u00a0" })
    void rejectsHostConversionThatIntroducesUriSyntax(String character) {
        String host = "a" + character + "b.example";
        assertThrows(IllegalArgumentException.class, () -> AbsoluteIris.unicodeToASCII(host));
        assertThrows(IllegalArgumentException.class, () -> AbsoluteIris.toUri(AbsoluteIri.of("https://" + host + "/s")));
        assertThrows(IllegalArgumentException.class, () -> AbsoluteIris.toUri(AbsoluteIri.of("https://" + host + ":8443/s")));
    }

    @Test
    void preservesUserInfoAndIpv6Literals() {
        assertEquals("https://user:pass@xn--bcher-kva.example:8443/s",
                AbsoluteIris.toUri(AbsoluteIri.of("https://user:pass@bücher.example:8443/s")));
        assertEquals("https://[::1]:8443/%C3%A9?q=a:b",
                AbsoluteIris.toUri(AbsoluteIri.of("https://[::1]:8443/é?q=a:b")));
    }

    @Test
    void iriDomain() {
        String result = AbsoluteIris.toUri(AbsoluteIri.of("https://Bücher.example"));
        assertEquals("https://xn--bcher-kva.example", result);
    }

    @Test
    void overlongUnicodeHostFallsBackToOriginalHost() {
        String host = String.join("", Collections.nCopies(2000, "é")) + ".example";
        assertEquals(host, AbsoluteIris.unicodeToASCII(host));

        String iri = "https://" + host + "/s.json";
        assertEquals(URI.create(iri).toASCIIString(), AbsoluteIris.toUri(AbsoluteIri.of(iri)));
    }

    @Test
    void iriDomainWithPath() {
        String result = AbsoluteIris.toUri(AbsoluteIri.of("https://Bücher.example/assets/produktdatenblätter.pdf"));
        result = URI.create(result).toASCIIString();
        assertEquals("https://xn--bcher-kva.example/assets/produktdatenbl%C3%A4tter.pdf", result);
    }
    
    @Test
    void uriDomainWithPath() {
        String result = AbsoluteIris.toUri(AbsoluteIri.of("https://www.example.org/assets/produktdatenblätter.pdf"));
        result = URI.create(result).toASCIIString();
        assertEquals("https://www.example.org/assets/produktdatenbl%C3%A4tter.pdf", result);
    }

    @Test
    void iriDomainWithPathTrailingSlash() {
        String result = AbsoluteIris.toUri(AbsoluteIri.of("https://Bücher.example/assets/produktdatenblätter/"));
        assertEquals("https://xn--bcher-kva.example/assets/produktdatenbl%C3%A4tter/", result);
    }

    @Test
    void iriDomainWithQueryString() throws MalformedURLException {
        String result = AbsoluteIris.toUri(AbsoluteIri.of("https://Bücher.example/assets/produktdatenblätter/?filter[test]=hello"));
        assertEquals("https://xn--bcher-kva.example/assets/produktdatenbl%C3%A4tter/?filter%5Btest%5D=hello", result);
        URL url = URI.create(result).toURL();
        assertEquals("https", url.getProtocol());
        assertEquals("xn--bcher-kva.example", url.getHost());
        assertEquals("/assets/produktdatenbl%C3%A4tter/", url.getPath());
        assertEquals("filter%5Btest%5D=hello", url.getQuery());
    }
    
    @Test
    void invalid() {
        String result = AbsoluteIris.toUri(AbsoluteIri.of("www.example.org/test"));
        assertEquals("www.example.org/test", result);
    }
}
