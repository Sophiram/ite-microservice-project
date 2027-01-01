package kh.edu.istad.platform.gateway.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.gateway.route.RouteLocator;
import org.springframework.cloud.gateway.route.builder.RouteLocatorBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import reactor.core.publisher.Mono;
import tools.jackson.databind.node.ObjectNode;

import java.util.List;

@Configuration
public class GatewayRouteConfig {


    // Dynamic route config

    @Bean
    public RouteLocator routeLocator(RouteLocatorBuilder builder,
            @Value("${spring.security.oauth2.resourceserver.jwt.issuer-uri}") String issuer) {
        var routes = builder.routes();
        for (String service : List.of("product-service", "order-service", "customer-service", "business-service")) {
            String prefix = "/" + service;
            routes.route(service + "-openapi", r -> r.order(-100)
                    .path(prefix + "/v3/api-docs").and().method("GET")
                    .filters(f -> f.stripPrefix(1).tokenRelay()
                            .modifyResponseBody(ObjectNode.class, ObjectNode.class, (exchange, spec) -> {
                                if (spec != null && spec.has("openapi")) {
                                    // Resolve Try it out relative to the current Gateway origin.
                                    spec.putArray("servers").addObject().put("url", prefix);
                                    var components = spec.withObject("/components");
                                    components.withObject("/securitySchemes").putObject("gatewayBearer")
                                            .put("type", "http").put("scheme", "bearer").put("bearerFormat", "JWT");
                                    var flow = components.withObject("/securitySchemes").putObject("iamLogin")
                                            .put("type", "oauth2").putObject("flows").putObject("authorizationCode");
                                    flow.put("authorizationUrl", issuer + "/oauth2/authorize");
                                    flow.put("tokenUrl", issuer + "/oauth2/token");
                                    flow.putObject("scopes").put("openid", "Sign in").put("profile", "Profile")
                                            .put("customer.read", "Customer profile").put("orders.read", "Orders");
                                    if (!spec.has("security")) {
                                        var security = spec.putArray("security");
                                        security.addObject().putArray("iamLogin");
                                        security.addObject().putArray("gatewayBearer");
                                    }
                                }
                                return Mono.justOrEmpty(spec);
                            }))
                    .uri("lb://" + service));
        }
        return routes
                .route("nextjs", r -> r.order(Ordered.LOWEST_PRECEDENCE)
                        .path("/**")
                        .and()
                        .not(p -> p.path("/webjars/**", "/scalar/**", "/swagger-ui.html", "/swagger-ui/**", "/v3/api-docs/**", "/order-service/**", "/business-service/**", "/product-service/**", "/customer-service/**", "/my-order/**"))
                        .filters(f -> f.saveSession().tokenRelay())
                        .uri("http://localhost:3000"))
                .build();
    }


}
