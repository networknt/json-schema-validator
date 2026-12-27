package com.networknt.schema.path;

import java.util.function.BiConsumer;
import java.util.function.IntPredicate;

/**
 * Enumeration defining the different approached available to generate the paths added to validation messages.
 */
public enum PathType {

    /**
     * The legacy approach, loosely based on JSONPath (but not guaranteed to give valid JSONPath expressions).
     */
    LEGACY("$", (currentPath, token) -> {
        currentPath.append(".").append(replaceCommonSpecialCharactersIfPresent(token));
    }, (currentPath, index) -> {
        currentPath.append("[").append(index).append("]");
    }),

    /**
     * Paths as JSONPath expressions.
     */
    JSON_PATH("$", (currentPath, token) -> {
        /*
         * Accepted characters for shorthand paths:
         * - 'a' through 'z'
         * - 'A' through 'Z'
         * - '0' through '9'
         * - Underscore ('_')
         * - any non-ASCII Unicode character
         */
        if (!token.isEmpty() && JSONPath.isShorthand(token)) {
            currentPath.append(".").append(token);
            return;
        }

        currentPath.append("['");
        for (int i = 0; i < token.length(); i++) {
            char c = token.charAt(i);
            switch (c) {
                case '\\': case '\'': currentPath.append('\\').append(c); break;
                case '\b': currentPath.append("\\b"); break;
                case '\f': currentPath.append("\\f"); break;
                case '\n': currentPath.append("\\n"); break;
                case '\r': currentPath.append("\\r"); break;
                case '\t': currentPath.append("\\t"); break;
                default:
                    if (Character.isHighSurrogate(c) && i + 1 < token.length()
                            && Character.isLowSurrogate(token.charAt(i + 1))) {
                        currentPath.append(c).append(token.charAt(++i));
                    } else if (c < ' ' || Character.isSurrogate(c)) {
                        currentPath.append("\\u").append(String.format("%04x", (int) c));
                    } else {
                        currentPath.append(c);
                    }
            }
        }
        currentPath.append("']");
    }, (currentPath, index) -> {
        currentPath.append("[").append(index).append("]");
    }),

    /**
     * Paths as JSONPointer expressions.
     */
    JSON_POINTER("", (currentPath, token) -> {
        /*
         * Escape '~' with '~0' and '/' with '~1'.
         */
        if (token.indexOf('~') != -1) token = token.replace("~", "~0");
        if (token.indexOf('/') != -1) token = token.replace("/", "~1");
        // Replace other special characters.
        token = replaceCommonSpecialCharactersIfPresent(token);
        currentPath.append("/").append(token);
    }, (currentPath, index) -> {
        currentPath.append("/").append(index);
    }),
    
    /**
     * Paths as a URI reference.
     */
    URI_REFERENCE("", (currentPath, token) -> {
        if (!(currentPath.length() == 0)) {
            currentPath.append("/").append(token);
        } else {
            currentPath.append(token);
        }
    }, (currentPath, index) -> {
        currentPath.append("/").append(index);
    });

    /**
     * The default path generation approach to use.
     */
    public static final PathType DEFAULT = LEGACY;
    private final String rootToken;
    private final BiConsumer<StringBuilder, String> appendTokenFn;
    private final BiConsumer<StringBuilder, Integer> appendIndexFn;

    /**
     * Constructor.
     *
     * @param rootToken The token representing the document root.
     * @param appendTokenFn A function used to define the path fragment used to append a token (e.g. property) to an existing path.
     * @param appendIndexFn A function used to append an index (for arrays) to an existing path.
     */
    PathType(String rootToken, BiConsumer<StringBuilder, String> appendTokenFn, BiConsumer<StringBuilder, Integer> appendIndexFn) {
        this.rootToken = rootToken;
        this.appendTokenFn = appendTokenFn;
        this.appendIndexFn = appendIndexFn;
    }

    /**
     * Replace common special characters that are to be considered for all types of paths.
     *
     * @param token The path token (property name or selector).
     * @return The token to use in the path.
     */
    private static String replaceCommonSpecialCharactersIfPresent(String token) {
        if (token.indexOf('\n') != -1) token = token.replace("\n", "\\n");
        if (token.indexOf('\t') != -1) token = token.replace("\t", "\\t");
        if (token.indexOf('\r') != -1) token = token.replace("\r", "\\r");
        if (token.indexOf('\b') != -1) token = token.replace("\b", "\\b");
        if (token.indexOf('\f') != -1) token = token.replace("\f", "\\f");
        return token;
    }

    /**
     * Append the given child token to the provided current path.
     *
     * @param currentPath The path to append to.
     * @param child The child token.
     */
    public void append(StringBuilder currentPath, String child) {
        this.appendTokenFn.accept(currentPath, child);
    }

    /**
     * Append the given index to the provided current path.
     *
     * @param currentPath The path to append to.
     * @param index The index to append.
     */
    public void append(StringBuilder currentPath, int index) {
        this.appendIndexFn.accept(currentPath, index);
    }

    /**
     * Return the representation of the document root.
     *
     * @return The root token.
     */
    public String getRoot() {
        return this.rootToken;
    }

    public String convertToJsonPointer(String path) {
        switch (this) {
            case JSON_POINTER: return path;
            case JSON_PATH: return fromJsonPath(path);
            default: return fromLegacy(path);
        }
    }

    static String fromLegacy(String path) {
        return path
            .replace("\"", "")
            .replace("]", "")
            .replace('[', '/')
            .replace('.', '/')
            .replace("$", "");
    }

    static String fromJsonPath(String str) {
        if (null == str || str.isEmpty() || '$' != str.charAt(0)) { 
            throw new IllegalArgumentException("JSON Path must start with '$'");
        }

        String tail = str.substring(1);
        if (tail.isEmpty()) {
            return "";
        }

        int len = tail.length();
        StringBuilder sb = new StringBuilder(len);
        for (int i = 0; i < len;) {
            char c = tail.charAt(i);
            switch (c) {
                case '.': sb.append('/'); i = parseShorthand(sb, tail, i + 1); break;
                case '[': i = parseSelector(sb, tail, i + 1); break;
                default: throw new IllegalArgumentException("JSONPath must reference a property or array index");
            }
        }
        return sb.toString();
    }

    /**
     * Parses a JSONPath shorthand selector
     * @param sb receives the result
     * @param s the source string
     * @param pos the index into s immediately following the dot
     * @return the index following the selector name
     */
    static int parseShorthand(StringBuilder sb, String s, int pos) {
        int i = pos;
        while (i < s.length() && s.charAt(i) != '.' && s.charAt(i) != '[') {
            i++;
        }
        String name = s.substring(pos, i);
        if (!JSONPath.isShorthand(name)) {
            throw new IllegalArgumentException("Invalid JSONPath shorthand selector");
        }
        sb.append(name);
        return i;
    }

    /**
     * Parses a JSONPath selector
     * @param sb receives the result
     * @param s the source string
     * @param pos the index into s immediately following the open bracket
     * @return the index following the closing bracket
     */
    static int parseSelector(StringBuilder sb, String s, int pos) {
        int start = skipWhitespace(s, pos);
        int i = start;
        if (i < s.length() && (s.charAt(i) == '\'' || s.charAt(i) == '"')) {
            StringBuilder name = new StringBuilder();
            i = parseQuote(name, s, i + 1);
            JSON_POINTER.append(sb, name.toString());
        } else {
            while (i < s.length() && JSONPath.DIGIT.test(s.charAt(i))) {
                i++;
            }
            if (i == start || (i > start + 1 && s.charAt(start) == '0')) {
                throw new IllegalArgumentException("Expected a non-negative JSONPath array index");
            }
            sb.append('/').append(s, start, i);
        }
        i = skipWhitespace(s, i);
        if (i == s.length() || s.charAt(i) != ']') {
            throw new IllegalArgumentException("Expected ']' after JSONPath selector");
        }
        return i + 1;
    }

    private static int skipWhitespace(String s, int i) {
        while (i < s.length()) {
            char c = s.charAt(i);
            if (c != ' ' && c != '\t' && c != '\r' && c != '\n') {
                break;
            }
            i++;
        }
        return i;
    }

    /**
     * Decode a quoted JSONPath name before applying the configured pointer escaping.
     * @return the index following the closing quote
     */
    static int parseQuote(StringBuilder sb, String s, int pos) {
        char quote = s.charAt(pos - 1);
        int i = pos;
        while (i < s.length()) {
            char c = s.charAt(i++);
            if (c == quote) {
                return i;
            }
            if (Character.isSurrogate(c)) {
                if (!Character.isHighSurrogate(c) || i == s.length() || !Character.isLowSurrogate(s.charAt(i))) {
                    throw new IllegalArgumentException("Unpaired surrogate in JSONPath name");
                }
                sb.append(c).append(s.charAt(i++));
                continue;
            }
            if (c < ' ') {
                throw new IllegalArgumentException("Unescaped control character in JSONPath name");
            }
            if (c == '\\') {
                if (i == s.length()) {
                    break;
                }
                c = s.charAt(i++);
                if (c == 'u') {
                    c = unicodeEscape(s, i);
                    i += 4;
                    if (Character.isHighSurrogate(c) && s.startsWith("\\u", i)) {
                        char low = unicodeEscape(s, i + 2);
                        if (Character.isLowSurrogate(low)) {
                            sb.append(c).append(low);
                            i += 6;
                            continue;
                        }
                    }
                    if (Character.isSurrogate(c)) {
                        throw new IllegalArgumentException("Unpaired surrogate in JSONPath escape");
                    }
                } else if (c != quote) {
                    switch (c) {
                        case '\\': case '/': break;
                        case 'b': c = '\b'; break;
                        case 'f': c = '\f'; break;
                        case 'n': c = '\n'; break;
                        case 'r': c = '\r'; break;
                        case 't': c = '\t'; break;
                        default: throw new IllegalArgumentException("Invalid JSONPath escape");
                    }
                }
            }
            sb.append(c);
        }
        throw new IllegalArgumentException("JSONPath contains an unterminated quoted string");
    }

    private static char unicodeEscape(String s, int pos) {
        if (s.length() - pos < 4) {
            throw new IllegalArgumentException("Incomplete JSONPath Unicode escape");
        }
        int value = 0;
        for (int i = pos; i < pos + 4; i++) {
            char c = s.charAt(i);
            int digit = Character.digit(c, 16);
            if (c > 0x7f || digit < 0) {
                throw new IllegalArgumentException("Invalid JSONPath Unicode escape");
            }
            value = value * 16 + digit;
        }
        return (char) value;
    }

    static class JSONPath {
        public static final IntPredicate ALPHA = c -> (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z');
        public static final IntPredicate DIGIT = c -> c >= '0' && c <= '9';
        public static final IntPredicate NON_ASCII = c -> (c >= 0x80 && c <= 0xD7FF) || (c >= 0xE000 && c <= 0x10FFFF);
        public static final IntPredicate UNDERSCORE = c -> '_' == c;

        public static final IntPredicate NAME_FIRST = ALPHA.or(UNDERSCORE).or(NON_ASCII);
        public static final IntPredicate NAME_CHAR = NAME_FIRST.or(DIGIT);

        public static boolean isShorthand(String selector) {
            if (null == selector || selector.isEmpty()) {
                throw new IllegalArgumentException("A JSONPath selector cannot be empty");
            }

            /*
             * Accepted characters for shorthand paths:
             * - 'a' through 'z'
             * - 'A' through 'Z'
             * - '0' through '9'
             * - Underscore ('_')
             * - any non-ASCII Unicode character
             */
            return NAME_FIRST.test(selector.codePointAt(0)) && selector.codePoints().skip(1).allMatch(NAME_CHAR);
        }
    }
}
