package kh.edu.istad.platform.order.domain.command.create;

public record CommandOrderAddress(
        String street,
        String postalCode,
        String city
) {
}
