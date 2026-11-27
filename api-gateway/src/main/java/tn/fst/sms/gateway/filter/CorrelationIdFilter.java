package tn.fst.sms.gateway.filter;

import java.util.List;
import java.util.UUID;
import java.util.regex.Pattern;

import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;

import reactor.core.publisher.Mono;

/**
 * Makes sure every routed request carries an {@code X-Correlation-Id}, on the way to the downstream service
 * and on the way back to the client.
 *
 * <p>A client-supplied value is kept only if it matches {@code ^[A-Za-z0-9-]{1,64}$}, so clients cannot
 * inject arbitrary text into downstream logs. Anything else (absent, malformed, repeated header) is
 * replaced by a fresh UUID. Runs first, before every other global filter.
 *
 * <p>Being a {@link GlobalFilter}, it only sees requests that matched a route; a request that matches no
 * route (404) never reaches it and carries no correlation header.
 */
@Component
public class CorrelationIdFilter implements GlobalFilter, Ordered {

    public static final String HEADER = "X-Correlation-Id";

    /** Same as {@code ^[A-Za-z0-9-]{1,64}$}; {@code Matcher.matches()} already anchors both ends. */
    private static final Pattern VALID = Pattern.compile("[A-Za-z0-9-]{1,64}");

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        String correlationId = resolve(exchange.getRequest().getHeaders().getOrEmpty(HEADER));

        ServerHttpRequest request = exchange.getRequest().mutate()
                .headers(headers -> headers.set(HEADER, correlationId))
                .build();
        exchange.getResponse().getHeaders().set(HEADER, correlationId);

        return chain.filter(exchange.mutate().request(request).build());
    }

    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE;
    }

    static String resolve(List<String> incoming) {
        if (incoming.size() == 1 && VALID.matcher(incoming.get(0)).matches()) {
            return incoming.get(0);
        }
        return UUID.randomUUID().toString();
    }
}
