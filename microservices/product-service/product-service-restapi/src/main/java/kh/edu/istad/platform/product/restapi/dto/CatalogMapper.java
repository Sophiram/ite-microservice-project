package kh.edu.istad.platform.product.restapi.dto;

import java.util.Arrays;
import java.util.UUID;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;
import kh.edu.istad.platform.product.domain.dto.ProductResult;

@Component
public record CatalogMapper(Environment config) {
    public ProductResponse map(ProductResult product) {
        String base = "market.products." + product.id();
        var gallery = Arrays.stream(config.getProperty(base + ".gallery", "").split(","))
                .map(String::trim)
                .filter(path -> path.matches("/catalog/[a-zA-Z0-9_-]+[.](jpg|png|webp|avif)"))
                .distinct().limit(10).toList();
        var related = Arrays.stream(config.getProperty(base + ".related", "").split(","))
                .map(String::trim).filter(id -> id.matches("[0-9a-fA-F]{8}(-[0-9a-fA-F]{4}){3}-[0-9a-fA-F]{12}"))
                .map(UUID::fromString).filter(id -> !id.equals(product.id())).distinct().limit(6).toList();
        return ProductResponse.from(product, gallery, related);
    }
}
