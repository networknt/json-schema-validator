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
        if (regex.indexOf('$') == -1) {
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

            if (ch == '$') {
                if (inCharacterClass) {
                    result.append(ch);
                } else {
                    result.append("\\z");
                }
            } else {
                result.append(ch);
            }
        }
        return result.toString();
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
    // A leading literal digit could complete a preceding octal or hexadecimal escape.
    private static final String HEX_DIGITS = "\\x{30}-\\x{39}A-Fa-f\\uFF10-\\uFF19\\uFF21-\\uFF26\\uFF41-\\uFF46";
    // Complement of HEX_DIGITS over all Unicode code points, including supplementary characters.
    private static final String NON_HEX_DIGITS = "\\x{0}-\\x{2F}\\x{3A}-\\x{40}\\x{47}-\\x{60}\\x{67}-\\x{FF0F}"
            + "\\x{FF1A}-\\x{FF20}\\x{FF27}-\\x{FF40}\\x{FF47}-\\x{10FFFF}";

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
        return replaceCharacterProperties(regex, LONGFORM_CHARACTER_PROPERTIES, true);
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
        return replaceCharacterProperties(regex, replacements, false);
    }

    private static String replaceCharacterProperties(String regex, Map<String, String> replacements,
            boolean expandHex) {
        if (regex.indexOf("\\p{") == -1 && regex.indexOf("\\P{") == -1) {
            return regex;
        }
        StringBuilder result = new StringBuilder();
        int classDepth = 0;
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
                    String property = regex.substring(i + 3, end);
                    char kind = regex.charAt(i + 1);
                    if (expandHex && ("Hex".equals(property) || "Hex_Digit".equals(property))) {
                        appendHex(result, kind == 'P', classDepth > 0);
                    } else {
                        String replacement = replaceCharacterProperty(property, replacements);
                        result.append(regex, i, i + 3).append(replacement == null ? property : replacement).append('}');
                    }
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
            if (ch == '[') {
                classDepth++;
            } else if (ch == ']' && classDepth > 0) {
                classDepth--;
            }
            result.append(ch);
        }
        return result.toString();
    }

    private static void appendHex(StringBuilder result, boolean negated, boolean inCharacterClass) {
        if (inCharacterClass) {
            // On Java 8 an outer class negation does not apply to nested classes.
            result.append(negated ? NON_HEX_DIGITS : HEX_DIGITS);
        } else {
            result.append(negated ? "[^" : "[").append(HEX_DIGITS).append(']');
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
