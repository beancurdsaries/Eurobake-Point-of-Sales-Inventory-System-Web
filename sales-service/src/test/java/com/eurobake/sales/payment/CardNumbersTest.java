package com.eurobake.sales.payment;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.assertj.core.api.Assertions.assertThat;

class CardNumbersTest {

    @ParameterizedTest
    @CsvSource({
            "4242 4242 4242 4242, true, VISA",
            "5555-5555-5555-4444, true, MASTERCARD",
            "2223003122003222, true, MASTERCARD",
            "378282246310005, true, AMEX",
            "3530111333300000, true, JCB",
            "4242424242424241, false, VISA",
            "1234, false, CARD",
    })
    void checksLuhnAndBrand(String number, boolean valid, String brand) {
        assertThat(CardNumbers.passesLuhn(number)).isEqualTo(valid);
        assertThat(CardNumbers.brand(number)).isEqualTo(brand);
    }

    @ParameterizedTest
    @CsvSource({"4242 4242 4242 4242, 4242", "5555555555554444, 4444", "12, ''"})
    void keepsOnlyTheLastFourDigits(String number, String lastFour) {
        assertThat(CardNumbers.lastFour(number)).isEqualTo(lastFour);
    }
}
