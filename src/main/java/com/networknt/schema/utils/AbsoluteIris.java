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

import java.net.IDN;
import java.net.URI;
import java.nio.charset.StandardCharsets;

import com.networknt.schema.AbsoluteIri;

/**
 * Utility functions for AbsoluteIri.
 */
public class AbsoluteIris {
    /**
     * Converts an IRI to a URI.
     * 
     * @param iri the IRI to convert
     * @return the URI string
     */
    public static String toUri(AbsoluteIri iri) {
        String value = iri.toString();
        int query = value.indexOf('?');
        int fragment = value.indexOf('#');
        if (query >= 0 && (fragment < 0 || query < fragment)) {
            int end = fragment < 0 ? value.length() : fragment;
            StringBuilder result = new StringBuilder(value.length());
            result.append(value, 0, query + 1);
            handleQuery(result, value.substring(query + 1, end));
            value = result.append(value, end, value.length()).toString();
        }
        if (isAscii(value)) {
            return value;
        }

        URI uri = URI.create(value);
        // URI.getHost() can be null for an internationalized name. Isolate the
        // host in the raw authority without decoding user info or changing the port.
        String authority = uri.getRawAuthority();
        if (authority == null || isAscii(authority)) {
            return uri.toASCIIString();
        }
        int start = authority.lastIndexOf('@') + 1;
        if (authority.startsWith("[", start)) {
            return uri.toASCIIString();
        }
        int port = authority.indexOf(':', start);
        int end = port < 0 ? authority.length() : port;
        String host = authority.substring(start, end);
        if (isAscii(host)) {
            return uri.toASCIIString();
        }
        int offset = value.indexOf("//") + 2;
        String converted = value.substring(0, offset + start) + unicodeToASCII(host) + value.substring(offset + end);
        return URI.create(converted).toASCIIString();
    }

    /**
     * Determine if a string is US ASCII.
     * 
     * @param value to test
     * @return true if ASCII
     */
    static boolean isAscii(String value) {
        return value.codePoints().allMatch(ch -> ch < 0x7F);
    }

    private static final String HEX = "0123456789ABCDEF";

    // RFC 3986 section 3.4 allows '=' and '&' as data. Treat the query as a
    // single component so signed URLs retain their exact delimiters and escapes.
    static void handleQuery(StringBuilder result, String query) {
        byte[] bytes = query.getBytes(StandardCharsets.UTF_8);
        for (int i = 0; i < bytes.length; i++) {
            int c = bytes[i] & 0xff;
            boolean escape = c == '%' && i + 2 < bytes.length
                    && Character.digit(bytes[i + 1], 16) >= 0 && Character.digit(bytes[i + 2], 16) >= 0;
            if (escape || (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || (c >= '0' && c <= '9')
                    || "-._~!$&'()*+,;=:@/?".indexOf(c) >= 0) {
                result.append((char) c);
            } else {
                result.append('%').append(HEX.charAt(c >>> 4)).append(HEX.charAt(c & 0xf));
            }
        }
    }

    // The following routines are from apache commons validator routines
    // DomainValidator
    static String unicodeToASCII(final String input) {
        final String ascii;
        try {
            ascii = IDN.toASCII(input);
        } catch (final RuntimeException e) {
            // Some JDKs throw a plain RuntimeException for overlong labels.
            return input;
        }
        // IDN mapping can introduce URI delimiters. A converted host must
        // remain a single host when the URI is parsed again.
        for (int i = 0; i < ascii.length(); i++) {
            char ch = ascii.charAt(i);
            if (ch <= ' ' || ch == 0x7f || "/?#@:[]\\%".indexOf(ch) >= 0) {
                throw new IllegalArgumentException("Invalid character in converted IRI host");
            }
        }
        if (IDNBUGHOLDER.IDN_TOASCII_PRESERVES_TRAILING_DOTS) {
            return ascii;
        }
        final int length = input.length();
        if (length == 0) { // check there is a last character
            return input;
        }
        // RFC3490 3.1. 1)
        // Whenever dots are used as label separators, the following
        // characters MUST be recognized as dots: U+002E (full stop), U+3002
        // (ideographic full stop), U+FF0E (fullwidth full stop), U+FF61
        // (halfwidth ideographic full stop).
        final char lastChar = input.charAt(length - 1);// fetch original last char
        switch (lastChar) {
        case '\u002E': // "." full stop
        case '\u3002': // ideographic full stop
        case '\uFF0E': // fullwidth full stop
        case '\uFF61': // halfwidth ideographic full stop
            return ascii + "."; // restore the missing stop
        default:
            return ascii;
        }
    }

    private static class IDNBUGHOLDER {
        private static final boolean IDN_TOASCII_PRESERVES_TRAILING_DOTS = keepsTrailingDot();

        private static boolean keepsTrailingDot() {
            final String input = "a."; // must be a valid name
            return input.equals(IDN.toASCII(input));
        }
    }

}
