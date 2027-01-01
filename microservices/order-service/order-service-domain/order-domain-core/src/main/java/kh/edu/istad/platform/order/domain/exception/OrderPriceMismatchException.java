package kh.edu.istad.platform.order.domain.exception;

public final class OrderPriceMismatchException extends OrderDomainException {
    public OrderPriceMismatchException(String message) {
        super(message);
    }
}
