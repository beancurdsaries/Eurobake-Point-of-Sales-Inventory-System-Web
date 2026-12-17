package com.eurobake.sales.payment;

/** Card number checks that need no network: Luhn checksum, brand by prefix and masking. */
public final class CardNumbers {

    private CardNumbers() {
    }

    public static String digits(String number) {
        return number == null ? "" : number.replaceAll("[\\s-]", "");
    }

    public static boolean passesLuhn(String number) {
        String digits = digits(number);
        if (!digits.matches("\\d{12,19}")) {
            return false;
        }
        int sum = 0;
        boolean doubleIt = false;
        for (int i = digits.length() - 1; i >= 0; i--) {
            int d = digits.charAt(i) - '0';
            if (doubleIt) {
                d *= 2;
                if (d > 9) {
                    d -= 9;
                }
            }
            sum += d;
            doubleIt = !doubleIt;
        }
        return sum % 10 == 0;
    }

    public static String brand(String number) {
        String d = digits(number);
        if (d.startsWith("4")) {
            return "VISA";
        }
        if (d.length() >= 2 && (d.startsWith("34") || d.startsWith("37"))) {
            return "AMEX";
        }
        if (d.length() >= 4) {
            int two = Integer.parseInt(d.substring(0, 2));
            int four = Integer.parseInt(d.substring(0, 4));
            if ((two >= 51 && two <= 55) || (four >= 2221 && four <= 2720)) {
                return "MASTERCARD";
            }
            if (d.startsWith("35")) {
                return "JCB";
            }
        }
        return "CARD";
    }

    public static String lastFour(String number) {
        String d = digits(number);
        return d.length() < 4 ? "" : d.substring(d.length() - 4);
    }
}
