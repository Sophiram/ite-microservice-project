package kh.edu.istad.platform.customer.domain.usecase;

import kh.edu.istad.common.domain.valueobject.CustomerId;
import kh.edu.istad.platform.customer.domain.entity.Customer;
import kh.edu.istad.platform.customer.domain.exception.CustomerNotFoundException;
import kh.edu.istad.platform.customer.domain.port.out.CustomerRepository;
import kh.edu.istad.platform.customer.domain.valueobject.CustomerStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class QueryCustomerUseCaseTest {

    private CustomerRepository customerRepository;
    private QueryCustomerUseCase useCase;

    @BeforeEach
    void setUp() {
        customerRepository = mock(CustomerRepository.class);
        useCase = new QueryCustomerUseCase(customerRepository);
    }

    @Test
    void shouldFindActiveCustomerByIamUserId() {

        UUID iamUserId = UUID.randomUUID();
        UUID customerId = UUID.randomUUID();

        Customer customer = Customer.Builder.builder()
                .id(new CustomerId(customerId))
                .iamUserId(iamUserId)
                .username("test_customer")
                .status(CustomerStatus.ACTIVE)
                .build();

        when(customerRepository.findByIamUserId(iamUserId))
                .thenReturn(Mono.just(customer));

        StepVerifier.create(useCase.findByIamUserId(iamUserId))
                .assertNext(result -> {
                    assertEquals(customerId, result.customerId());
                    assertEquals("test_customer", result.username());
                })
                .verifyComplete();
    }

    @Test
    void rejectsActiveProfileLinkedToAnotherIamUser() {
        var subject = UUID.randomUUID();
        var foreign = Customer.Builder.builder()
                .iamUserId(UUID.randomUUID())
                .status(CustomerStatus.ACTIVE)
                .build();
        when(customerRepository.findByIamUserId(subject)).thenReturn(Mono.just(foreign));

        StepVerifier.create(useCase.findByIamUserId(subject))
                .expectError(CustomerNotFoundException.class)
                .verify();
    }

    @Test
    void shouldRejectInactiveCustomer() {

        UUID iamUserId = UUID.randomUUID();

        Customer customer = Customer.Builder.builder()
                .iamUserId(iamUserId)
                .status(CustomerStatus.INACTIVE)
                .build();

        when(customerRepository.findByIamUserId(iamUserId))
                .thenReturn(Mono.just(customer));

        StepVerifier.create(useCase.findByIamUserId(iamUserId))
                .expectError(CustomerNotFoundException.class)
                .verify();
    }

    @Test
    void shouldRejectCustomerNotFound() {

        UUID iamUserId = UUID.randomUUID();

        when(customerRepository.findByIamUserId(iamUserId))
                .thenReturn(Mono.empty());

        StepVerifier.create(useCase.findByIamUserId(iamUserId))
                .expectError(CustomerNotFoundException.class)
                .verify();
    }
}
