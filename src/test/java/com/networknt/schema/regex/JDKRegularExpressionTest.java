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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * Tests for JDKRegularExpression.
 */
class JDKRegularExpressionTest {
    @Test
    void namedCapturingGroup() {
        RegularExpression regex = new JDKRegularExpression("((?<OrgOID>[^,. ]+)\\s*\\.\\s*(?<AOID>[^,. ]+))(?:\\s*,\\s*)?");
        assertTrue(regex.matches("FFFF.12645,AAAA.6456"));
    }

    @Test
    void invalidNamedCapturingGroup() {
        assertThrows(RuntimeException.class, () -> new JDKRegularExpression("(?<name>)(?<name>)"));
    }

    @Test
    void namedBackreference() {
        RegularExpression regex = new JDKRegularExpression("title=(?<quote>[\"'])(.*?)\\k<quote>");
        assertTrue(regex.matches("title=\"Named capturing groups\\' advantages\""));
    }

    @Test
    void anchorShouldNotMatchMultilineInput() {
        RegularExpression regex = new JDKRegularExpression("^[a-z]{1,10}$");
        assertFalse(regex.matches("abc\n"));
    }

    @Test
    void anchorStartShouldNotMatchMultilineInput() {
        RegularExpression regex = new JDKRegularExpression("^[a-z]{1,10}$");
        assertFalse(regex.matches("\nabc"));
    }

    @Test
    void dollarInCharacterClassShouldNotBeInterpretedAsAnchor() {
        RegularExpression regex = new JDKRegularExpression("^[a$]{1,10}$");
        assertTrue(regex.matches("a$a$a$a$aa"));
    }

    @Test
    void escapedDollarShouldNotBeInterpretedAsAnchor() {
        RegularExpression regex = new JDKRegularExpression("\\$");
        assertTrue(regex.matches("$"));
    }

    @Test
    void escapedDollarInCharacterClassShouldNotBeInterpretedAsAnchor() {
        RegularExpression regex = new JDKRegularExpression("[\\$]");
        assertTrue(regex.matches("$"));
    }

    @Test
    void dollarInLiteralQuotingSectionShouldNotBeInterpretedAsAnchor() {
        RegularExpression regex = new JDKRegularExpression("\\Q$\\E");
        assertTrue(regex.matches("asd$$a"));
    }

    /**
     * This test is because the JDK regex matches function implicitly adds anchors
     * which isn't expected.
     */
    @Test
    void noImplicitAnchors() {
        RegularExpression regex = new JDKRegularExpression("[a-z]{1,10}");
        assertTrue(regex.matches("1abc1"));
    }

    enum CharacterClassInput {
        LETTER("\\p{Letter}", "hello", true),
        NUMBER("\\p{Number}", "1", true),
        NONSPACING_MARK("^\\p{Nonspacing_Mark}$", "\u0301", true),
        NONSPACING_MARK_REJECTS_LETTER("^\\p{Nonspacing_Mark}$", "a", false),
        SPACING_MARK("^\\p{Spacing_Mark}$", "\u0903", true),
        SPACING_MARK_REJECTS_NONSPACING_MARK("^\\p{Spacing_Mark}$", "\u0301", false),
        DECIMAL_NUMBER("^\\p{Decimal_Number}+$", "123", true),
        DECIMAL_NUMBER_REJECTS_LETTER_NUMBER("^\\p{Decimal_Number}$", "\u2160", false),
        DEPRECATED_NON_SPACING_MARK("^\\p{Non_Spacing_Mark}$", "\u0301", true),
        DEPRECATED_NON_SPACING_MARK_REJECTS_LETTER("^\\p{Non_Spacing_Mark}$", "a", false),
        DEPRECATED_SPACING_COMBINING_MARK("^\\p{Spacing_Combining_Mark}$", "\u0903", true),
        DEPRECATED_SPACING_COMBINING_MARK_REJECTS_NONSPACING_MARK("^\\p{Spacing_Combining_Mark}$", "\u0301", false),
        DEPRECATED_DECIMAL_DIGIT_NUMBER("^\\p{Decimal_Digit_Number}+$", "123", true),
        DEPRECATED_DECIMAL_DIGIT_NUMBER_REJECTS_LETTER_NUMBER("^\\p{Decimal_Digit_Number}$", "\u2160", false),
        COMBINING_MARK("^\\p{Combining_Mark}$", "\u0301", true),
        COMBINING_MARK_REJECTS_LETTER("^\\p{Combining_Mark}$", "a", false),
        PUNCT("^\\p{punct}+$", "!?", true),
        PUNCT_REJECTS_SYMBOL("^\\p{punct}$", "+", false),
        CNTRL("^\\p{cntrl}$", "\u0007", true),
        CNTRL_REJECTS_FORMAT("^\\p{cntrl}$", "\u200B", false),
        GENERAL_CATEGORY_SHORT_NAME("^\\p{gc=Letter}+$", "abc", true),
        GENERAL_CATEGORY_SHORT_NAME_REJECTS_DIGIT("^\\p{gc=Letter}+$", "a1", false),
        GENERAL_CATEGORY_LONG_NAME("^\\p{General_Category=Decimal_Number}+$", "123", true),
        GENERAL_CATEGORY_LONG_NAME_REJECTS_LETTER("^\\p{General_Category=Decimal_Number}+$", "12a", false),
        ALPHABETIC("^\\p{Alphabetic}+$", "\u00E9a", true),
        ALPHABETIC_REJECTS_DIGIT("^\\p{Alphabetic}+$", "a1", false),
        ALPHA_IS_NOT_ASCII_ONLY("^\\p{Alpha}+$", "\u00E9a", true),
        ALPHA_IN_CHARACTER_CLASS("^[\\p{Alpha}]$", "\u00E9", true),
        ALPHA_IN_CHARACTER_CLASS_REJECTS_DIGIT("^[\\p{Alpha}]$", "1", false),
        NOT_ALPHA("^\\P{Alpha}$", "1", true),
        NOT_ALPHA_REJECTS_LETTER("^\\P{Alpha}$", "\u00E9", false),
        NOT_ALPHA_IN_CHARACTER_CLASS_REJECTS_LETTER("^[\\P{Alpha}]$", "\u00E9", false),
        NOT_GENERAL_CATEGORY_IN_CHARACTER_CLASS("^[\\P{gc=Letter}]$", "1", true),
        NOT_GENERAL_CATEGORY_IN_CHARACTER_CLASS_REJECTS_LETTER("^[\\P{gc=Letter}]$", "a", false),
        LOWERCASE("^\\p{Lowercase}+$", "a\u00E9\u00AA", true),
        LOWERCASE_REJECTS_UPPERCASE("^\\p{Lowercase}+$", "\u00C9", false),
        LOWER_IS_NOT_ASCII_ONLY("^\\p{Lower}+$", "a\u00E9", true),
        LOWER_IN_CHARACTER_CLASS("^[\\p{Lower}]$", "\u00E9", true),
        NOT_LOWER_REJECTS_LOWERCASE("^\\P{Lower}+$", "\u00E9", false),
        UPPERCASE("^\\p{Uppercase}+$", "A\u00C9\u2160", true),
        UPPERCASE_REJECTS_LOWERCASE("^\\p{Uppercase}+$", "\u00E9", false),
        UPPER_IS_NOT_ASCII_ONLY("^\\p{Upper}+$", "A\u00C9", true),
        UPPER_IN_CHARACTER_CLASS("^[\\p{Upper}]$", "\u00C9", true),
        NOT_UPPER_REJECTS_UPPERCASE("^\\P{Upper}+$", "\u00C9", false),
        IDEOGRAPHIC("^\\p{Ideographic}+$", "\u6F22\u3007", true),
        IDEOGRAPHIC_REJECTS_KANA("^\\p{Ideographic}+$", "\u3042", false),
        IDEO("^\\p{Ideo}+$", "\u6F22", true),
        JOIN_CONTROL("^\\p{Join_Control}+$", "\u200C\u200D", true),
        JOIN_CONTROL_REJECTS_ZERO_WIDTH_SPACE("^\\p{Join_Control}$", "\u200B", false),
        JOIN_C("^\\p{Join_C}$", "\u200D", true),
        NONCHARACTER_CODE_POINT("^\\p{Noncharacter_Code_Point}+$", "\uFDD0\uFFFE", true),
        NONCHARACTER_CODE_POINT_REJECTS_UNASSIGNED("^\\p{Noncharacter_Code_Point}$", "\u0378", false),
        NCHAR("^\\p{NChar}$", "\uFFFF", true),
        ASCII_HEX_DIGIT("^\\p{ASCII_Hex_Digit}+$", "09afAF", true),
        ASCII_HEX_DIGIT_REJECTS_FULLWIDTH("^\\p{ASCII_Hex_Digit}$", "\uFF21", false),
        ASCII_HEX_DIGIT_REJECTS_G("^\\p{ASCII_Hex_Digit}$", "g", false),
        AHEX("^\\p{AHex}+$", "beef", true),
        HEX_DIGIT("^\\p{Hex_Digit}+$", "09AFaf\uFF10\uFF19\uFF21\uFF26\uFF41\uFF46", true),
        HEX_ALIAS("^\\p{Hex}$", "\uFF21", true),
        HEX_REJECTS_OTHER_DIGITS("^\\p{Hex_Digit}$", "\u0661", false),
        HEX_REJECTS_FULLWIDTH_G("^\\p{Hex}$", "\uFF27", false),
        NEGATED_HEX("^\\P{Hex}+$", "G\u0661", true),
        HEX_IN_CLASS("^[x\\p{Hex}]+$", "x\uFF10", true),
        NEGATED_HEX_IN_CLASS("^[\\P{Hex_Digit}]$", "A", false),
        HEX_IN_NEGATED_CLASS("^[^\\p{Hex_Digit}]$", "\uFF46", false),
        NEGATED_HEX_IN_NEGATED_CLASS("^[^\\P{Hex}]$", "\uFF26", true),
        WHITE_SPACE("^\\p{White_Space}+$", " \u00A0\u2003", true),
        WHITE_SPACE_REJECTS_LETTER("^\\p{White_Space}+$", " a", false),
        SPACE("^\\p{space}+$", "\u00A0", true),
        WSPACE("^\\p{WSpace}+$", "\u00A0", true),
        ASSIGNED("^\\p{Assigned}$", "a", true),
        ASSIGNED_REJECTS_UNASSIGNED("^\\p{Assigned}$", "\u0378", false),
        ANY("^\\p{Any}+$", "a\n\u0378", true),
        ANY_REJECTS_EMPTY("^\\p{Any}+$", "", false),
        LOWERCASE_LETTER("\\p{Lowercase_Letter}", "A", false),
        NOT_LETTER("^\\P{Letter}+$", "123", true),
        NOT_LETTER_REJECTS_LETTER("^\\P{Letter}+$", "a", false),
        LETTER_IN_CHARACTER_CLASS("^[\\p{Letter}\\d]+$", "abc1", true),
        LETTER_IN_CHARACTER_CLASS_REJECTS_OTHER("^[\\p{Letter}\\d]+$", "abc-", false),
        CASED_LETTER("^\\p{Cased_Letter}+$", "aA", true),
        CASED_LETTER_REJECTS_MODIFIER_LETTER("^\\p{Cased_Letter}+$", "\u02B0", false),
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
        RegularExpression regex = new JDKRegularExpression(input.regex);
        if(input.result) {
            assertTrue(regex.matches(input.input));
        } else {
            assertFalse(regex.matches(input.input));
        }
    }

    @ParameterizedTest
    @CsvSource({
            "Hex, p, true", "Hex, P, false",
            "Hex_Digit, p, true", "Hex_Digit, P, false"
    })
    void hexPropertyWithSurroundingCharacters(String name, String kind, boolean positive) {
        String property = "\\" + kind + "{" + name + "}";
        RegularExpression alone = new JDKRegularExpression("^" + property + "$");
        RegularExpression union = new JDKRegularExpression("^[x" + property + "y]$");
        RegularExpression negated = new JDKRegularExpression("^[^x" + property + "y]$");
        for (String value : new String[] { "0", "F", "a", "\uFF10", "\uFF21", "\uFF46",
                "x", "y", "z", "\u0661", "\uD83D\uDE00" }) {
            boolean hex = "0Fa\uFF10\uFF21\uFF46".contains(value);
            boolean matches = hex == positive;
            boolean inUnion = matches || "x".equals(value) || "y".equals(value);
            assertEquals(matches, alone.matches(value), value);
            assertEquals(inUnion, union.matches(value), value);
            assertEquals(!inUnion, negated.matches(value), value);
        }
    }

    @ParameterizedTest
    @ValueSource(strings = { "\\0", "\\x2", "\\u002" })
    void hexPropertyCannotSupplyDigitsToAPrecedingEscape(String escape) {
        assertThrows(PatternSyntaxException.class, () -> new JDKRegularExpression("[" + escape + "\\p{Hex}]"));
        assertThrows(PatternSyntaxException.class, () -> new JDKRegularExpression("[" + escape + "\\p{Hex_Digit}]"));
    }

    @Test
    void hexPropertyCannotEndARange() {
        assertThrows(PatternSyntaxException.class, () -> new JDKRegularExpression("[x-\\p{Hex}]"));
        assertThrows(PatternSyntaxException.class, () -> new JDKRegularExpression("[^a-\\P{Hex_Digit}]"));
    }

    @Test
    void literalHyphenBeforeHexPropertyIsValid() {
        assertTrue(new JDKRegularExpression("[-\\p{Hex}]").matches("-"));
        assertTrue(new JDKRegularExpression("[^-\\p{Hex}]").matches("G"));
        assertTrue(new JDKRegularExpression("[a-z-\\p{Hex_Digit}]").matches("\uFF21"));
        assertTrue(new JDKRegularExpression("[x\\-\\P{Hex}]").matches("-"));
        assertTrue(new JDKRegularExpression("x-\\p{Hex}").matches("x-F"));
    }

    @ParameterizedTest
    @CsvSource({
            "Emoji, Emoji, 1F600",
            "Emoji_Presentation, EPres, 1F600",
            "Emoji_Modifier, EMod, 1F3FB",
            "Emoji_Modifier_Base, EBase, 1F44D",
            "Emoji_Component, EComp, 200D",
            "Extended_Pictographic, ExtPict, 1F600"
    })
    void emojiFollowsJdkSupport(String property, String alias, String codePoint) {
        try {
            Pattern.compile("\\p{Is" + property + "}");
        } catch (PatternSyntaxException unsupported) {
            assertThrows(PatternSyntaxException.class, () -> new JDKRegularExpression("\\p{" + property + "}"));
            assertThrows(PatternSyntaxException.class, () -> new JDKRegularExpression("\\p{" + alias + "}"));
            return;
        }
        String sample = new String(Character.toChars(Integer.parseInt(codePoint, 16)));
        for (String name : new String[] { property, alias }) {
            RegularExpression emoji = new JDKRegularExpression("^\\p{" + name + "}$");
            assertTrue(emoji.matches(sample));
            assertFalse(emoji.matches("A"));
            assertFalse(new JDKRegularExpression("^[\\P{" + name + "}]$").matches(sample));
        }
    }

    @Test
    void anyIsNotAGeneralCategory() {
        assertThrows(PatternSyntaxException.class, () -> new JDKRegularExpression("^\\p{gc=Any}$"));
    }

    @Test
    void alphaAsGeneralCategoryStillCompiles() {
        RegularExpression regex = new JDKRegularExpression("^\\p{gc=Alpha}$");
        assertTrue(regex.matches("a"));
        assertFalse(regex.matches("1"));
    }
}
