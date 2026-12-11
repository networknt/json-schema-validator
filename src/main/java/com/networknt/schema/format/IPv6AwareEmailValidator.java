package com.networknt.schema.format;

import java.util.regex.Pattern;

import com.networknt.org.apache.commons.validator.routines.DomainValidator;
import com.networknt.org.apache.commons.validator.routines.EmailValidator;
import com.networknt.org.apache.commons.validator.routines.InetAddressValidator;

/**
 * This is an extension of the Apache Commons Validator that correctly
 * handles email addresses containing an IPv6 literal as the domain.
 * <p>
 * Apache's {@link EmailValidator} delegates validation of the domain to
 * its {@link DomainValidator}, which is not aware that it is validating
 * an email address, which has a peculiar way of representing an IPv6
 * literal.
 */
class IPv6AwareEmailValidator extends EmailValidator {
    private static final long serialVersionUID = 1L;
    // CASE_INSENSITIVE without UNICODE_CASE folds ASCII letters only, as RFC 5234 does, so a tag
    // with U+0130 or U+0131, such as "[İPv6:" or "[ıPv6:", is not treated as "IPv6:"
    private static final Pattern IPV6_TAG = Pattern.compile("\\[IPv6:", Pattern.CASE_INSENSITIVE);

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
        // The "IPv6:" tag is case-insensitive (RFC 5321 Section 4.1.3, RFC 5234 Section 2.3)
        if (IPV6_TAG.matcher(domain).lookingAt()) {
            // RFC 5321 requires an IPv6-addr after the tag. The inherited check accepts IPv4 too,
            // so "a@[ipv6:1.2.3.4]" would pass; check the address between the tag and "]" as IPv6 only.
            if (!domain.endsWith("]")) {
                return false;
            }
            return InetAddressValidator.getInstance()
                    .isValidInet6Address(domain.substring("[IPv6:".length(), domain.length() - 1));
        }
        return super.isValidDomain(domain);
    }

}