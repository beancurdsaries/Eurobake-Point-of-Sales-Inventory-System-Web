package com.eurobake.sales.payment;

import com.eurobake.common.error.BusinessException;
import org.springframework.http.HttpStatus;

import java.util.Map;

/** The tender was refused. Reported as 402 Payment Required with the gateway's decline code. */
public class PaymentDeclinedException extends BusinessException {

    public PaymentDeclinedException(String declineCode, String message) {
        super(HttpStatus.PAYMENT_REQUIRED, "PAYMENT_DECLINED", message, Map.of("declineCode", declineCode));
    }
}
