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

    @Override
    public boolean matches(String value, RegexStepBudget budget) {
        if (budget == null) {
            return matches(value);
        }
        // Charging each charAt read bounds the backtracking work that reads
        // input, and the budget throws once exhausted. This is not a hard
        // bound on match time: the JDK matcher does not read a character on
        // every step, and backtracking that only branches at the end of the
        // input (for example many optional groups before a failing
        // lookahead) reaches no CharSequence method at all, so it cannot be
        // charged from here. See ExecutionConfig.maxRegexSteps.
        return this.pattern.matcher(new BudgetedCharSequence(value, budget)).find();
    }

    private static final class BudgetedCharSequence implements CharSequence {
        private final CharSequence value;
        private final RegexStepBudget budget;

        private BudgetedCharSequence(CharSequence value, RegexStepBudget budget) {
            this.value = value;
            this.budget = budget;
        }

        @Override
        public int length() {
            return value.length();
        }

        @Override
        public char charAt(int index) {
            budget.consume();
            return value.charAt(index);
        }

        @Override
        public CharSequence subSequence(int start, int end) {
            return new BudgetedCharSequence(value.subSequence(start, end), budget);
        }

        @Override
        public String toString() {
            return value.toString();
        }
    }
}
