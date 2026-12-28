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
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import com.networknt.schema.Error;
import com.networknt.schema.InputFormat;
import com.networknt.schema.Schema;
import com.networknt.schema.SchemaRegistry;
import com.networknt.schema.SpecificationVersion;
import com.networknt.schema.serialization.JsonMapperFactory;

class EmailFormatTest {

    /** U+00A0 NON-BREAKING SPACE, built from its code point so no invisible character sits in the source. */
    private static final String NBSP = new String(Character.toChars(0x00A0));

    /**
     * Validates {@code email} against a {@code {"format": "email"}} schema with
     * format assertions turned on, and returns the validation errors. The email is
     * serialized via the mapper so a value containing quotes is escaped correctly.
     */
    private List<Error> validateEmail(String email) {
        String schemaData = "{\r\n"
                + "  \"format\": \"email\"\r\n"
                + "}";
        String inputData = JsonMapperFactory.getInstance().writeValueAsString(email);
        Schema schema = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12).getSchema(schemaData);
        return schema.validate(inputData, InputFormat.JSON,
                executionContext -> executionContext.executionConfig(executionConfig -> executionConfig.formatAssertionsEnabled(true)));
    }

    @Test
    @Timeout(5)
    void repeatedSeparatorsWithInvalidDomainShouldFailPromptly() {
        assertFalse(validateEmail("@".repeat(80000) + " ").isEmpty());
    }

    @Test
    void quotedLocalPartMayContainAtSign() {
        assertTrue(validateEmail("\"a@b\"@example.com").isEmpty());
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
     * Reproduces issue #1164: a leading non-breaking space (U+00A0) should make
     * the email invalid, just like a regular leading space does, but it is
     * currently accepted because the validator only excludes ASCII whitespace.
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

    /**
     * The {@code IPv6:} tag of an RFC 5321 address literal is case-insensitive
     * (RFC 5234 quoted strings), so {@code a@[ipv6:::1]} is as valid as
     * {@code a@[IPv6:::1]}.
     */
    @ParameterizedTest
    @ValueSource(strings = { "a@[IPv6:::1]", "a@[ipv6:::1]", "a@[IPV6:::1]", "joe.bloggs@[iPv6:2001:db8::1]",
            "a@[IPv6:2001:DB8::1]", "a@[IPv6:::]",
            "a@[IPv6:::ffff:192.0.2.1]", "a@[IPv6:2001:db8:0:0:0:0:192.0.2.1]",
            "a@[ipv6:1:2:3::4:5:6]", "a@[IPv6:1:2::3:4:192.0.2.1]" })
    void ipv6AddressLiteralTagIsCaseInsensitive(String email) {
        List<Error> messages = validateEmail(email);
        assertTrue(messages.isEmpty(), "an IPv6 address literal should be valid whatever the case of its tag");
    }

    /** The tag must still be followed by a valid IPv6 address, not an IPv4 address. */
    @ParameterizedTest
    @ValueSource(strings = { "a@[ipv6:]", "a@[ipv6:::g]", "a@[IPv6:IPv6:::1]",
            "a@[IPv6:2001:db8::IPv6:1]", "a@[ipv6:1.2.3.4]", "a@[IPV6:127.0.0.1]", "a@[IPv6:1.2.3.4]",
            "a@[IPv6:fe80::1%eth0]", "a@[ipv6:::1/64]", "a@[IPv6:fe80::1%]]", "a@[ipv6:::1",
            "a@[IPv6:+1::1]", "a@[IPv6:-0::1]",
            "a@[IPv6:1:2:3:4:5:6:7::]", "a@[ipv6:1:2:3::4:5:192.0.2.1]" })
    void ipv6AddressLiteralWithInvalidAddressShouldFail(String email) {
        List<Error> messages = validateEmail(email);
        assertFalse(messages.isEmpty(), "an IPv6 address literal with an invalid address should be invalid");
    }

    /** Only an ASCII spelling of the {@code IPv6:} tag marks an IPv6 address literal. */
    @ParameterizedTest
    @ValueSource(strings = { "a@[::1]", "joe.bloggs@[2001:db8::1]", "a@[ipv4:::1]" })
    void addressLiteralWithInvalidIpv6TagShouldFail(String email) {
        List<Error> messages = validateEmail(email);
        assertFalse(messages.isEmpty(), "an address literal whose tag is not an ASCII IPv6: tag should be invalid");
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
