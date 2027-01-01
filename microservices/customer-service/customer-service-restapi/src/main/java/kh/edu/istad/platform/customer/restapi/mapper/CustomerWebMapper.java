package kh.edu.istad.platform.customer.restapi.mapper;

import kh.edu.istad.platform.customer.domain.dto.*;
import kh.edu.istad.platform.customer.domain.valueobject.Email;
import kh.edu.istad.platform.customer.domain.valueobject.PhoneNumber;
import kh.edu.istad.platform.customer.restapi.dto.*;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingConstants;

import java.util.UUID;

@Mapper(componentModel = MappingConstants.ComponentModel.SPRING)
public interface CustomerWebMapper {

    //  Request → Command

//    @Mapping(target = "iamUserId", ignore = true)
//    InitiateCustomerCommand toCommand(CustomerInitiateRequest request);

    default InitiateCustomerCommand toCommand(
            UUID iamUserId,
            String username,
            CustomerInitiateRequest request
    ) {
        return new InitiateCustomerCommand(
                username,
                request.familyName(),
                request.givenName(),
                request.email(),
                request.phoneNumber(),
                iamUserId
        );
    }

    default UpdateCustomerCommand toCommand(UUID customerId, CustomerUpdateRequest request) {
        return new UpdateCustomerCommand(customerId, request.familyName(), request.givenName());
    }

    default UpgradeSegmentCommand toCommand(UUID customerId, UpgradeSegmentRequest request) {
        return new UpgradeSegmentCommand(customerId, request.segment());
    }

    // ─── Value object helpers for MapStruct ──────────────────────────────────

    default Email toEmail(String email) {
        return email != null ? new Email(email) : null;
    }

    default PhoneNumber toPhoneNumber(String phone) {
        return phone != null ? new PhoneNumber(phone) : null;
    }

    // Domain → Response

    CustomerInitiateResponse toResponse(InitiateCustomerResult result);

    CustomerUpdateResponse toResponse(UpdateCustomerResult result);

    CustomerDeactivateResponse toResponse(DeactivateCustomerResult result);

    CustomerResponse toResponse(CustomerResult result);

    UpgradeSegmentResponse toResponse(UpgradeSegmentResult result);
}
