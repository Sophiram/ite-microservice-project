package kh.edu.istad.platform.order.domain.port.output.repository;

import kh.edu.istad.platform.order.domain.entity.Business;
import reactor.core.publisher.Mono;

import java.util.UUID;

public interface BusinessRepository {
    Mono<Business> findBusiness(Business business);
}
