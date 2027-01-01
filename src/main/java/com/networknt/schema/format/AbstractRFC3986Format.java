package com.networknt.schema.format;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.networknt.schema.ExecutionContext;

/**
 * {@link Format} for RFC 3986 Uniform Resource Identifier (URI): Generic Syntax.
 */
public abstract class AbstractRFC3986Format implements Format {
    private static final Pattern VALID = Pattern.compile("([A-Za-z0-9+-\\.]*:)?//|[A-Za-z0-9+-\\.]+:");

    private static final String SCHEME = "[A-Za-z][A-Za-z0-9+.-]*:";

    /**
     * RFC 3986 section 3.2.2: an authority whose host is {@code IPvFuture = "v" 1*HEXDIG "." 1*( unreserved /
     * sub-delims / ":" )}, in brackets, after an optional userinfo, which cannot contain {@code "["}, {@code "]"} or
     * {@code "@"}. The third group is the IP-literal.
     */
    private static final Pattern IP_FUTURE_AUTHORITY = Pattern
            .compile("(" + SCHEME + ")?//([^/?#\\[\\]@]*@)?(\\[[vV][0-9A-Fa-f]+\\.[A-Za-z0-9._~!$&'()*+,;=:-]+\\])"
                    + "(?::([0-9]*))?(?=[/?#]|$)");

    @Override
    public final boolean matches(ExecutionContext executionContext, String value) {
        Matcher ipFuture = IP_FUTURE_AUTHORITY.matcher(value);
        if (ipFuture.lookingAt()) {
            return matchesIpFuture(value, ipFuture);
        }
        try {
            return validate(new URI(value));
        } catch (URISyntaxException e) {
            return handleException(e);
        }
    }

    private boolean matchesIpFuture(String value, Matcher matcher) {
        String host = matcher.group(3);
        int start = matcher.start(3);
        int end = matcher.end(3);
        URI uri;
        try {
            uri = new URI(value.substring(0, start) + "%5B" + host.substring(1, host.length() - 1)
                    + "%5D" + value.substring(end));
        } catch (URISyntaxException e) {
            // Each encoded bracket adds two characters. Report offsets in the original input.
            int index = e.getIndex();
            if (index >= end + 4) {
                index -= 4;
            } else if (index > start) {
                index = start;
            }
            return handleException(new URISyntaxException(value, e.getReason(), index));
        }
        // URI permits raw brackets in queries and fragments and treats the encoded
        // host as a registry-based authority, skipping the server userinfo checks.
        if (containsBracket(uri.getRawQuery()) || containsBracket(uri.getRawFragment())) {
            return false;
        }
        String userInfo = matcher.group(2);
        if (this instanceof IriFormat || this instanceof IriReferenceFormat) {
            if (containsNonIriCharacter(value) || containsBidiFormatting(value)) {
                return false;
            }
        } else if (userInfo != null && userInfo.chars().anyMatch(ch -> ch >= 0x80)) {
            return false;
        }
        return validateIpFuture(uri, userInfo == null ? null : userInfo.substring(0, userInfo.length() - 1),
                host, matcher.group(4));
    }

    private static boolean containsBracket(String value) {
        return value != null && (value.indexOf('[') != -1 || value.indexOf(']') != -1);
    }

    // RFC 3987 section 4.1 formatting characters, plus ALM and the directional isolates.
    // Check the raw IRI so percent-encoded characters remain valid.
    private static boolean containsBidiFormatting(String value) {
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
     * Determines if the uri matches the format.
     *
     * @param e the URISyntaxException
     * @return false if it does not match
     */
    protected boolean handleException(URISyntaxException e) {
	    return VALID.matcher(e.getInput()).matches();
    }
}
