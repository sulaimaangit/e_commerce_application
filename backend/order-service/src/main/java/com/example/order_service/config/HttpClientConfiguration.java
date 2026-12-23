package com.example.order_service.config;

import com.example.order_service.client.ProductCatalogClient;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.support.RestClientAdapter;
import org.springframework.web.service.invoker.HttpServiceProxyFactory;
import java.time.Duration;

@Configuration
public class HttpClientConfiguration {
    @Bean
    @Primary
    RestClient.Builder plainRestClientBuilder() {
        return RestClient.builder().requestFactory(requestFactory());
    }

    /**
     * catalog-service's address: its Compose service name locally, an internal DNS name (ECS service discovery
     * or an internal load balancer) on AWS.
     */
    @Bean
    ProductCatalogClient productCatalogClient(RestClient.Builder restClientBuilder,
            @Value("${app.catalog.base-url:http://localhost:8081}") String catalogBaseUrl) {
        RestClient client = restClientBuilder.clone().baseUrl(catalogBaseUrl).build();
        return HttpServiceProxyFactory.builderFor(RestClientAdapter.create(client)).build()
                .createClient(ProductCatalogClient.class);
    }

    private SimpleClientHttpRequestFactory requestFactory() {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(2));
        factory.setReadTimeout(Duration.ofSeconds(3));
        return factory;
    }
}
