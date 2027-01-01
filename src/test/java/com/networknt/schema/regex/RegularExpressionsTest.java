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

import java.util.HashMap;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

public class RegularExpressionsTest {
    enum DollarAnchorInput {
        ANCHOR("testing$", "testing\\z"),
        COMPLEX_ANCHOR("(hello$|world$|today$)", "(hello\\z|world\\z|today\\z)"),
        CHARACTER_CLASS("[a-Z$]", "[a-Z$]"),
        QUOTED_LITERAL_SECTION("\\Q$\\E", "\\Q$\\E"),
        ESCAPED("\\$", "\\$"),
        ;

        String regex;
        String result;

        DollarAnchorInput(String regex, String result) {
            this.regex = regex;
            this.result = result;
        }
    }

    @ParameterizedTest
    @EnumSource(DollarAnchorInput.class)
    void dollarAnchor(DollarAnchorInput input) {
        String result = RegularExpressions.replaceDollarAnchors(input.regex);
        assertEquals(input.result, result);
    }

    enum MultilineDollarAnchorInput {
        MULTILINE("(?m:a$)", "(?m:a$)"),
        AFTER_MULTILINE("(?m:a$)b$", "(?m:a$)b\\z"),
        BEFORE_MULTILINE("a$|(?m:b$)", "a\\z|(?m:b$)"),
        OTHER_FLAG("(?i:a$)", "(?i:a\\z)"),
        WITH_OTHER_FLAGS("(?im-s:a$)", "(?im-s:a$)"),
        MULTILINE_OFF("(?-m:a$)", "(?-m:a\\z)"),
        OTHER_FLAG_ON_MULTILINE_OFF("(?i-m:a$)", "(?i-m:a\\z)"),
        NESTED_OFF("(?m:a$(?-m:b$)c$)", "(?m:a$(?-m:b\\z)c$)"),
        NESTED_ON("(?-m:a$(?m:b$)c$)", "(?-m:a\\z(?m:b$)c\\z)"),
        NESTED_OTHER_FLAG("(?m:a$(?i:b$))", "(?m:a$(?i:b$))"),
        NESTED_GROUPS("(?m:(a$)(?:b$)(?=c$)(?<!d$)(?<name>e$))", "(?m:(a$)(?:b$)(?=c$)(?<!d$)(?<name>e$))"),
        GROUPS("(a$)(?:b$)(?=c$)(?<name>d$)", "(a\\z)(?:b\\z)(?=c\\z)(?<name>d\\z)"),
        PARENTHESIS_IN_CHARACTER_CLASS("(?m:[)]a$)b$", "(?m:[)]a$)b\\z"),
        ESCAPED_PARENTHESIS("(?m:\\)a$)b$", "(?m:\\)a$)b\\z"),
        GROUP_IN_CHARACTER_CLASS("[(?m:]a$", "[(?m:]a\\z"),
        ESCAPED_GROUP("\\(?m:a$", "\\(?m:a\\z"),
        CHARACTER_CLASS("(?m:[a-Z$])", "(?m:[a-Z$])"),
        ESCAPED("(?m:\\$)", "(?m:\\$)"),
        ;

        String regex;
        String result;

        MultilineDollarAnchorInput(String regex, String result) {
            this.regex = regex;
            this.result = result;
        }
    }

    @ParameterizedTest
    @EnumSource(MultilineDollarAnchorInput.class)
    void dollarAnchorKeptInMultilineGroups(MultilineDollarAnchorInput input) {
        String result = RegularExpressions.replaceAnchorsAndDots(input.regex, true);
        assertEquals(input.result, result);
    }

    @ParameterizedTest
    @EnumSource(DollarAnchorInput.class)
    void dollarAnchorOutsideMultilineGroups(DollarAnchorInput input) {
        String result = RegularExpressions.replaceAnchorsAndDots(input.regex, true);
        assertEquals(input.result, result);
    }

    private static final String LINE_START = "(?<![^\\r\\n\\u2028\\u2029])";

    enum MultilineCaretAnchorInput {
        MULTILINE("(?m:^a)", "(?m:" + LINE_START + "a)"),
        WITH_DOLLAR("(?m:^a)$", "(?m:" + LINE_START + "a)\\z"),
        NOT_MULTILINE("^a", "^a"),
        AFTER_MULTILINE("(?m:^a)^b", "(?m:" + LINE_START + "a)^b"),
        OTHER_FLAG("(?i:^a)", "(?i:^a)"),
        WITH_OTHER_FLAGS("(?im-s:^a)", "(?im-s:" + LINE_START + "a)"),
        MULTILINE_OFF("(?-m:^a)", "(?-m:^a)"),
        NESTED_OFF("(?m:^a(?-m:^b)^c)", "(?m:" + LINE_START + "a(?-m:^b)" + LINE_START + "c)"),
        NESTED_ON("(?-m:^a(?m:^b)^c)", "(?-m:^a(?m:" + LINE_START + "b)^c)"),
        NESTED_GROUPS("(?m:(^a)(?:^b)(?=^c)(?<!^d)(?<name>^e))", "(?m:(" + LINE_START + "a)(?:" + LINE_START + "b)(?="
                + LINE_START + "c)(?<!" + LINE_START + "d)(?<name>" + LINE_START + "e))"),
        ESCAPED("(?m:\\^a)", "(?m:\\^a)"),
        ESCAPED_BACKSLASH("(?m:\\\\^a)", "(?m:\\\\" + LINE_START + "a)"),
        NEGATED_CHARACTER_CLASS("(?m:[^a])", "(?m:[^a])"),
        CHARACTER_CLASS("(?m:[a^])", "(?m:[a^])"),
        AFTER_CHARACTER_CLASS("(?m:[^a]^b)", "(?m:[^a]" + LINE_START + "b)"),
        ;

        String regex;
        String result;

        MultilineCaretAnchorInput(String regex, String result) {
            this.regex = regex;
            this.result = result;
        }
    }

    @ParameterizedTest
    @EnumSource(MultilineCaretAnchorInput.class)
    void caretAnchorReplacedInMultilineGroups(MultilineCaretAnchorInput input) {
        String result = RegularExpressions.replaceAnchorsAndDots(input.regex, true);
        assertEquals(input.result, result);
    }

    @Test
    void caretAnchorKeptByDollarAnchors() {
        assertEquals("(?m:^a)", RegularExpressions.replaceDollarAnchors("(?m:^a)"));
        assertEquals("(?m:^a\\z)", RegularExpressions.replaceDollarAnchors("(?m:^a$)"));
    }

    private static final String DOT = "[^\\n\\r\\u2028\\u2029]";

    enum DotInput {
        AFTER_WORD_BOUNDARY("\\b.*b", "\\b" + DOT + "*b"),
        AFTER_NOT_WORD_BOUNDARY("\\B.", "\\B" + DOT),
        AFTER_LOOKAHEAD("(?=a).", "(?=a)" + DOT),
        AFTER_NEGATIVE_LOOKAHEAD("(?!a).", "(?!a)" + DOT),
        AFTER_LOOKBEHIND("(?<=a).", "(?<=a)" + DOT),
        AFTER_NEGATIVE_LOOKBEHIND("(?<!a).", "(?<!a)" + DOT),
        IN_LOOKAHEAD("(?=.)a", "(?=" + DOT + ")a"),
        AFTER_MULTILINE_DOLLAR("(?m:$.)", "(?m:$" + DOT + ")"),
        AFTER_MULTILINE_CARET("(?m:^.*)$", "(?m:" + LINE_START + DOT + "*)\\z"),
        DOT_ALL("(?s:\\b.)", "(?s:\\b[\\s\\S])"),
        DOT_ALL_WITH_OTHER_FLAGS("(?ms-i:\\b.)", "(?ms-i:\\b[\\s\\S])"),
        DOT_ALL_OFF("(?-s:\\b.)", "(?-s:\\b" + DOT + ")"),
        NESTED_DOT_ALL_OFF("(?s:\\b.(?-s:.).)", "(?s:\\b[\\s\\S](?-s:" + DOT + ")[\\s\\S])"),
        AFTER_DOT_ALL("\\b(?s:.).", "\\b(?s:[\\s\\S])" + DOT),
        BEFORE_ASSERTION(".*\\bb", ".*\\bb"),
        NO_ASSERTION("a.*b", "a.*b"),
        AFTER_CARET("^.*b", "^.*b"),
        AFTER_DOLLAR("a$.", "a\\z" + DOT),
        DOT_ALL_AFTER_DOLLAR("(?s:$.*)", "(?s:\\z[\\s\\S]*)"),
        AFTER_NAMED_GROUP("(?<n>a).", "(?<n>a)."),
        AFTER_BACKSPACE_IN_CHARACTER_CLASS("[\\b].", "[\\b]."),
        AFTER_ESCAPED_BACKSLASH("\\\\b.", "\\\\b."),
        ESCAPED("\\b\\.", "\\b\\."),
        CHARACTER_CLASS("\\b[.]", "\\b[.]"),
        ;

        String regex;
        String result;

        DotInput(String regex, String result) {
            this.regex = regex;
            this.result = result;
        }
    }

    @ParameterizedTest
    @EnumSource(DotInput.class)
    void dotReplacedAfterAssertion(DotInput input) {
        String result = RegularExpressions.replaceAnchorsAndDots(input.regex, true);
        assertEquals(input.result, result);
    }

    @Test
    void dotKeptByDollarAnchors() {
        assertEquals("\\b.\\z", RegularExpressions.replaceDollarAnchors("\\b.$"));
        assertEquals("(?s:\\b.)", RegularExpressions.replaceDollarAnchors("(?s:\\b.)"));
    }

    private static final Map<String, String> CHARACTER_CLASSES;
    static {
        CHARACTER_CLASSES = new HashMap<>();
        CHARACTER_CLASSES.put("Letter", "L");
    }

    enum CharacterClassInput {
        LETTER("abc\\p{Letter}abc", "abc\\p{L}abc"),
        GENERAL_CATEGORY_SHORT_NAME("abc\\p{gc=Letter}abc", "abc\\p{gc=L}abc"),
        GENERAL_CATEGORY_LONG_NAME("abc\\p{General_Category=Letter}abc", "abc\\p{General_Category=L}abc"),
        GENERAL_CATEGORY_SHORT_VALUE("abc\\p{gc=L}abc", "abc\\p{gc=L}abc"),
        OTHER_PROPERTY_NAME("abc\\p{Script=Letter}abc", "abc\\p{Script=Letter}abc"),
        NO_BRACE("abc\\p{Letterabc", "abc\\p{Letterabc"),
        NEGATED("abc\\P{Letter}abc", "abc\\P{L}abc"),
        IN_CHARACTER_CLASS("[\\p{Letter}\\d]", "[\\p{L}\\d]"),
        NEGATED_IN_NEGATED_CHARACTER_CLASS("[^\\P{Letter}]", "[^\\P{L}]"),
        ESCAPED_BACKSLASH("\\\\p{Letter}", "\\\\p{Letter}"),
        QUOTED_LITERAL_SECTION("\\Q\\p{Letter}\\E", "\\Q\\p{Letter}\\E"),
        ;

        String regex;
        String result;

        CharacterClassInput(String regex, String result) {
            this.regex = regex;
            this.result = result;
        }
    }

    @ParameterizedTest
    @EnumSource(CharacterClassInput.class)
    void characterClass(CharacterClassInput input) {
        String result = RegularExpressions.replaceCharacterProperties(input.regex, CHARACTER_CLASSES);
        assertEquals(input.result, result);
    }

    @Test
    void preservesLiteralAndUnsupportedProperties() {
        String regex = "\\Q\\p{Hex}\\E\\\\p{Hex_Digit}\\p{Script_Extensions=Greek}\\p{scx=Greek}";
        assertEquals(regex, RegularExpressions.replaceLongformCharacterProperties(regex));
    }

    @Test
    void customReplacementsControlHex() {
        assertEquals("\\P{XDigit}", RegularExpressions.replaceCharacterProperties("\\P{Hex}", Map.of("Hex", "XDigit")));
    }

    enum GeneralCategoryValueInput {
        HEX("\\p{gc=Hex}"),
        EMOJI("\\p{General_Category=Emoji}"),
        ANY("\\p{gc=Any}"),
        ANY_LONG_NAME("\\p{General_Category=Any}"),
        ALPHA("\\p{gc=Alpha}"),
        ALPHA_LONG_NAME("\\p{General_Category=Alpha}"),
        NEGATED_ANY("\\P{gc=Any}"),
        DEPRECATED_NON_SPACING_MARK("\\p{gc=Non_Spacing_Mark}"),
        DEPRECATED_SPACING_COMBINING_MARK("\\p{gc=Spacing_Combining_Mark}"),
        DEPRECATED_DECIMAL_DIGIT_NUMBER("\\p{gc=Decimal_Digit_Number}"),
        DEPRECATED_DECIMAL_DIGIT_NUMBER_LONG_NAME("\\p{General_Category=Decimal_Digit_Number}"),
        ;

        String regex;

        GeneralCategoryValueInput(String regex) {
            this.regex = regex;
        }
    }

    /**
     * Binary properties and the deprecated names are not values of General_Category,
     * so they are left unchanged.
     */
    @ParameterizedTest
    @EnumSource(GeneralCategoryValueInput.class)
    void otherNameIsNotReplacedAsGeneralCategory(GeneralCategoryValueInput input) {
        assertEquals(input.regex, RegularExpressions.replaceLongformCharacterProperties(input.regex));
    }
}
