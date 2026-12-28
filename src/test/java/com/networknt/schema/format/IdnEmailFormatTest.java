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

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import com.fasterxml.jackson.databind.node.TextNode;
import com.networknt.org.apache.commons.validator.routines.EmailValidator;
import com.networknt.schema.Error;
import com.networknt.schema.Schema;
import com.networknt.schema.SchemaRegistry;
import com.networknt.schema.SpecificationVersion;

class IdnEmailFormatTest {

    /** U+00A0 NON-BREAKING SPACE, built from its code point so no invisible character sits in the source. */
    private static final String NBSP = new String(Character.toChars(0x00A0));

    private static final Schema SCHEMA = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12)
            .getSchema("{\"format\":\"idn-email\"}");

    private List<Error> validateIdnEmail(String email) {
        return SCHEMA.validate(TextNode.valueOf(email),
                context -> context.executionConfig(config -> config.formatAssertionsEnabled(true)));
    }

    /** Sanity check that the test harness accepts a plainly valid idn-email. */
    @Test
    void validIdnEmailShouldPass() {
        List<Error> messages = validateIdnEmail("name@email.com");
        assertTrue(messages.isEmpty(), "a plainly valid idn-email should pass");
    }

    /**
     * idn-email allows non-ASCII letters (unlike ASCII-only email), so the narrow
     * whitespace-only guard must not reject a non-ASCII letter in the local part.
     */
    @Test
    void idnEmailWithNonAsciiLetterShouldPass() {
        // U+00FC LATIN SMALL LETTER U WITH DIAERESIS, built from its code point.
        String localPart = "m" + new String(Character.toChars(0x00FC)) + "nchen";
        List<Error> messages = validateIdnEmail(localPart + "@example.com");
        assertTrue(messages.isEmpty(), "idn-email should allow a non-ASCII letter in the local part");
    }

    /**
     * idn-email shares EmailFormat's delegation, so a leading non-breaking space
     * (U+00A0) must be rejected here too.
     */
    @Test
    void idnEmailWithLeadingNbspShouldFail() {
        List<Error> messages = validateIdnEmail(NBSP + "name@email.com");
        assertFalse(messages.isEmpty(), "idn-email with a leading non-breaking space (U+00A0) should be invalid");
    }

    /**
     * The fix generalizes to other non-ASCII whitespace such as U+2003 EM SPACE
     * and U+3000 IDEOGRAPHIC SPACE, mirroring the equivalent EmailFormatTest case.
     */
    @ParameterizedTest
    @ValueSource(ints = { 0x2003, 0x3000 })
    void idnEmailWithLeadingUnicodeWhitespaceShouldFail(int codePoint) {
        String whitespace = new String(Character.toChars(codePoint));
        List<Error> messages = validateIdnEmail(whitespace + "name@email.com");
        assertFalse(messages.isEmpty(), "idn-email with a leading non-ASCII whitespace character should be invalid");
    }

    @ParameterizedTest
    @ValueSource(strings = { "a@[127.0.0.1]", "joe.bloggs@[192.0.2.1]" })
    void untaggedIpv4AddressLiteralShouldPass(String email) {
        assertTrue(validateIdnEmail(email).isEmpty());
    }

    @Test
    void acceptsIpv4LookingDomain() {
        assertTrue(validateIdnEmail("\u03b4@255.255.255.255").isEmpty());
    }

    @ParameterizedTest
    @ValueSource(strings = { "\u03b4\u03bf\u03ba\u03b9\u03bc\u03ae@\u0300\ub840.\ud14c\uc2a4\ud2b8", "user@\u0300a.example.com",
            "user@xn--a-fgb.com", "user@xn--a-ifb.com", "user@xn--a-6xb.com", "user@xn--a-eim.com",
            "user@xn--a-ubb.com", "user@a.XN--A-UBB.com", "user@\u00ad\u0300a.com",
            "user@a.\u0300b.com", "user@a\u3002\u0300b.com" })
    void rejectsDomainLabelsStartingWithCombiningMarks(String email) {
        assertFalse(validateIdnEmail(email).isEmpty(), email);
    }

    @ParameterizedTest
    @ValueSource(strings = { "user@xn--caf-dma.com", "user@cafe\u0301.com", "cafe\u0301@example.com", "\u0300@example.com",
            "\"a.\u0300@b\"@example.com", "user@[127.0.0.1]" })
    void acceptsCombiningMarksOutsideDomainLabelStart(String email) {
        assertTrue(validateIdnEmail(email).isEmpty(), email);
    }

    @Test
    void customValidatorCanAcceptDomainsOutsideJdkIdnSupport() {
        String adlam = new String(new int[] { 0x1e922, 0x1e923 }, 0, 2);
        IdnEmailFormat format = new IdnEmailFormat(new EmailValidator(true, true) {
            @Override
            protected boolean isValidDomain(String domain) {
                return domain.startsWith(adlam + ".");
            }
        });
        assertTrue(format.matches(null, "user@" + adlam + ".com"));
        assertFalse(format.matches(null, "user@" + adlam + ".xn--a-fgb.com"));
        assertFalse(format.matches(null, "user@example.com"));
    }

    @Test
    void rejectsUnquotedEscapeButAllowsQuotedPair() {
        assertFalse(validateIdnEmail("\u03b4\\@test@iana.org").isEmpty());
        assertTrue(validateIdnEmail("\"\u03b4\\@test\"@iana.org").isEmpty());
    }

    @Test
    void quotedPairCannotConsumeTheClosingQuote() {
        assertFalse(validateIdnEmail("\"test\\\"@iana.org").isEmpty());
        assertTrue(validateIdnEmail("\"test\\\"\"@iana.org").isEmpty());
        assertTrue(validateIdnEmail("\"test\\\\\"@iana.org").isEmpty());
    }

    @ParameterizedTest
    @ValueSource(strings = { "\"a\tb\"@iana.org", "\"a\u0000b\"@iana.org", "\"a\u007fb\"@iana.org",
            "\"a\\\u0007b\"@iana.org", "\"a\\\u007fb\"@iana.org" })
    void rejectsQuotedAsciiControls(String email) {
        assertFalse(validateIdnEmail(email).isEmpty(), email);
    }

    @Test
    void acceptsPrintableQuotedPairBoundaries() {
        assertTrue(validateIdnEmail("\"a\\ \\~b\"@iana.org").isEmpty());
    }

    @Test
    void nonAsciiTextMayBeQuotedButNotEscaped() {
        assertFalse(validateIdnEmail("\"\\\u00e9\"@example.com").isEmpty());
        assertTrue(validateIdnEmail("\"\u00e9\"@example.com").isEmpty());
    }

    @Test
    void acceptsNextLineButRejectsNonAsciiWhitespaceAndLineBreaks() {
        assertTrue(validateIdnEmail("\u0085@example.com").isEmpty());
        for (String separator : new String[] { "\r", "\n", "\u2028", "\u2029" }) {
            assertFalse(validateIdnEmail("a" + separator + "b@example.com").isEmpty());
        }
    }

    @Test
    void localPartLimitCountsUtf8Octets() {
        assertLocalPartBoundary("a", 64);
        assertLocalPartBoundary("\u03b4", 32);
        assertLocalPartBoundary("\ud835\udd4f", 16);
    }

    private void assertLocalPartBoundary(String letter, int count) {
        String local = String.join("", Collections.nCopies(count, letter));
        assertTrue(validateIdnEmail(local + "@example.com").isEmpty());
        assertFalse(validateIdnEmail(local + "a@example.com").isEmpty());
    }

    @ParameterizedTest
    @ValueSource(strings = { ".", "\u3002", "\uff0e", "\uff61" })
    void domainSeparatorsCannotEndAnAddress(String dot) {
        assertTrue(validateIdnEmail("user@example" + dot + "com").isEmpty());
        assertFalse(validateIdnEmail("user@example.com" + dot).isEmpty());
    }

    @ParameterizedTest
    @ValueSource(strings = { "a\u2024\u0300b.com", "a\ufe52\u0300b.com", "xn--X.com", "xn--a-uca99o.com",
            "a.XN--X.com", "xn--.com" })
    void rejectsDotLookalikesAndInvalidALabels(String domain) {
        assertFalse(validateIdnEmail("user@" + domain).isEmpty(), domain);
    }

    @Test
    void adlamDomainAndItsALabelAgreeWithJdkUnicodeSupport() {
        String adlam = new String(new int[] { 0x1e922, 0x1e923 }, 0, 2);
        boolean supported = Character.isDefined(0x1e922);
        assertEquals(supported, validateIdnEmail("user@" + adlam + ".com").isEmpty());
        assertEquals(supported, validateIdnEmail("user@xn--9d6hc.com").isEmpty());
    }

    @ParameterizedTest
    @ValueSource(strings = { "\u13e3\u13b3\u13a9.com", "xn--f9dt7l.com", "A\u13e3\u13b3\u13a9B.COM" })
    void acceptsCherokeeCapitalsAndTheirALabel(String domain) {
        assertTrue(validateIdnEmail("user@" + domain).isEmpty(), domain);
    }

    @ParameterizedTest
    @ValueSource(strings = { "\uff45xample.com", "\u2603.com", "\uabb3\uab83\uab79.com", "xn--tz9ata7l.com" })
    void rejectsDisallowedInternationalizedLabels(String domain) {
        assertFalse(validateIdnEmail("user@" + domain).isEmpty(), domain);
    }

    @Test
    void internationalizedDomainsRetainTheEmailDomainPolicy() {
        assertTrue(validateIdnEmail("user@CAFE\u0301.COM").isEmpty());
        assertTrue(validateIdnEmail("user@XN--CAF-DMA.COM").isEmpty());
        assertFalse(validateIdnEmail("user@caf\u00e9.invalid").isEmpty());
        assertTrue(validateIdnEmail("user@ab--cd.com").isEmpty());
        assertTrue(validateIdnEmail("user@127.0.0.1").isEmpty());
        assertTrue(validateIdnEmail("user@[IPv6:::1]").isEmpty());
    }

    @Test
    void acceptsLongDecomposedDomainsThatFitAfterNormalization() {
        String label = String.join("", Collections.nCopies(48, "\u1100\u1161\u11a8"));
        String domain = String.join(".", Collections.nCopies(4, label)) + ".com";
        assertTrue(validateIdnEmail("user@" + domain).isEmpty());
    }

    @Test
    void rejectsOverlongDomainsBeforeCallingTheValidator() {
        IdnEmailFormat format = new IdnEmailFormat(new EmailValidator(true, true) {
            @Override
            protected boolean isValidDomain(String domain) {
                throw new AssertionError("Oversized domain reached the validator");
            }
        });
        String labels = String.join("", Collections.nCopies(2100, "a."));
        assertFalse(format.matches(null, "user@" + labels + "com"));
        String marks = String.join("", Collections.nCopies(1000, "\u0315\u0300"));
        String address = "user@a." + marks + ".com";
        assertFalse(new IdnEmailFormat().matches(null, address));
        assertFalse(format.matches(null, address));
    }

    @Test
    void overlongInternationalizedLabelReturnsFalseWithStockAndCustomValidators() {
        String label = String.join("", Collections.nCopies(2000, "\u00e9"));
        String address = "user@" + label + ".com";
        assertFalse(new IdnEmailFormat().matches(null, address));
        assertFalse(new IdnEmailFormat(EmailValidator.getInstance(true, true)).matches(null, address));
        EmailValidator permissive = new EmailValidator(true, true) {
            @Override
            protected boolean isValidDomain(String domain) {
                return true;
            }
        };
        IdnEmailFormat custom = new IdnEmailFormat(permissive);
        assertFalse(custom.matches(null, address));

        // U+FDFA expands to 18 characters during JDK name preparation.
        String expanding = "user@" + String.join("", Collections.nCopies(128, "\ufdfa")) + ".com";
        assertFalse(new IdnEmailFormat(EmailValidator.getInstance(true, true)).matches(null, expanding));
        assertDoesNotThrow(() -> custom.matches(null, expanding));
    }
}
