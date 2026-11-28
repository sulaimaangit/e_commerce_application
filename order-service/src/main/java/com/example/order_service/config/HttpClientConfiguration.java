package com.example.order_service.config;

import com.example.order_service.client.InventoryClient;
import com.example.order_service.client.ProductCatalogClient;
import com.example.order_service.client.PaymentClient;
import com.example.order_service.security.ServiceJwtProvider;
import org.springframework.cloud.client.loadbalancer.LoadBalanced;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpHeaders;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.support.RestClientAdapter;
import org.springframework.web.service.invoker.HttpServiceProxyFactory;

@Configuration
public class HttpClientConfiguration {
    @Bean
    @Primary
    RestClient.Builder plainRestClientBuilder() {
        return RestClient.builder();
    }

    @Bean
    @LoadBalanced
    RestClient.Builder loadBalancedRestClientBuilder() {
        return RestClient.builder();
    }

    @Bean
    ProductCatalogClient productCatalogClient(@Qualifier("loadBalancedRestClientBuilder") RestClient.Builder restClientBuilder) {
        RestClient client = restClientBuilder.clone().baseUrl("http://product-service").build();
        return HttpServiceProxyFactory.builderFor(RestClientAdapter.create(client)).build()
                .createClient(ProductCatalogClient.class);
    }

    @Bean
    PaymentClient paymentClient(@Qualifier("loadBalancedRestClientBuilder") RestClient.Builder restClientBuilder,
            ServiceJwtProvider jwtProvider) {
        RestClient client = restClientBuilder.clone().baseUrl("http://payment-service")
                .requestInterceptor((request, body, execution) -> {
                    request.getHeaders().set(HttpHeaders.AUTHORIZATION, "Bearer " + jwtProvider.inventoryToken());
                    return execution.execute(request, body);
                }).build();
        return HttpServiceProxyFactory.builderFor(RestClientAdapter.create(client)).build()
                .createClient(PaymentClient.class);
    }

    @Bean
    InventoryClient inventoryClient(@Qualifier("loadBalancedRestClientBuilder") RestClient.Builder restClientBuilder,
            ServiceJwtProvider jwtProvider) {
        RestClient client = restClientBuilder.clone().baseUrl("http://inventory-service")
                .requestInterceptor((request, body, execution) -> {
                    request.getHeaders().set(HttpHeaders.AUTHORIZATION, "Bearer " + jwtProvider.inventoryToken());
                    return execution.execute(request, body);
                }).build();
        return HttpServiceProxyFactory.builderFor(RestClientAdapter.create(client)).build()
                .createClient(InventoryClient.class);
    }
}
