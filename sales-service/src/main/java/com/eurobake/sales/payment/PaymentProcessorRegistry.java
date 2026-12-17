package com.eurobake.sales.payment;

import com.eurobake.common.error.BusinessException;
import org.springframework.stereotype.Component;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/** Looks up the {@link PaymentProcessor} strategy for a tender. Every processor bean registers itself. */
@Component
public class PaymentProcessorRegistry {

    private final Map<PaymentMethod, PaymentProcessor> processors = new EnumMap<>(PaymentMethod.class);

    public PaymentProcessorRegistry(List<PaymentProcessor> available) {
        for (PaymentProcessor processor : available) {
            if (processors.putIfAbsent(processor.method(), processor) != null) {
                throw new IllegalStateException("Two processors registered for " + processor.method());
            }
        }
    }

    public PaymentProcessor forMethod(PaymentMethod method) {
        PaymentProcessor processor = processors.get(method);
        if (processor == null) {
            throw BusinessException.badRequest("UNSUPPORTED_METHOD", method + " payments are not accepted.");
        }
        return processor;
    }
}
