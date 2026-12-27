package com.networknt.schema.format;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.networknt.org.apache.commons.validator.routines.EmailValidator;
import com.networknt.org.apache.commons.validator.routines.InetAddressValidator;

/**
 * Validates email address literals using RFC 5321 section 4.1.3 with one restriction.
 * For compatibility with {@link InetAddressValidator}, IPv4 octets with leading
 * zeros are rejected both in IPv4 literals and in the IPv4 tail of an IPv6 literal.
 */
class IPv6AwareEmailValidator extends EmailValidator {
    private static final long serialVersionUID = 1L;
    // CASE_INSENSITIVE without UNICODE_CASE folds ASCII letters only, both in the tag and in hex digits.
    private static final Pattern IPV6_LITERAL = Pattern.compile("\\[IPv6:([0-9a-f:.]+)\\]", Pattern.CASE_INSENSITIVE);

    /**
     * Creates a new IPv6AwareEmailValidator.
     *
     * @param allowLocal Should local addresses be considered valid?
     * @param allowTld Should TLDs be allowed?
     */
    public IPv6AwareEmailValidator(final boolean allowLocal, final boolean allowTld) {
        super(allowLocal, allowTld);
    }

    @Override
    protected boolean isValidDomain(String domain) {
        if (!domain.startsWith("[")) {
            return super.isValidDomain(domain);
        }
        if (!domain.endsWith("]")) {
            return false;
        }
        InetAddressValidator validator = InetAddressValidator.getInstance();
        Matcher literal = IPV6_LITERAL.matcher(domain);
        if (!literal.matches()) {
            return validator.isValidInet4Address(domain.substring(1, domain.length() - 1));
        }
        String address = literal.group(1);
        return validator.isValidInet6Address(address) && hasValidCompression(address);
    }

    private static boolean hasValidCompression(String address) {
        if (!address.contains("::")) {
            return true;
        }
        // RFC 5321 requires "::" to replace at least two groups. An IPv4 tail counts as two.
        int groups = 0;
        for (String group : address.split(":")) {
            if (!group.isEmpty()) {
                groups += group.contains(".") ? 2 : 1;
            }
        }
        return groups <= 6;
    }
}
