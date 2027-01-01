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
package com.networknt.schema.regex;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

/**
 * Utility methods for Regular Expressions.
 */
public class RegularExpressions {
    private RegularExpressions() {
    }

    /**
     * The meaning of $ in ecmascript does not allow newlines while for other
     * languages it is typically allowed. The closest to the meaning in ecmascript
     * is \z.
     * 
     * @param regex the regex
     * @return the replacement
     */
    public static String replaceDollarAnchors(String regex) {
        return replaceAnchorsAndDots(regex, false);
    }

    /**
     * What ^ means in ecmascript where the multiline flag is on: the start of the
     * input or the position after a line terminator.
     */
    private static final String MULTILINE_START = "(?<![^\\r\\n\\u2028\\u2029])";

    /**
     * What the dot means in ecmascript: any character but a line terminator.
     */
    private static final String DOT = "[^\\n\\r\\u2028\\u2029]";

    /**
     * What the dot means in ecmascript where the dotAll flag is on: any character.
     */
    private static final String DOT_ALL_DOT = "[\\s\\S]";

    private static final int MULTILINE = 1;
    private static final int DOT_ALL = 2;

    /**
     * Replaces $ with \z as {@link #replaceDollarAnchors(String)} does, but can
     * follow the flags that a group sets for its own contents, for instance
     * {@code (?m:^a$)} or {@code (?s:a.b)}, which is what joni needs.
     * <p>
     * Where the multiline flag is on, the $ is kept as in ecmascript it also
     * matches before a line terminator, so \z is not its meaning. The ^ is replaced
     * by a lookbehind there, as joni does not match it at the end of the input
     * after a line terminator.
     * <p>
     * A dot that comes after an assertion is replaced by a character class with
     * the same meaning. For a pattern that starts with {@code .*} joni only
     * searches for a match at the start of the input and after each line
     * terminator, or only at the start of the input where the dotAll flag is on.
     * It also does this when an assertion comes first, which is not correct:
     * {@code \B.*b} matches {@code "ab"} from the second character only. Joni
     * searches every position when the dot is a character class. The assertions are
     * \b, \B, the lookarounds, the $ and the ^ where the multiline flag is on. The
     * other ^ only matches at the start of the input, where joni always searches.
     * <p>
     * A flag applies to the groups nested in the group, until one of them turns it
     * off as in {@code (?-m:^a$)}. Only groups that set flags for their own
     * contents are considered as those are the only ones ecmascript has.
     *
     * @param regex      the regex
     * @param flagGroups true to follow the flags of the groups
     * @return the replacement
     */
    static String replaceAnchorsAndDots(String regex, boolean flagGroups) {
        if (regex.indexOf('$') == -1 && (!flagGroups || (regex.indexOf('^') == -1 && regex.indexOf('.') == -1))) {
            return regex;
        }
        /*
         * Note that for joni there's no option for this and this occurs in the Lexer
         * when the regex is compiled. If single line $ is AnchorType.SEMI_END_BUF and
         * if multiline is AnchorType.END_LINE. However what is required is
         * AnchorType.END_BUF.
         */
        StringBuilder result = new StringBuilder();
        boolean inCharacterClass = false;
        boolean inLiteralSection = false; // This isn't supported by ECMA but by Java
        int flags = 0;
        Deque<Integer> enclosingGroups = new ArrayDeque<>(); // The flags outside each open group
        boolean afterAssertion = false;
        for (int i = 0; i < regex.length(); i++) {
            char ch = regex.charAt(i);
            // Literal Section (not supported by ECMA)
            if (inLiteralSection) {
                if (ch == '\\' && i + 1 < regex.length() && regex.charAt(i + 1) == 'E') {
                    result.append("\\E");
                    inLiteralSection = false;
                    i++;
                } else {
                    // Everything else is treated as a literal character
                    result.append(ch);
                }
                continue;
            }
            // Escaped
            if (ch == '\\') {
                result.append(ch);
                if (i + 1 < regex.length()) {
                    char escapedChar = regex.charAt(i + 1); 
                    result.append(escapedChar);
                    if (escapedChar == 'Q') {
                        inLiteralSection = true;
                    } else if ((escapedChar == 'b' || escapedChar == 'B') && flagGroups && !inCharacterClass) {
                        afterAssertion = true;
                    }
                    i++;
                }
                continue;
            }
            // Character Class
            if (ch == '[') {
                inCharacterClass = true;
                result.append(ch);
                continue;
            } else if (ch == ']') {
                inCharacterClass = false;
                result.append(ch);
                continue;
            }

            // Group
            if (flagGroups && !inCharacterClass) {
                if (ch == '(') {
                    enclosingGroups.push(flags);
                    flags = groupFlags(regex, i, flags);
                    afterAssertion = afterAssertion || isLookaround(regex, i);
                } else if (ch == ')' && !enclosingGroups.isEmpty()) {
                    flags = enclosingGroups.pop();
                }
            }
            boolean multiline = (flags & MULTILINE) != 0;

            if (ch == '$') {
                if (inCharacterClass) {
                    result.append(ch);
                } else if (multiline) {
                    result.append(ch);
                    afterAssertion = true;
                } else {
                    result.append("\\z");
                    afterAssertion = flagGroups;
                }
            } else if (ch == '^' && multiline && !inCharacterClass) {
                result.append(MULTILINE_START);
                afterAssertion = true;
            } else if (ch == '.' && afterAssertion && !inCharacterClass) {
                result.append((flags & DOT_ALL) != 0 ? DOT_ALL_DOT : DOT);
            } else {
                result.append(ch);
            }
        }
        return result.toString();
    }

    /**
     * Determines the flags that are on in the group that starts at the index. Only
     * a group that sets flags for its own contents, for instance {@code (?m:a)} or
     * {@code (?s-m:a)}, changes them. Any other group has the flags of the group it
     * is in.
     *
     * @param regex the regex
     * @param start the index of the opening parenthesis
     * @param flags the flags outside the group
     * @return the flags in the group
     */
    private static int groupFlags(String regex, int start, int flags) {
        if (start + 1 >= regex.length() || regex.charAt(start + 1) != '?') {
            return flags;
        }
        int result = flags;
        boolean on = true;
        for (int i = start + 2; i < regex.length(); i++) {
            char ch = regex.charAt(i);
            if (ch == ':') {
                return result;
            } else if (ch == '-') {
                on = false;
            } else if (ch == 'm' || ch == 's') {
                int flag = ch == 'm' ? MULTILINE : DOT_ALL;
                result = on ? result | flag : result & ~flag;
            } else if (!((ch >= 'a' && ch <= 'z') || (ch >= 'A' && ch <= 'Z'))) {
                break; // Not flags, for instance a lookahead or a named group
            }
        }
        return flags;
    }

    private static boolean isLookaround(String regex, int start) {
        return regex.startsWith("(?=", start) || regex.startsWith("(?!", start) || regex.startsWith("(?<=", start)
                || regex.startsWith("(?<!", start);
    }
    
    /**
     * The long names of the general categories. These are the only values that are
     * replaced in the {@code gc=Value} and {@code General_Category=Value} forms.
     */
    private static final Map<String, String> GENERAL_CATEGORIES;

    /**
     * The properties that are replaced when they are used on their own: the general
     * categories, their deprecated names and the binary properties.
     */
    private static final Map<String, String> LONGFORM_CHARACTER_PROPERTIES;
    
    // IsHex_Digit also matches decimal digits outside the ASCII and fullwidth ranges.
    private static final String HEX_DIGITS = "0-9A-Fa-f\\uFF10-\\uFF19\\uFF21-\\uFF26\\uFF41-\\uFF46";
    private static final Map<String, String> CHARACTER_RANGES = Map.of("Hex_Digit", HEX_DIGITS, "Hex", HEX_DIGITS);

    static {
        GENERAL_CATEGORIES = new HashMap<>();
        GENERAL_CATEGORIES.put("Letter", "L");
        GENERAL_CATEGORIES.put("Lowercase_Letter", "Ll");
        GENERAL_CATEGORIES.put("Uppercase_Letter", "Lu");
        GENERAL_CATEGORIES.put("Titlecase_Letter", "Lt");
        GENERAL_CATEGORIES.put("Cased_Letter", "LC");
        GENERAL_CATEGORIES.put("Modifier_Letter", "Lm");
        GENERAL_CATEGORIES.put("Other_Letter", "Lo");
        GENERAL_CATEGORIES.put("Mark", "M");
        GENERAL_CATEGORIES.put("Nonspacing_Mark", "Mn");
        GENERAL_CATEGORIES.put("Spacing_Mark", "Mc");
        GENERAL_CATEGORIES.put("Enclosing_Mark", "Me");
        GENERAL_CATEGORIES.put("Separator", "Z");
        GENERAL_CATEGORIES.put("Space_Separator", "Zs");
        GENERAL_CATEGORIES.put("Line_Separator", "Zl");
        GENERAL_CATEGORIES.put("Paragraph_Separator", "Zp");
        GENERAL_CATEGORIES.put("Symbol", "S");
        GENERAL_CATEGORIES.put("Math_Symbol", "Sm");
        GENERAL_CATEGORIES.put("Currency_Symbol", "Sc");
        GENERAL_CATEGORIES.put("Modifier_Symbol", "Sk");
        GENERAL_CATEGORIES.put("Other_Symbol", "So");
        GENERAL_CATEGORIES.put("Number", "N");
        GENERAL_CATEGORIES.put("Decimal_Number", "Nd");
        GENERAL_CATEGORIES.put("Letter_Number", "Nl");
        GENERAL_CATEGORIES.put("Other_Number", "No");
        GENERAL_CATEGORIES.put("Punctuation", "P");
        GENERAL_CATEGORIES.put("Dash_Punctuation", "Pd");
        GENERAL_CATEGORIES.put("Open_Punctuation", "Ps");
        GENERAL_CATEGORIES.put("Close_Punctuation", "Pe");
        GENERAL_CATEGORIES.put("Initial_Punctuation", "Pi");
        GENERAL_CATEGORIES.put("Final_Punctuation", "Pf");
        GENERAL_CATEGORIES.put("Connector_Punctuation", "Pc");
        GENERAL_CATEGORIES.put("Other_Punctuation", "Po");
        GENERAL_CATEGORIES.put("Other", "C");
        GENERAL_CATEGORIES.put("Control", "Cc");
        GENERAL_CATEGORIES.put("Format", "Cf");
        GENERAL_CATEGORIES.put("Private_Use", "Co");
        GENERAL_CATEGORIES.put("Surrogate", "Cs");
        GENERAL_CATEGORIES.put("Unassigned", "Cn");
        GENERAL_CATEGORIES.put("digit", "Nd");
        GENERAL_CATEGORIES.put("Combining_Mark", "M");
        GENERAL_CATEGORIES.put("punct", "P");
        GENERAL_CATEGORIES.put("cntrl", "Cc");

        LONGFORM_CHARACTER_PROPERTIES = new HashMap<>(GENERAL_CATEGORIES);
        // Deprecated: not ECMA-262 names, kept so that schemas that already use them
        // still load. Use Nonspacing_Mark, Spacing_Mark and Decimal_Number instead.
        LONGFORM_CHARACTER_PROPERTIES.put("Non_Spacing_Mark", "Mn");
        LONGFORM_CHARACTER_PROPERTIES.put("Spacing_Combining_Mark", "Mc");
        LONGFORM_CHARACTER_PROPERTIES.put("Decimal_Digit_Number", "Nd");
        // Binary properties use the Is prefix in the JDK. Alpha, Lower and Upper must
        // be replaced too, as in the JDK they are POSIX classes that only match ASCII.
        LONGFORM_CHARACTER_PROPERTIES.put("Alphabetic", "IsAlphabetic");
        LONGFORM_CHARACTER_PROPERTIES.put("Alpha", "IsAlphabetic");
        LONGFORM_CHARACTER_PROPERTIES.put("Lowercase", "IsLowercase");
        LONGFORM_CHARACTER_PROPERTIES.put("Lower", "IsLowercase");
        LONGFORM_CHARACTER_PROPERTIES.put("Uppercase", "IsUppercase");
        LONGFORM_CHARACTER_PROPERTIES.put("Upper", "IsUppercase");
        LONGFORM_CHARACTER_PROPERTIES.put("Ideographic", "IsIdeographic");
        LONGFORM_CHARACTER_PROPERTIES.put("Ideo", "IsIdeographic");
        LONGFORM_CHARACTER_PROPERTIES.put("Join_Control", "IsJoin_Control");
        LONGFORM_CHARACTER_PROPERTIES.put("Join_C", "IsJoin_Control");
        LONGFORM_CHARACTER_PROPERTIES.put("Noncharacter_Code_Point", "IsNoncharacter_Code_Point");
        LONGFORM_CHARACTER_PROPERTIES.put("NChar", "IsNoncharacter_Code_Point");
        LONGFORM_CHARACTER_PROPERTIES.put("ASCII_Hex_Digit", "XDigit");
        LONGFORM_CHARACTER_PROPERTIES.put("AHex", "XDigit");
        LONGFORM_CHARACTER_PROPERTIES.put("White_Space", "IsWhite_Space");
        LONGFORM_CHARACTER_PROPERTIES.put("WSpace", "IsWhite_Space");
        LONGFORM_CHARACTER_PROPERTIES.put("space", "IsWhite_Space");
        LONGFORM_CHARACTER_PROPERTIES.put("Assigned", "IsAssigned");
        LONGFORM_CHARACTER_PROPERTIES.put("Any", "all");
        addEmojiProperty("Emoji", "Emoji");
        addEmojiProperty("Emoji_Presentation", "EPres");
        addEmojiProperty("Emoji_Modifier", "EMod");
        addEmojiProperty("Emoji_Modifier_Base", "EBase");
        addEmojiProperty("Emoji_Component", "EComp");
        addEmojiProperty("Extended_Pictographic", "ExtPict");
    }

    private static void addEmojiProperty(String property, String alias) {
        String jdkName = "Is" + property;
        try {
            Pattern.compile("\\p{" + jdkName + "}");
            LONGFORM_CHARACTER_PROPERTIES.put(property, jdkName);
            LONGFORM_CHARACTER_PROPERTIES.put(alias, jdkName);
        } catch (PatternSyntaxException unsupported) {
            // Leave the property unchanged if the runtime does not support it.
        }
    }

    static void checkHexRangeSyntax(String regex) {
        if (regex.indexOf('[') >= 0 && (regex.contains("-\\p{Hex") || regex.contains("-\\P{Hex"))) {
            // The JDK treats a hyphen before a nested class as literal. Check syntax with
            // a property before expanding Hex, so the JDK can distinguish [x-\p{Hex}]
            // from valid forms such as [-\p{Hex}] and [a-z-\p{Hex}].
            Map<String, String> syntaxProperties = new HashMap<>(LONGFORM_CHARACTER_PROPERTIES);
            syntaxProperties.put("Hex", "XDigit");
            syntaxProperties.put("Hex_Digit", "XDigit");
            Pattern.compile(replaceCharacterProperties(regex, syntaxProperties));
        }
    }

    /**
     * Replaces the longform character properties with the shortform character
     * propertise.
     * 
     * @param regex the regex
     * @return the replacement
     */
    public static String replaceLongformCharacterProperties(String regex) {
        return replaceCharacterProperties(regex, LONGFORM_CHARACTER_PROPERTIES, CHARACTER_RANGES);
    }

    /**
     * The character properties in JDK is different from ECMA.
     * <p>
     * Both {@code \p{...}} and the negated {@code \P{...}} are replaced, inside
     * and outside character classes.
     * 
     * @param regex the regex
     * @return the replacement
     */
    public static String replaceCharacterProperties(String regex, Map<String, String> replacements) {
        return replaceCharacterProperties(regex, replacements, Map.of());
    }

    private static String replaceCharacterProperties(String regex, Map<String, String> replacements,
            Map<String, String> ranges) {
        if (regex.indexOf("\\p{") == -1 && regex.indexOf("\\P{") == -1) {
            return regex;
        }
        StringBuilder result = new StringBuilder();
        boolean inLiteralSection = false; // This isn't supported by ECMA but by Java
        for (int i = 0; i < regex.length(); i++) {
            char ch = regex.charAt(i);
            // Literal Section (not supported by ECMA)
            if (inLiteralSection) {
                if (ch == '\\' && i + 1 < regex.length() && regex.charAt(i + 1) == 'E') {
                    result.append("\\E");
                    inLiteralSection = false;
                    i++;
                } else {
                    // Everything else is treated as a literal character
                    result.append(ch);
                }
                continue;
            }
            if (regex.length() >= i + 3 && (regex.startsWith("\\p{", i) || regex.startsWith("\\P{", i))) {
                
                // Find the matching closing brace '}'
                int end = findClosingBrace(regex, i + 3);

                if (end != -1) {
                    appendProperty(result, regex.charAt(i + 1), regex.substring(i + 3, end), replacements, ranges);
                    i = end; // Skip the entire \p{...} sequence
                    continue;
                }
                // If the closing brace isn't found, fall through and treat as literals
            }            
            // Escaped
            if (ch == '\\') {
                result.append(ch);
                if (i + 1 < regex.length()) {
                    char escapedChar = regex.charAt(i + 1); 
                    result.append(escapedChar);
                    if (escapedChar == 'Q') {
                        inLiteralSection = true;
                    }
                    i++;
                }
                continue;
            }
            result.append(ch);
        }
        return result.toString();
    }

    private static void appendProperty(StringBuilder result, char kind, String property,
            Map<String, String> replacements, Map<String, String> ranges) {
        String range = ranges.get(property);
        if (range != null) {
            result.append(kind == 'P' ? "[^" : "[").append(range).append(']');
        } else {
            String replacement = replaceCharacterProperty(property, replacements);
            result.append('\\').append(kind).append('{').append(replacement == null ? property : replacement).append('}');
        }
    }

    /**
     * Looks up the replacement of a character property. For the
     * {@code General_Category=Value} and {@code gc=Value} forms only the value is
     * replaced, and only if it is the long name of a general category.
     *
     * @param property     the character property without the braces
     * @param replacements the replacements
     * @return the replacement or null if there is none
     */
    private static String replaceCharacterProperty(String property, Map<String, String> replacements) {
        String replacement = replacements.get(property);
        if (replacement != null) {
            return replacement;
        }
        int equals = property.indexOf('=');
        if (equals != -1) {
            String name = property.substring(0, equals);
            if ("gc".equals(name) || "General_Category".equals(name)) {
                String value = property.substring(equals + 1);
                if (GENERAL_CATEGORIES.containsKey(value) && replacements.containsKey(value)) {
                    return name + "=" + replacements.get(value);
                }
            }
        }
        return null;
    }

    private static int findClosingBrace(String regex, int start) {
        int i = start;
        while (i < regex.length()) {
            if (regex.charAt(i) == '}') {
                return i;
            }
            if (regex.charAt(i) == '\\' && i + 1 < regex.length()) {
                i++;
            }
            i++;
        }
        return -1;
    }
}
