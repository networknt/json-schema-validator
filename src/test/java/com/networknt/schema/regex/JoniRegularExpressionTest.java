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
package com.networknt.schema.regex;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.joni.exception.SyntaxException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * Tests for JoniRegularExpression.
 */
class JoniRegularExpressionTest {

    enum InvalidEscapeInput {
        A("\\a"),
        HELLOA("hello\\a"),
        C("\\c"),
        E("\\e"),
        G("\\g"),
        H("\\h"),
        I("\\i"),
        J("\\j"),
        K("\\k"),
        L("\\l"),
        M("\\m"),
        O("\\o"),
        Q("\\q"),
        U("\\u"),
        X("\\x"),
        X1("\\x1"),
        XGG("\\xgg"),
        X1G("\\x1g"),
        Y("\\y"),
        Z("\\z"),
        _1("\\1"),
        _2("\\2"),
        _3("\\3"),
        _4("\\4"),
        _5("\\5"),
        _6("\\6"),
        _7("\\7"),
        _8("\\8"),
        _9("\\9");

        String value;

        InvalidEscapeInput(String value) {
            this.value = value;
        }
    }

    @ParameterizedTest
    @EnumSource(InvalidEscapeInput.class)
    void invalidEscape(InvalidEscapeInput input) {
        SyntaxException e = assertThrows(SyntaxException.class, () -> new JoniRegularExpression(input.value));
        assertEquals("Invalid escape", e.getMessage());
    }

    enum ValidEscapeInput {
        B("\\b"),
        D("\\d"),
        CAP_D("\\D"),
        W("\\w"),
        CAP_W("\\W"),
        S("\\s"),
        CAP_S("\\S"),
        T("\\t"),
        U1234("\\u1234"),
        R("\\r"),
        N("\\n"),
        V("\\v"),
        F("\\f"),
        X12("\\x12"),
        X1F("\\x1f"),
        X1234("\\x1234"),
        P("\\p{Letter}cole"), // unicode property
        CAP_P("\\P{Letter}cole"), // unicode property
        _0("\\0"),
        CA("\\cA"), // control
        CB("\\cB"), // control
        CC("\\cC"), // control
        CG("\\cG"); // control

        String value;

        ValidEscapeInput(String value) {
            this.value = value;
        }
    }

    @ParameterizedTest
    @EnumSource(ValidEscapeInput.class)
    void validEscape(ValidEscapeInput input) {
        assertDoesNotThrow(() -> new JoniRegularExpression(input.value));
    }

    @Test
    void invalidPropertyName() {
        assertThrows(SyntaxException.class, () -> new JoniRegularExpression("\\p"));
        assertThrows(SyntaxException.class, () -> new JoniRegularExpression("\\P"));
        assertThrows(SyntaxException.class, () -> new JoniRegularExpression("\\pa"));
        assertThrows(SyntaxException.class, () -> new JoniRegularExpression("\\Pa"));
    }

    /**
     * Named capturing group: (?<name>...).
     * 
     * @see org.joni.constants.SyntaxProperties#OP2_QMARK_LT_NAMED_GROUP
     * @see <a href=
     *      "https://developer.mozilla.org/en-US/docs/Web/JavaScript/Reference/Regular_expressions/Named_capturing_group">Named
     *      capturing group</a>
     */
    @Test
    void namedCapturingGroup() {
        RegularExpression regex = new JoniRegularExpression("((?<OrgOID>[^,. ]+)\\s*\\.\\s*(?<AOID>[^,. ]+))(?:\\s*,\\s*)?");
        assertTrue(regex.matches("FFFF.12645,AAAA.6456"));
    }

    @Test
    void invalidNamedCapturingGroup() {
        assertThrows(RuntimeException.class, () -> new JoniRegularExpression("(?<name>)(?<name>)"));
    }

    /**
     * Named capturing group: (?<name>...).
     * 
     * @see org.joni.constants.SyntaxProperties#OP2_ESC_K_NAMED_BACKREF
     * @see <a href=
     *      "https://developer.mozilla.org/en-US/docs/Web/JavaScript/Reference/Regular_expressions/Named_backreference">Named
     *      backreference</a>
     */
    @Test
    void namedBackreference() {
        RegularExpression regex = new JoniRegularExpression("title=(?<quote>[\"'])(.*?)\\k<quote>");
        assertTrue(regex.matches("title=\"Named capturing groups\\' advantages\""));
    }

    @Test
    void anchorShouldNotMatchMultilineInput() {
        RegularExpression regex = new JoniRegularExpression("^[a-z]{1,10}$");
        assertFalse(regex.matches("abc\n"));
    }

    @Test
    void anchorStartShouldNotMatchMultilineInput() {
        RegularExpression regex = new JoniRegularExpression("^[a-z]{1,10}$");
        assertFalse(regex.matches("\nabc"));
    }

    @Test
    void dollarInCharacterClassShouldNotBeInterpretedAsAnchor() {
        RegularExpression regex = new JoniRegularExpression("^[a$]{1,10}$");
        assertTrue(regex.matches("a$a$a$a$aa"));
    }

    @Test
    void escapedDollarShouldNotBeInterpretedAsAnchor() {
        RegularExpression regex = new JoniRegularExpression("\\$");
        assertTrue(regex.matches("$"));
    }

    @Test
    void escapedDollarInCharacterClassShouldNotBeInterpretedAsAnchor() {
        RegularExpression regex = new JoniRegularExpression("[\\$]");
        assertTrue(regex.matches("$"));
    }
    
    /**
     * This test is because the JDK regex matches function implicitly adds anchors
     * which isn't expected.
     */
    @Test
    void noImplicitAnchors() {
        RegularExpression regex = new JoniRegularExpression("[a-z]{1,10}");
        assertTrue(regex.matches("1abc1"));
    }

    @Test
    void digitCharacterClassShouldNotMatchUnicodeDigit() {
        RegularExpression regex = new JoniRegularExpression("\\d");
        assertFalse(regex.matches("߀"));
    }

    @Test
    void wordCharacterClassShouldNotMatchUnicodeDigit() {
        RegularExpression regex = new JoniRegularExpression("\\w");
        assertFalse(regex.matches("߀"));
    }

    @Test
    void unicodeNumberCharacterClassShouldMatchUnicodeDigit() {
        RegularExpression regex = new JoniRegularExpression("\\p{N}");
        assertTrue(regex.matches("߀"));
    }

    @Test
    void unicodeNumberDigitCharacterClassShouldMatchUnicodeDigit() {
        RegularExpression regex = new JoniRegularExpression("\\p{digit}");
        assertTrue(regex.matches("߀"));
    }

    @Test
    void unicodeNdCharacterClassShouldMatchUnicodeDigit() {
        RegularExpression regex = new JoniRegularExpression("\\p{Nd}");
        assertTrue(regex.matches("߀"));
    }

    @Test
    void digitCharacterClassShouldMatchAsciiDigit() {
        RegularExpression regex = new JoniRegularExpression("\\d");
        assertTrue(regex.matches("0"));
    }

    @Test
    void digitCharacterClassShouldMatchAsciiDigitInCharacterSet() {
        RegularExpression regex = new JoniRegularExpression("[\\d]");
        assertTrue(regex.matches("0"));
    }

    @Test
    void whitespaceClassShouldMatchWhitespace() {
        RegularExpression regex = new JoniRegularExpression("\\s");
        assertTrue(regex.matches(" "));
    }

    @Test
    void whitespaceClassShouldMatchLatin1NonBreakingSpace() {
        RegularExpression regex = new JoniRegularExpression("\\s");
        assertTrue(regex.matches("\u00a0"));
    }

    @Test
    void whitespaceClassShouldMatchWhitespaceInCharacterSet() {
        RegularExpression regex = new JoniRegularExpression("[\\s]");
        assertTrue(regex.matches(" "));
    }

    @Test
    void whitespaceClassShouldMatchLatin1NonBreakingSpaceInCharacterSet() {
        RegularExpression regex = new JoniRegularExpression("[\\s]");
        assertTrue(regex.matches("\u00a0"));
    }

    @Test
    void nonWhitespaceClassShouldNotMatchWhitespaceInCharacterSet() {
        RegularExpression regex = new JoniRegularExpression("[\\S]");
        assertFalse(regex.matches(" "));
    }

    @Test
    void nonWhitespaceClassShouldNotMatchLatin1NonBreakingSpaceInCharacterSet() {
        RegularExpression regex = new JoniRegularExpression("[\\S]");
        assertFalse(regex.matches("\u00a0"));
    }

    /**
     * In ECMA-262 the dot does not match a LineTerminator: line feed, carriage
     * return, line separator and paragraph separator.
     */
    @ParameterizedTest
    @ValueSource(strings = { "\n", "\r", "\u2028", "\u2029" })
    void dotShouldNotMatchLineTerminator(String lineTerminator) {
        assertFalse(new JoniRegularExpression("^.$").matches(lineTerminator));
        assertFalse(new JoniRegularExpression("^a.*b$").matches("a" + lineTerminator + "b"));
        assertFalse(new JoniRegularExpression("^.*b").matches("a" + lineTerminator + "b"));
        assertFalse(new JoniRegularExpression("a.+?b").matches("a" + lineTerminator + "b"));
    }

    @ParameterizedTest
    @ValueSource(strings = { "\n", "\r", "\u2028", "\u2029" })
    void matchMayStartAfterLineTerminator(String lineTerminator) {
        assertTrue(new JoniRegularExpression(".*b").matches("a" + lineTerminator + "b"));
        assertTrue(new JoniRegularExpression(".b$").matches(lineTerminator + "ab"));
    }

    /**
     * The next line control U+0085 is not a LineTerminator. U+2027 and U+202A are
     * the code points next to the line and paragraph separators.
     */
    @ParameterizedTest
    @ValueSource(strings = { "a", "\t", "\u0085", "\u2027", "\u202a", "\ud83d\ude00" })
    void dotShouldMatchOtherCharacters(String value) {
        assertTrue(new JoniRegularExpression("^.$").matches(value));
    }

    @ParameterizedTest
    @ValueSource(strings = { "\n", "\r", "\u2028", "\u2029" })
    void lineTerminatorShouldMatchOtherThanDot(String lineTerminator) {
        assertTrue(new JoniRegularExpression("^[^a]$").matches(lineTerminator));
        assertTrue(new JoniRegularExpression("^\\s$").matches(lineTerminator));
        assertTrue(new JoniRegularExpression("^a[\\s\\S]b$").matches("a" + lineTerminator + "b"));
    }

    /**
     * In ECMA-262 the $ in a group with the multiline flag also matches before a
     * LineTerminator. Carriage return followed by line feed are two of them.
     */
    @ParameterizedTest
    @ValueSource(strings = { "\n", "\r", "\u2028", "\u2029", "\r\n" })
    void dollarShouldMatchBeforeLineTerminatorInMultilineGroup(String lineTerminator) {
        String value = "a" + lineTerminator + "b";
        assertTrue(new JoniRegularExpression("(?m:^a.*$)").matches(value));
        assertTrue(new JoniRegularExpression("(?m:^a$)").matches(value));
        assertTrue(new JoniRegularExpression("(?m:^b$)").matches(value));
        assertTrue(new JoniRegularExpression("(?im-s:^A$)").matches(value));
        assertTrue(new JoniRegularExpression("(?m:(?:^a$))").matches(value));
        assertTrue(new JoniRegularExpression("(?m:^$)").matches(lineTerminator));
        assertFalse(new JoniRegularExpression("(?m:^a.+$)").matches(value));
        assertFalse(new JoniRegularExpression("(?m:^$)").matches(value.replace("\r\n", "\n")));
    }

    @ParameterizedTest
    @ValueSource(strings = { "\n", "\r", "\u2028", "\u2029", "\r\n" })
    void dollarShouldNotMatchBeforeLineTerminatorOutsideMultilineGroup(String lineTerminator) {
        String value = "a" + lineTerminator + "b";
        assertFalse(new JoniRegularExpression("^a.*$").matches(value));
        assertFalse(new JoniRegularExpression("^a$").matches(value));
        assertFalse(new JoniRegularExpression("(?i:^a$)").matches(value));
        assertFalse(new JoniRegularExpression("(?-m:^a$)").matches(value));
        assertFalse(new JoniRegularExpression("(?m:^a)$").matches(value));
        assertFalse(new JoniRegularExpression("(?m:(?-m:^a$))").matches(value));
        assertTrue(new JoniRegularExpression("(?m:^a$(?-m:\\s+b$))").matches(value));
        assertFalse(new JoniRegularExpression("(?m:^a$(?-m:\\s+b$))").matches(value + lineTerminator + "c"));
        assertTrue(new JoniRegularExpression("(?-m:(?m:^a$)\\s+b$)").matches(value));
        assertFalse(new JoniRegularExpression("(?-m:(?m:^a$)\\s+b$)").matches(value + lineTerminator + "c"));
    }

    @ParameterizedTest
    @ValueSource(strings = { "\n", "\r", "\u2028", "\u2029" })
    void dotShouldMatchLineTerminatorInDotAllGroup(String lineTerminator) {
        assertTrue(new JoniRegularExpression("^(?s:.)$").matches(lineTerminator));
        assertTrue(new JoniRegularExpression("^(?s:a.b)$").matches("a" + lineTerminator + "b"));
        assertFalse(new JoniRegularExpression("^(?s:a).b$").matches("a" + lineTerminator + "b"));
    }

    @ParameterizedTest
    @ValueSource(strings = { "\n", "\r", "\u2028", "\u2029", "\r\n" })
    void caretShouldMatchAfterFinalLineTerminatorInMultilineGroup(String lineTerminator) {
        String value = "a" + lineTerminator;
        assertTrue(new JoniRegularExpression("(?m:^.*)$").matches(value));
        assertTrue(new JoniRegularExpression("(?m:^$)").matches(value));
        assertTrue(new JoniRegularExpression("(?m:^)$").matches(value));
        assertTrue(new JoniRegularExpression("(?im-s:^)$").matches(value));
        assertTrue(new JoniRegularExpression("(?m:(?:^))$").matches(value));
        assertTrue(new JoniRegularExpression("(?-m:(?m:^)$)").matches(value));
        assertFalse(new JoniRegularExpression("(?m:^.+)$").matches(value));
        assertFalse(new JoniRegularExpression("(?m:^)$").matches(value + "b"));
    }

    @ParameterizedTest
    @ValueSource(strings = { "\n", "\r", "\u2028", "\u2029", "\r\n" })
    void caretShouldNotMatchAfterLineTerminatorOutsideMultilineGroup(String lineTerminator) {
        String value = "a" + lineTerminator;
        assertFalse(new JoniRegularExpression("^.*$").matches(value));
        assertFalse(new JoniRegularExpression("^$").matches(value));
        assertFalse(new JoniRegularExpression("(?i:^)$").matches(value));
        assertFalse(new JoniRegularExpression("(?-m:^)$").matches(value));
        assertFalse(new JoniRegularExpression("(?m:(?-m:^)$)").matches(value));
        assertFalse(new JoniRegularExpression("(?m:(?-m:^.*))$").matches(value));
        assertFalse(new JoniRegularExpression("^b").matches(value + "b"));
        assertTrue(new JoniRegularExpression("(?m:^b)").matches(value + "b"));
    }

    @Test
    void caretInMultilineGroupShouldOnlyBeAnAnchor() {
        assertTrue(new JoniRegularExpression("(?m:\\^$)").matches("a^"));
        assertFalse(new JoniRegularExpression("(?m:\\^$)").matches("a\n"));
        assertTrue(new JoniRegularExpression("(?m:^[^a]$)").matches("a\nb"));
        assertFalse(new JoniRegularExpression("(?m:^[^a]$)").matches("a\n"));
        assertTrue(new JoniRegularExpression("(?m:^[a^]$)").matches("b\n^"));
        assertFalse(new JoniRegularExpression("(?m:^[a^]$)").matches("b\n"));
        assertTrue(new JoniRegularExpression("(?m:(?<=^a)b)").matches("c\nab"));
        assertFalse(new JoniRegularExpression("(?m:(?<=^a)b)").matches("cab"));
    }

    @ParameterizedTest
    @ValueSource(strings = { "\n", "\r", "\u2028", "\u2029", "\r\n" })
    void dotAfterAssertionShouldMatchAfterLineTerminator(String lineTerminator) {
        String value = "a" + lineTerminator + " b";
        assertTrue(new JoniRegularExpression("\\b.*b").matches(value));
        assertTrue(new JoniRegularExpression("(\\b).*b").matches(value));
        assertTrue(new JoniRegularExpression("\\b(.*)b").matches(value));
        assertTrue(new JoniRegularExpression("\\b.{0,}b").matches(value));
        assertFalse(new JoniRegularExpression("\\b.+b").matches(value));
        assertFalse(new JoniRegularExpression("a.*b").matches(value));
        assertFalse(new JoniRegularExpression("^.*b").matches(value));
    }

    @Test
    void dotAfterAssertionShouldMatchAtLaterPosition() {
        assertTrue(new JoniRegularExpression("\\B.*b").matches("ab"));
        assertFalse(new JoniRegularExpression("\\B.*b").matches("a b"));
        assertTrue(new JoniRegularExpression("(?m:$.*\\n)").matches("a\n"));
        assertFalse(new JoniRegularExpression("(?m:$.*\\n)").matches("ab"));
        assertTrue(new JoniRegularExpression("(?ms:^(?=a).*$)").matches("b\na"));
        assertFalse(new JoniRegularExpression("(?ms:^(?=a).*$)").matches("ba"));
        assertTrue(new JoniRegularExpression("(?ms:(?=a).*$)").matches("ba"));
        assertFalse(new JoniRegularExpression("(?ms:(?=a).*$)").matches("b"));
        assertTrue(new JoniRegularExpression("(?s:$.*)").matches("ab"));
        assertTrue(new JoniRegularExpression("(?s:\\b.(?-s:.))").matches("b\na"));
        assertFalse(new JoniRegularExpression("(?s:\\b.(?-s:.))").matches("b\n\na"));
    }

    @Test
    void dollarInMultilineGroupShouldOnlyBeAnAnchor() {
        assertTrue(new JoniRegularExpression("(?m:^[$]$)").matches("a\n$"));
        assertTrue(new JoniRegularExpression("(?m:^\\$$)").matches("$\na"));
        assertFalse(new JoniRegularExpression("(?m:^[$]$)").matches("a$\n"));
    }

    /**
     * Comment groups and inline flag groups that apply to the rest of the pattern
     * are not ECMA-262.
     */
    @ParameterizedTest
    @ValueSource(strings = { "(?#comment)a", "a(?#comment)", "(?i)abc", "(?ims)abc", "(?-i)abc", "(?i-m)abc",
            "a(b(?i)c)", "\\\\(?i)a", "[a](?i)b", "[\\]](?#c)" })
    void invalidGroup(String regex) {
        assertThrows(SyntaxException.class, () -> new JoniRegularExpression(regex));
    }

    @ParameterizedTest
    @ValueSource(strings = { "(?:abc)", "(?=a)a", "(?!a)b", "(?<=a)b", "(?<!a)b", "(?<name>x)", "(?i:abc)",
            "(?i-m:abc)", "(a)?#", "\\(?#", "\\(?i\\)", "[(?#)]", "[(?i)]", "[\\](?i)]" })
    void validGroup(String regex) {
        assertDoesNotThrow(() -> new JoniRegularExpression(regex));
    }

    @Test
    void groupSyntaxOutsideGroupShouldBeLiteral() {
        assertTrue(new JoniRegularExpression("^\\(?#$").matches("(#"));
        assertTrue(new JoniRegularExpression("^\\(?#$").matches("#"));
        assertTrue(new JoniRegularExpression("^[(?i)]$").matches("?"));
        assertTrue(new JoniRegularExpression("^(?i:abc)$").matches("ABC"));
    }

    enum CharacterClassInput {
        LETTER("\\p{Letter}", "hello", true),
        NUMBER("\\p{Number}", "1", true),
        LOWERCASE_LETTER("\\p{Lowercase_Letter}", "A", false),
        ;

        String regex;
        String input;
        boolean result;

        CharacterClassInput(String regex, String input, boolean result) {
            this.regex = regex;
            this.input = input;
            this.result = result;
        }
    }

    @ParameterizedTest
    @EnumSource(CharacterClassInput.class)
    void characterClass(CharacterClassInput input) {
        RegularExpression regex = new JoniRegularExpression(input.regex);
        if(input.result) {
            assertTrue(regex.matches(input.input));
        } else {
            assertFalse(regex.matches(input.input));
        }
    }
}
