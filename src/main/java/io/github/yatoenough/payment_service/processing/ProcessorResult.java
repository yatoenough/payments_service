package io.github.yatoenough.payment_service.processing;

public record ProcessorResult(boolean approved, String failureReason) {

    public static ProcessorResult approve() {
        return new ProcessorResult(true, null);
    }

    public static ProcessorResult decline(String reason) {
        return new ProcessorResult(false, reason);
    }
}
