package com.teamon5.livepick.payment.domain;

public final class Won {
    public final long value;

    public Won(long value) {
        if (value < 0) throw new IllegalArgumentException("Invalid Won");
        this.value = value;
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof Won && value == ((Won) other).value;
    }

    @Override
    public int hashCode() {
        return Long.hashCode(value);
    }
}
