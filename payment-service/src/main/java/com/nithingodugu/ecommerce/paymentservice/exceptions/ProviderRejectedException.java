package com.nithingodugu.ecommerce.paymentservice.exceptions;

public class ProviderRejectedException extends RuntimeException {
    public ProviderRejectedException(String message) {
        super(message);
    }
}
