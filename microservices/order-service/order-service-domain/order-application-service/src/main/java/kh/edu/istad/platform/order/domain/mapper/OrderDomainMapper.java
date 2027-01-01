package kh.edu.istad.platform.order.domain.mapper;

import kh.edu.istad.common.domain.valueobject.*;
import kh.edu.istad.platform.order.domain.command.create.CreateOrderCommand;
import kh.edu.istad.platform.order.domain.entity.Business;
import kh.edu.istad.platform.order.domain.entity.Customer;
import kh.edu.istad.platform.order.domain.entity.Order;
import kh.edu.istad.platform.order.domain.entity.Product;
import kh.edu.istad.platform.order.domain.query.dto.CreateOrderResult;
import kh.edu.istad.platform.order.domain.valueobject.TrackingId;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

@Mapper(componentModel = "spring")
public interface OrderDomainMapper {

    CreateOrderResult toResult(Order order);

    @Mapping(target = "deliveryAddress", source = "address")
    Order toDomain(CreateOrderCommand createOrderCommand);

    default CustomerId toCustomerId(UUID id){
        return new CustomerId(id);
    }
    default OrderId toOrderId(UUID id){
        return new OrderId(id);
    }
    default BusinessId toBusinessId(UUID id){
        return new BusinessId(id);
    }
    default TrackingId toTrackingId(UUID id){
        return new TrackingId(id);
    }
    default Money toMoney(BigDecimal amount){
        return new Money(amount);
    }

    default UUID toUUID(BusinessId valueObject){
        return valueObject.value();
    }
    default UUID toUUID(CustomerId valueObject){
        return valueObject.value();
    }
    default UUID toUUID(TrackingId valueObject){
        return valueObject.value();
    }
    default UUID toUUID(OrderId valueObject){
        return valueObject.value();
    }

    default Business toBusiness(CreateOrderCommand createOrderCommand) {
        List<Product> products = createOrderCommand.items().stream()
                .map(item -> Product.builder()
                        .id(new ProductId(item.productId()))
                        .price(new Money(item.price()))
                        .build())
                .toList();
        return Business.builder()
                .id(new BusinessId(createOrderCommand.businessId()))
                .products(products)
                .build();
    }
}
