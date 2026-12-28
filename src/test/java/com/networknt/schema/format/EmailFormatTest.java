/*
 * Copyright (c) 2025 the original author or authors.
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

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import com.fasterxml.jackson.databind.node.TextNode;
import com.networknt.schema.Error;
import com.networknt.schema.Schema;
import com.networknt.schema.SchemaRegistry;
import com.networknt.schema.SpecificationVersion;

class EmailFormatTest {

    /** U+00A0 NON-BREAKING SPACE, built from its code point so no invisible character sits in the source. */
    private static final String NBSP = new String(Character.toChars(0x00A0));

    private static final Schema SCHEMA = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12)
            .getSchema("{\"format\":\"email\"}");

    private List<Error> validateEmail(String email) {
        return SCHEMA.validate(TextNode.valueOf(email),
                context -> context.executionConfig(config -> config.formatAssertionsEnabled(true)));
    }

    /** Sanity check that the test harness accepts a plainly valid email. */
    @Test
    void validEmailShouldPass() {
        List<Error> messages = validateEmail("name@email.com");
        assertTrue(messages.isEmpty(), "a plainly valid email should pass");
    }

    /**
     * A quoted local part with an ASCII space ({@code "joe bloggs"@example.com}) is a
     * valid email, so the non-ASCII whitespace guard must not reject it.
     */
    @Test
    void quotedLocalPartWithAsciiSpaceShouldPass() {
        List<Error> messages = validateEmail("\"joe bloggs\"@example.com");
        assertTrue(messages.isEmpty(), "a quoted local part with an ASCII space should stay valid");
    }

    @ParameterizedTest
    @ValueSource(strings = { "a\u00e9@iana.org", "a@\u00e9.org", "\"test\\\u00a9\"@iana.org" })
    void rejectsNonAsciiCharacters(String email) {
        assertFalse(validateEmail(email).isEmpty(), email);
    }

    @Test
    void acceptsAsciiIdnDomain() {
        assertTrue(validateEmail("a@xn--9ca.org").isEmpty());
    }

    /**
     * Before the fix for #1164, a leading non-breaking space (U+00A0) was accepted
     * because the validator excluded only ASCII whitespace.
     */
    @Test
    void emailWithLeadingNbspShouldFail() {
        List<Error> messages = validateEmail(NBSP + "name@email.com");
        assertFalse(messages.isEmpty(), "email with a leading non-breaking space (U+00A0) should be invalid");
    }

    /**
     * The fix generalizes to other non-ASCII whitespace such as U+2003 EM SPACE
     * and U+3000 IDEOGRAPHIC SPACE.
     */
    @ParameterizedTest
    @ValueSource(ints = { 0x2003, 0x3000 })
    void emailWithLeadingUnicodeWhitespaceShouldFail(int codePoint) {
        String whitespace = new String(Character.toChars(codePoint));
        List<Error> messages = validateEmail(whitespace + "name@email.com");
        assertFalse(messages.isEmpty(), "email with a leading non-ASCII whitespace character should be invalid");
    }

    @ParameterizedTest
    @ValueSource(strings = { "a@[127.0.0.1]", "joe.bloggs@[192.0.2.1]" })
    void untaggedIpv4AddressLiteralShouldPass(String email) {
        assertTrue(validateEmail(email).isEmpty());
    }

    @ParameterizedTest
    @ValueSource(strings = { "test@255.255.255.255", "test@127.0.0.1", "test@[127.0.0.1]", "test@123.com" })
    void acceptsIpv4LookingDomainsAndAddressLiterals(String email) {
        assertTrue(validateEmail(email).isEmpty(), email);
    }

    @ParameterizedTest
    @ValueSource(strings = { "test@[127.0.0.256]", "test@[127.0.0.1", "test@a[127.0.0.1]", "test@127..0.1", "test@127.0.0.1." })
    void rejectsMalformedDomainsAndAddressLiterals(String email) {
        assertFalse(validateEmail(email).isEmpty(), email);
    }

    @ParameterizedTest
    @ValueSource(strings = { "test\\@test@iana.org", "test\\a@iana.org", "test\\.@iana.org" })
    void rejectsUnquotedEscapes(String email) {
        assertFalse(validateEmail(email).isEmpty(), email);
    }

    @ParameterizedTest
    @ValueSource(strings = { "\"test\\@test\"@iana.org", "\"test\\a\"@iana.org", "\"test\\\\\"@iana.org" })
    void acceptsQuotedPairs(String email) {
        assertTrue(validateEmail(email).isEmpty(), email);
    }

    @Test
    void quotedPairCannotConsumeTheClosingQuote() {
        assertFalse(validateEmail("\"test\\\"@iana.org").isEmpty());
        assertTrue(validateEmail("\"test\\\"\"@iana.org").isEmpty());
        assertTrue(validateEmail("\"test\\\\\"@iana.org").isEmpty());
    }

    @ParameterizedTest
    @ValueSource(strings = { "\"a\tb\"@iana.org", "\"a\u0000b\"@iana.org", "\"a\u007fb\"@iana.org",
            "\"a\\\u0007b\"@iana.org", "\"a\\\u007fb\"@iana.org" })
    void rejectsQuotedAsciiControls(String email) {
        assertFalse(validateEmail(email).isEmpty(), email);
    }

    @Test
    void acceptsPrintableQuotedPairBoundaries() {
        assertTrue(validateEmail("\"a\\ \\~b\"@iana.org").isEmpty());
    }
}
