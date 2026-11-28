package com.example.payment_service.config;

import com.example.payment_service.client.OrderPaymentClient;
import com.example.payment_service.client.OrderPaymentHttpClient;
import com.example.payment_service.security.ServiceJwtProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.cloud.client.loadbalancer.LoadBalanced;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpHeaders;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.support.RestClientAdapter;
import org.springframework.web.service.invoker.HttpServiceProxyFactory;

@Configuration
public class OrderClientConfiguration {
    @Bean @Primary RestClient.Builder plainRestClientBuilder() { return RestClient.builder(); }
    @Bean @LoadBalanced RestClient.Builder loadBalancedRestClientBuilder() { return RestClient.builder(); }
    @Bean OrderPaymentClient orderPaymentClient(
            @Qualifier("loadBalancedRestClientBuilder") RestClient.Builder builder, ServiceJwtProvider jwt) {
        RestClient client = builder.clone().baseUrl("http://order-service")
                .requestInterceptor((request, body, execution) -> {
                    request.getHeaders().set(HttpHeaders.AUTHORIZATION, "Bearer " + jwt.serviceToken());
                    return execution.execute(request, body);
                }).build();
        OrderPaymentHttpClient httpClient = HttpServiceProxyFactory.builderFor(RestClientAdapter.create(client)).build()
                .createClient(OrderPaymentHttpClient.class);
        return (orderId, succeeded, paymentId) -> httpClient.applyResult(orderId,
                new com.example.payment_service.client.PaymentResultRequest(succeeded, paymentId));
    }
}
