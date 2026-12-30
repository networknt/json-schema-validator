package com.networknt.schema.format;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;

import com.networknt.schema.ExecutionContext;

/**
 * Format for date.
 */
public class DateFormat implements Format {
    @Override
    public boolean matches(ExecutionContext executionContext, String value) {
        return isValid(value);
    }

    /**
     * Checks a value against the RFC 3339 full-date grammar: a four-digit year, a two-digit
     * month and day, and a date that exists.
     *
     * @param value the date
     * @return true if the value is a valid full-date
     */
    static boolean isValid(String value) {
        return parse(value) != null;
    }

    /**
     * @return the full-date, or null if the value is not a valid full-date
     */
    static LocalDate parse(String value) {
        // ISO_LOCAL_DATE also accepts signed, extended years. RFC 3339 requires
        // exactly four year digits; LocalDate.parse checks the remaining grammar and calendar.
        if (value.length() != 10) {
            return null;
        }
        try {
            return LocalDate.parse(value);
        } catch (DateTimeParseException e) {
            return null;
        }
    }

    @Override
    public String getName() {
        return "date";
    }

    @Override
    public String getMessageKey() {
        return "format.date";
    }
}
