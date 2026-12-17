package com.eurobake.common.persistence;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;
import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Keeps money at two decimal places when it is read back. Oracle returns NUMBER(14,2) values
 * without trailing zeros (5 instead of 5.00), which would leak into receipts, the ledger and
 * exports. Writing never rounds: a value with more decimals fails instead of losing centavos.
 */
@Converter
public class MoneyConverter implements AttributeConverter<BigDecimal, BigDecimal> {

    @Override
    public BigDecimal convertToDatabaseColumn(BigDecimal value) {
        return value == null ? null : value.setScale(2, RoundingMode.UNNECESSARY);
    }

    @Override
    public BigDecimal convertToEntityAttribute(BigDecimal value) {
        return value == null ? null : value.setScale(2, RoundingMode.UNNECESSARY);
    }
}
