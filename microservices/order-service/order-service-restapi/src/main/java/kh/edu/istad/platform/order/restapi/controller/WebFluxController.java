package kh.edu.istad.platform.order.restapi.controller;

import kh.edu.istad.platform.order.domain.query.QueryCustomerResult;
import kh.edu.istad.platform.order.domain.usecase.QueryCustomerUseCase;
import kh.edu.istad.platform.order.restapi.config.ServicePropConfig;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.context.config.annotation.RefreshScope;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.time.Duration;
import java.util.Map;

@RestController
@RefreshScope
@RequiredArgsConstructor
public class WebFluxController {

    private final QueryCustomerUseCase queryCustomerUseCase;
    private final ServicePropConfig servicePropConfig;

    @Value("${global.version}")
    private String globalVersion;

    @GetMapping("/consul/config")
    public Mono<Map<String, Object>> getConsulConfig(){
        return Mono.just(
                Map.of("message : ", servicePropConfig.getMessage(),
                        "env :" , servicePropConfig.getEnv(),
                        "version: ", servicePropConfig.getVersion(),
                        "baseUrl: ", servicePropConfig.getBaseUrl(),
                        "globalVersion: ", globalVersion
                )
        );
    }

    @GetMapping("/test-error")
    public Mono<String> testError() {
        return Mono.error(
                new ResponseStatusException(
                        HttpStatus.INTERNAL_SERVER_ERROR,
                        "Customer Service Internal Error"
                )
        );
    }

    @GetMapping("/customers")
    public Flux<QueryCustomerResult> getAllCustomers() {
        return queryCustomerUseCase.findAll();
    }

    @GetMapping("/flux")
    public Flux<String> getFluxData() {
        return Flux.just("A", "B", "C", "D", "E", "F", "G")
                .log()
                .delayElements(Duration.ofSeconds(1));
    }

    @GetMapping("/jwt")
    public Mono<Map<String, Object>> getJwt(
            @AuthenticationPrincipal Jwt jwt
    ) {
        String subject = jwt == null ? null : jwt.getSubject();

        if (subject == null) {
            return Mono.error(
                    new ResponseStatusException(
                            HttpStatus.UNAUTHORIZED,
                            "JWT subject is missing"
                    )
            );
        }

        return Mono.just(Map.of(
                "subject", subject
        ));
    }
}
