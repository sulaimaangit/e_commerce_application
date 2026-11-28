package com.example.cart_service.store;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.cart.store", havingValue = "redis")
public class RedisCartStore implements CartStore {
    private final StringRedisTemplate redis;

    @Override
    public Map<Long, Integer> getItems(String userSubject) {
        Map<Object, Object> raw = redis.opsForHash().entries(key(userSubject));
        Map<Long, Integer> result = new HashMap<>();
        raw.forEach((productId, quantity) -> result.put(Long.valueOf(productId.toString()),
                Integer.valueOf(quantity.toString())));
        return result;
    }

    @Override
    public void setQuantity(String userSubject, Long productId, int quantity) {
        redis.opsForHash().put(key(userSubject), productId.toString(), Integer.toString(quantity));
    }

    @Override
    public void removeItem(String userSubject, Long productId) {
        redis.opsForHash().delete(key(userSubject), productId.toString());
    }

    @Override
    public void clear(String userSubject) {
        redis.delete(key(userSubject));
    }

    private String key(String userSubject) {
        String encoded = Base64.getUrlEncoder().withoutPadding()
                .encodeToString(userSubject.getBytes(StandardCharsets.UTF_8));
        return "cart:user:" + encoded;
    }
}
