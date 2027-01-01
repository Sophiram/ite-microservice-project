package kh.edu.istad.platform.customer.domain.exception;

public final class CustomerAlreadyLinkedException extends CustomerDomainException {
    public CustomerAlreadyLinkedException() {
        super("A customer profile already exists for this account");
    }
}
