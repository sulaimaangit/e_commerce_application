package com.example.order_service.config;

import com.example.order_service.client.ProductCatalogClient;
import org.springframework.cloud.client.loadbalancer.LoadBalanced;
import org.springframework.beans.factory.annotation.Qualifier;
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

    @Bean
    @LoadBalanced
    RestClient.Builder loadBalancedRestClientBuilder() {
        return RestClient.builder().requestFactory(requestFactory());
    }

    @Bean
    ProductCatalogClient productCatalogClient(@Qualifier("loadBalancedRestClientBuilder") RestClient.Builder restClientBuilder) {
        RestClient client = restClientBuilder.clone().baseUrl("http://catalog-service").build();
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
