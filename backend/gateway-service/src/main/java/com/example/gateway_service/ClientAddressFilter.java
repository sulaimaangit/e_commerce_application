package com.example.gateway_service;

import io.netty.util.NetUtil;
import java.util.HexFormat;
import java.util.List;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilter;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Mono;

/**
 * Decides, once, which address a request came from, and passes it on as {@value #HEADER}. The rate limits here and
 * the sign-in throttle in auth-service are only as good as this value, so a client must not be able to choose it:
 *
 * <ul>
 *   <li>{@value #HEADER} from outside is always replaced, never trusted;
 *   <li>of {@code X-Forwarded-For} only the <em>last</em> entry is used. That is the one the proxy directly in front
 *       of the gateway wrote (our nginx replaces the header altogether); everything before it is whatever the client
 *       sent.
 * </ul>
 */
@Component
@Order(-300)
public class ClientAddressFilter implements WebFilter {
    public static final String HEADER = "X-Client-Ip";
    private static final String UNKNOWN = "unknown";

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, WebFilterChain chain) {
        String address = resolve(exchange);
        return chain.filter(exchange.mutate()
                .request(request -> request.headers(headers -> headers.set(HEADER, address))).build());
    }

    /**
     * What to count requests by: the address, or for IPv6 its /64 network, because one IPv6 customer owns a whole /64
     * and could otherwise use a fresh address for every attempt.
     */
    static String rateLimitKey(ServerWebExchange exchange) {
        String address = exchange.getRequest().getHeaders().getFirst(HEADER);
        if (address == null) return UNKNOWN;
        byte[] bytes = NetUtil.createByteArrayFromIpAddressString(address);
        return bytes == null || bytes.length != 16 ? address : HexFormat.of().formatHex(bytes, 0, 8) + "/64";
    }

    private static String resolve(ServerWebExchange exchange) {
        HttpHeaders headers = exchange.getRequest().getHeaders();
        List<String> forwarded = headers.getOrEmpty("X-Forwarded-For");
        if (!forwarded.isEmpty()) {
            String last = forwarded.get(forwarded.size() - 1);
            last = last.substring(last.lastIndexOf(',') + 1).trim();
            if (NetUtil.isValidIpV4Address(last) || NetUtil.isValidIpV6Address(last)) return last;
        }
        var socket = exchange.getRequest().getRemoteAddress();
        return socket == null || socket.getAddress() == null ? UNKNOWN : socket.getAddress().getHostAddress();
    }
}
