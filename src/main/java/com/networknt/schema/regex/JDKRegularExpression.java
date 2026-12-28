package com.networknt.schema.regex;

import java.util.regex.Pattern;

/**
 * JDK {@link RegularExpression}. 
 */
class JDKRegularExpression implements RegularExpression {
    private final Pattern pattern;

    JDKRegularExpression(String regex) {
        RegularExpressions.checkHexRangeSyntax(regex);
        this.pattern = Pattern.compile(RegularExpressions
                .replaceLongformCharacterProperties(RegularExpressions.replaceDollarAnchors(regex)));
    }

    @Override
    public boolean matches(String value) {
        /*
         * Note that the matches function is not used here as it implicitly adds anchors 
         */
        return this.pattern.matcher(value).find();
    }
}