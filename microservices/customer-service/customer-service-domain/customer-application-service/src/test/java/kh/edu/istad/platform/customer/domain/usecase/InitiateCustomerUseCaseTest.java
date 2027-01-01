package kh.edu.istad.platform.customer.domain.usecase;

import kh.edu.istad.platform.customer.domain.dto.InitiateCustomerCommand;
import kh.edu.istad.platform.customer.domain.entity.Customer;
import kh.edu.istad.platform.customer.domain.event.CustomerInitiatedEvent;
import kh.edu.istad.platform.customer.domain.port.out.CustomerRepository;
import kh.edu.istad.platform.customer.domain.service.CustomerDomainService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Mono;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class InitiateCustomerUseCaseTest {

    private CustomerDomainService customerDomainService;
    private CustomerRepository customerRepository;
    private InitiateCustomerUseCase useCase;

    @BeforeEach
    void setUp() {
        customerDomainService = mock(CustomerDomainService.class);
        customerRepository = mock(CustomerRepository.class);

        useCase = new InitiateCustomerUseCase(
                customerDomainService,
                customerRepository
        );
    }

    @Test
    void shouldCreateCustomerWithIamUserId() {

        UUID iamUserId = UUID.randomUUID();

        var command = new InitiateCustomerCommand(
                "test_customer",
                "Test",
                "Customer",
                "test@example.com",
                "012345678",
                iamUserId
        );

        when(customerDomainService.initiateCustomer(any(Customer.class)))
                .thenAnswer(invocation -> {
                    Customer customer = invocation.getArgument(0);

                    customer.initiateCustomer();

                    CustomerInitiatedEvent event =
                            mock(CustomerInitiatedEvent.class);

                    when(event.getCustomer()).thenReturn(customer);

                    return event;
                });

        when(customerRepository.save(any(Customer.class)))
                .thenAnswer(invocation ->
                        Mono.just(invocation.getArgument(0, Customer.class))
                );

        var result = useCase.execute(command).block();

        assertNotNull(result);

        verify(customerRepository).save(argThat(customer ->
                iamUserId.equals(customer.getIamUserId())
        ));
    }
}