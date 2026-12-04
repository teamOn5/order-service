package com.teamon5.livepick.payment.domain;

public final class IdempotencyKey {
    public final String value;

    public IdempotencyKey(String value) {
        if (value == null || value.isBlank() || value.length() > 300) throw new IllegalArgumentException("Invalid IdempotencyKey");
        this.value = value;
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof IdempotencyKey && value.equals(((IdempotencyKey) other).value);
    }

    @Override
    public int hashCode() {
        return value.hashCode();
    }
}
