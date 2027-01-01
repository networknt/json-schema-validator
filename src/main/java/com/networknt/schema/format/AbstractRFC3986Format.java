package com.networknt.schema.format;

import java.net.URI;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.networknt.schema.ExecutionContext;

/**
 * {@link Format} for RFC 3986 Uniform Resource Identifier (URI): Generic Syntax.
 */
public abstract class AbstractRFC3986Format implements Format {
    private static final char[] HEX = "0123456789ABCDEF".toCharArray();

    /**
     * RFC 3986 section 3.1: {@code scheme = ALPHA *( ALPHA / DIGIT / "+" / "-" / "." )}, followed by {@code ":"}.
     */
    private static final String SCHEME = "[A-Za-z][A-Za-z0-9+.-]*:";

    /**
     * What {@link URI} rejects although RFC 3986 allows it: an empty authority with nothing after it, as in
     * {@code http://} or the network-path reference {@code //}, and an empty hier-part with no query, as in
     * {@code about:} or {@code about:#fragment}.
     */
    private static final Pattern VALID = Pattern.compile("(" + SCHEME + ")?//|" + SCHEME + "(#.*)?", Pattern.DOTALL);

    /**
     * RFC 3986 section 3.2.2: an authority whose host is {@code IPvFuture = "v" 1*HEXDIG "." 1*( unreserved /
     * sub-delims / ":" )}, in brackets, after an optional userinfo, which cannot contain {@code "["}, {@code "]"} or
     * {@code "@"}. The third group is the IP-literal.
     */
    private static final Pattern IP_FUTURE_AUTHORITY = Pattern
            .compile("(" + SCHEME + ")?//([^/?#\\[\\]@]*@)?(\\[[vV][0-9A-Fa-f]+\\.[A-Za-z0-9._~!$&'()*+,;=:-]+\\])");

    @Override
    public final boolean matches(ExecutionContext executionContext, String value) {
        URI uri;
        try {
            uri = parse(value);
        } catch (URISyntaxException e) {
            return handleException(e);
        }
        String authority = uri.getRawAuthority();
        if (authority != null && !isValidAuthority(authority)) {
            return false;
        }
        Matcher ipFuture = IP_FUTURE_AUTHORITY.matcher(value);
        if (ipFuture.lookingAt()) {
            String host = ipFuture.group(3);
            try {
                uri = parseEncoded(value.substring(0, ipFuture.start(3)) + "%5B"
                        + host.substring(1, host.length() - 1) + "%5D" + value.substring(ipFuture.end(3)));
            } catch (URISyntaxException e) {
                return false;
            }
            String userInfo = ipFuture.group(2) == null ? null
                    : ipFuture.group(2).substring(0, ipFuture.group(2).length() - 1);
            // the authority passed isValidAuthority, so only [ ":" *DIGIT ] can follow the host in it
            String afterHost = authority.substring(authority.indexOf(']') + 1);
            String port = afterHost.isEmpty() ? null : afterHost.substring(1);
            return isWellFormed(uri) && validateIpFuture(uri, userInfo, host, port);
        }
        return check(uri);
    }

    /**
     * Determines if the uri matches the format.
     * <p>
     * {@link URI} cannot parse an IPvFuture host, such as {@code [v1.fe80::a+en1]}, although RFC 3986 allows it in
     * an IP-literal. For a value with such a host, the uri has the brackets of the host percent-encoded, so its
     * authority is registry-based: {@link URI#getHost()} returns null, and {@link URI#getAuthority()} returns the
     * authority of the value, such as {@code [v1.fe80::a+en1]}. Such a value is checked with
     * {@link #validateIpFuture(URI, String, String, String)}, which calls this.
     *
     * @param uri the uri to match
     * @return true if matches
     */
    protected abstract boolean validate(URI uri);

    /**
     * Determines if a value whose host is an IPvFuture, such as {@code http://u@[v1.fe80::a+en1]:8080/}, matches the
     * format.
     * <p>
     * The uri is the one {@link #validate(URI)} describes: its authority is registry-based, so
     * {@link URI#getUserInfo()} returns null and {@link URI#getPort()} returns -1 even when the value has a userinfo or
     * a port. So that a {@link #validate(URI)} that restricts them does not accept such a value without seeing them,
     * this accepts a value with a userinfo or a port only for the built-in {@code uri}, {@code uri-reference},
     * {@code iri} and {@code iri-reference} formats. For any other class, including a subclass of a built-in format,
     * such a value is rejected, as it was before IPvFuture hosts were supported; a subclass can override this to check
     * the parts itself.
     *
     * @param uri the uri, with the brackets of the host percent-encoded
     * @param userInfo the raw userinfo of the value, without the {@code "@"}, or null if it has none
     * @param host the IP-literal of the value, with the brackets, such as {@code [v1.fe80::a+en1]}
     * @param port the port of the value, without the {@code ":"}, which is {@code *DIGIT} and so may be empty, or
     *             null if it has none
     * @return true if matches
     */
    protected boolean validateIpFuture(URI uri, String userInfo, String host, String port) {
        return validate(uri) && (isBuiltIn() || (userInfo == null && port == null));
    }

    private boolean isBuiltIn() {
        Class<?> type = getClass();
        return type == UriFormat.class || type == UriReferenceFormat.class || type == IriFormat.class
                || type == IriReferenceFormat.class;
    }

    /**
     * Parses the value. An IPvFuture host, such as {@code [v1.fe80::a+en1]}, is replaced with the IPv6 address
     * {@code [::]} for parsing only, since {@link URI} throws on an IPvFuture, while the rest of the value is checked
     * the same way for both hosts.
     *
     * @throws URISyntaxException whose input is the value, and whose index points into the value
     */
    private URI parse(String value) throws URISyntaxException {
        Matcher matcher = IP_FUTURE_AUTHORITY.matcher(value);
        if (!matcher.lookingAt()) {
            return parseEncoded(value);
        }
        int start = matcher.start(3);
        int end = matcher.end(3);
        String placeholder = "[::]";
        try {
            return parseEncoded(value.substring(0, start) + placeholder + value.substring(end));
        } catch (URISyntaxException e) {
            int index = e.getIndex();
            if (index >= start + placeholder.length()) {
                index += end - start - placeholder.length();
            } else if (index > start) {
                index = start;
            }
            throw new URISyntaxException(value, e.getReason(), index);
        }
    }

    /**
     * Parses the value as it is. {@link URI} rejects any character for which {@link Character#isSpaceChar(int)} is
     * true, but the non-ASCII ones, such as U+00A0, U+2028 and U+3000, are RFC 3987 {@code ucschar}, so an IRI
     * format percent-encodes them first. None of them is a bidirectional formatting character.
     *
     * @throws URISyntaxException whose input is the value, and whose index points into the value
     */
    private URI parseEncoded(String value) throws URISyntaxException {
        String encoded = isInternationalized() ? encodeSpaceChars(value) : value;
        try {
            return new URI(encoded);
        } catch (URISyntaxException e) {
            // Since JDK 25 the input of the exception can be trimmed, or empty, depending on the
            // jdk.includeInExceptions security property, so pass on the value as it is
            int index = encoded == value ? e.getIndex() : originalIndex(value, e.getIndex());
            throw new URISyntaxException(value, e.getReason(), index);
        }
    }

    /**
     * Determines if {@link #encodeSpaceChars(String)} percent-encodes the code point.
     */
    private static boolean isEncoded(int cp) {
        return cp >= 0x80 && Character.isSpaceChar(cp);
    }

    /**
     * Maps an index into {@code encodeSpaceChars(value)} back to the index of the same character in the value.
     */
    private static int originalIndex(String value, int encodedIndex) {
        if (encodedIndex < 0) {
            return encodedIndex;
        }
        int encoded = 0;
        int i = 0;
        while (i < value.length()) {
            int cp = value.codePointAt(i);
            int next = i + Character.charCount(cp);
            encoded += isEncoded(cp)
                    ? 3 * value.substring(i, next).getBytes(StandardCharsets.UTF_8).length
                    : next - i;
            if (encodedIndex < encoded) {
                return i;
            }
            i = next;
        }
        return value.length();
    }

    private static String encodeSpaceChars(String value) {
        StringBuilder result = null;
        int i = 0;
        while (i < value.length()) {
            int cp = value.codePointAt(i);
            int next = i + Character.charCount(cp);
            if (isEncoded(cp)) {
                if (result == null) {
                    result = new StringBuilder(value.length() + 16).append(value, 0, i);
                }
                for (byte b : value.substring(i, next).getBytes(StandardCharsets.UTF_8)) {
                    result.append('%').append(HEX[(b >> 4) & 0xF]).append(HEX[b & 0xF]);
                }
            } else if (result != null) {
                result.append(value, i, next);
            }
            i = next;
        }
        return result == null ? value : result.toString();
    }

    private boolean check(URI uri) {
        return isWellFormed(uri) && validate(uri);
    }

    private boolean isWellFormed(URI uri) {
        return !containsMisplacedBracket(uri) && !(isInternationalized() && containsNonIriCharacter(uri.toString()));
    }

    /**
     * Determines if a value that {@link URI} cannot parse still matches the format: {@code scheme ":" "//"},
     * {@code "//"} or {@code scheme ":" [ "#" fragment ]}. Such a value is checked with {@link #validate(URI)} as if
     * its empty path were {@code "/"}, so {@code //} is rejected by a format that requires an absolute URI, and a
     * subclass that requires a certain scheme rejects {@code http://} for another scheme.
     *
     * @param e the URISyntaxException, whose input is the value
     * @return false if it does not match
     */
    protected boolean handleException(URISyntaxException e) {
        String value = e.getInput();
        if (!VALID.matcher(value).matches()) {
            return false;
        }
        // the empty path ends at the fragment, since "#" cannot be part of a scheme
        int hash = value.indexOf('#');
        int end = hash == -1 ? value.length() : hash;
        try {
            URI uri = parse(value.substring(0, end) + "/" + value.substring(end));
            return check(uri);
        } catch (URISyntaxException invalid) {
            // for example, a fragment with a character that is not allowed
            return false;
        }
    }

    /**
     * Determines if the uri contains {@code "["} or {@code "]"} outside an IP-literal. RFC 3986 allows them only
     * around an IP-literal in the authority, but {@link URI} also accepts them in the query, the fragment and an opaque
     * scheme-specific part, such as {@code urn:a[b}. It rejects them in a path. A subclass that accepts them, for
     * example in a query such as {@code ?tags[]=a}, can override this to return false.
     *
     * @param uri the uri
     * @return true if the uri contains one
     */
    protected boolean containsMisplacedBracket(URI uri) {
        return containsBracket(uri.isOpaque() ? uri.getRawSchemeSpecificPart() : uri.getRawQuery())
                || containsBracket(uri.getRawFragment());
    }

    private static boolean containsBracket(String value) {
        return value != null && (value.indexOf('[') != -1 || value.indexOf(']') != -1);
    }

    /**
     * Determines if the value may contain the non-ASCII characters RFC 3987 allows in an IRI: {@code ucschar}, and
     * {@code iprivate} in the query. Other non-ASCII characters are then rejected anywhere in the value. Non-ASCII
     * space characters, such as U+00A0, are percent-encoded before parsing, since {@link URI} cannot parse them, so
     * {@link #validate(URI)} receives the path {@code /a%C2%A0b} for {@code http://x/a\u00A0b}.
     * {@link AbstractRFC3987Format} returns true.
     *
     * @return true for the IRI formats
     */
    protected boolean isInternationalized() {
        return false;
    }

    /**
     * Checks the authority against RFC 3986 section 3.2:
     * {@code authority = [ userinfo "@" ] host [ ":" port ]}.
     * <p>
     * {@link URI} falls back to a registry-based authority when it cannot parse the authority as a server, and then
     * checks neither the port, the userinfo nor the host. A registry-based authority such as {@code a_b.example} is
     * still a valid reg-name, so {@link URI#parseServerAuthority()} cannot be used instead.
     *
     * @param authority the raw authority
     * @return true if the authority is valid
     */
    private boolean isValidAuthority(String authority) {
        String hostAndPort = authority;
        int at = authority.indexOf('@');
        if (at != -1) {
            // userinfo = *( unreserved / pct-encoded / sub-delims / ":" ), so it cannot contain another "@"
            if (authority.indexOf('@', at + 1) != -1 || !isValid(authority.substring(0, at), true)) {
                return false;
            }
            hostAndPort = authority.substring(at + 1);
        }
        if (hostAndPort.startsWith("[")) {
            // java.net.URI returns a bracketed host only after parsing the authority as a server, which guarantees
            // "[" IPv6address "]" [ ":" *DIGIT ]; an IPvFuture was replaced with an IPv6 address before parsing.
            // RFC 3986 has no zone id, and its dec-octet has no leading zeros, as in the ipv6 format.
            int end = hostAndPort.indexOf(']');
            return end > 0 && IPv6Format.isValid(hostAndPort.substring(1, end));
        }
        // A reg-name or an IPv4address cannot contain ":", so the first ":" starts the port; an IPv6 address without
        // brackets leaves a port that is not a number
        int colon = hostAndPort.indexOf(':');
        String host = colon == -1 ? hostAndPort : hostAndPort.substring(0, colon);
        if (!isValid(host, false)) {
            return false;
        }
        // port = *DIGIT
        return colon == -1 || hostAndPort.chars().skip(colon + 1).allMatch(ch -> ch >= '0' && ch <= '9');
    }

    /**
     * Checks a userinfo or a reg-name: {@code *( unreserved / pct-encoded / sub-delims )}, with {@code ":"} in a
     * userinfo, and {@code ucschar} in an IRI.
     */
    private boolean isValid(String value, boolean colonAllowed) {
        int i = 0;
        while (i < value.length()) {
            int cp = value.codePointAt(i);
            if (cp == '%') {
                if (i + 2 >= value.length() || !isHexDigit(value.charAt(i + 1)) || !isHexDigit(value.charAt(i + 2))) {
                    return false;
                }
                i += 3;
                continue;
            }
            if (!(isUnreserved(cp) || isSubDelim(cp) || (colonAllowed && cp == ':')
                    || (isInternationalized() && isUcschar(cp)))) {
                return false;
            }
            i += Character.charCount(cp);
        }
        return true;
    }

    private static boolean isUnreserved(int cp) {
        return (cp >= 'A' && cp <= 'Z') || (cp >= 'a' && cp <= 'z') || (cp >= '0' && cp <= '9') || cp == '-'
                || cp == '.' || cp == '_' || cp == '~';
    }

    private static boolean isSubDelim(int cp) {
        return "!$&'()*+,;=".indexOf(cp) != -1;
    }

    private static boolean isHexDigit(char ch) {
        return (ch >= '0' && ch <= '9') || (ch >= 'A' && ch <= 'F') || (ch >= 'a' && ch <= 'f');
    }

    /**
     * Determines if the value contains a bidirectional formatting character: the ones RFC 3987 section 4.1 forbids in
     * an IRI (LRM, RLM, LRE, RLE, PDF, LRO and RLO), and the ones Unicode added later that can reorder the displayed
     * text the same way (ALM and the isolates LRI, RLI, FSI and PDI). {@link AbstractRFC3987Format} rejects such
     * values; a subclass of this class for another IRI-like format can call this from its {@link #validate(URI)}.
     *
     * @param value the value
     * @return true if the value contains one
     */
    protected static boolean containsBidiFormatting(String value) {
        for (int i = 0; i < value.length(); i++) {
            char ch = value.charAt(i);
            if (ch == '\u061C' || ch == '\u200E' || ch == '\u200F' || (ch >= '\u202A' && ch <= '\u202E')
                    || (ch >= '\u2066' && ch <= '\u2069')) {
                return true;
            }
        }
        return false;
    }

    /**
     * Determines if the value contains a non-ASCII character that RFC 3987 does not allow: one that is not
     * {@code ucschar}, or {@code iprivate} outside the query. {@link URI} accepts any character that is not a control
     * or a space, including private-use characters, noncharacters such as U+FDD0 and U+FFFE, and lone surrogates.
     */
    private static boolean containsNonIriCharacter(String value) {
        // the query starts at the first "?" and ends at the first "#", since neither can occur before it
        boolean query = false;
        boolean fragment = false;
        int i = 0;
        while (i < value.length()) {
            int cp = value.codePointAt(i);
            if (cp == '#' && !fragment) {
                fragment = true;
                query = false;
            } else if (cp == '?' && !fragment) {
                query = true;
            } else if (cp >= 0x80 && !isUcschar(cp) && !(query && isIprivate(cp))) {
                return true;
            }
            i += Character.charCount(cp);
        }
        return false;
    }

    /**
     * RFC 3987 {@code iprivate}, which is allowed only in the query.
     */
    private static boolean isIprivate(int cp) {
        return (cp >= 0xE000 && cp <= 0xF8FF) || (cp >= 0xF0000 && cp <= 0xFFFFD) || (cp >= 0x100000 && cp <= 0x10FFFD);
    }

    /**
     * RFC 3987 {@code ucschar}.
     */
    private static boolean isUcschar(int cp) {
        if (cp < 0x10000) {
            return (cp >= 0xA0 && cp <= 0xD7FF) || (cp >= 0xF900 && cp <= 0xFDCF) || (cp >= 0xFDF0 && cp <= 0xFFEF);
        }
        // %x10000-1FFFD / %x20000-2FFFD / ... / %xD0000-DFFFD / %xE1000-EFFFD
        return cp <= 0xEFFFD && (cp & 0xFFFF) <= 0xFFFD && !(cp >= 0xE0000 && cp < 0xE1000);
    }
}
