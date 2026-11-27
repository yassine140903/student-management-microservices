package tn.fst.sms.gateway.filter;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.Test;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.core.Ordered;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.web.server.ServerWebExchange;

import reactor.core.publisher.Mono;

class CorrelationIdFilterTest {

    private static final String HEADER = CorrelationIdFilter.HEADER;

    private final CorrelationIdFilter filter = new CorrelationIdFilter();

    /** What the downstream chain saw, so the test can inspect the forwarded request. */
    private final AtomicReference<ServerWebExchange> forwarded = new AtomicReference<>();

    private final GatewayFilterChain chain = exchange -> {
        forwarded.set(exchange);
        return Mono.empty();
    };

    private MockServerWebExchange exchangeWith(String... headerValues) {
        MockServerHttpRequest.BaseBuilder<?> request = MockServerHttpRequest.get("/api/students");
        if (headerValues.length > 0) {
            request.header(HEADER, headerValues);
        }
        return MockServerWebExchange.from(request);
    }

    private void run(MockServerWebExchange exchange) {
        filter.filter(exchange, chain).block();
    }

    private String forwardedId() {
        return forwarded.get().getRequest().getHeaders().getFirst(HEADER);
    }

    private static void assertIsUuid(String value) {
        assertThat(value).isNotNull();
        assertThat(UUID.fromString(value).toString()).isEqualTo(value);
    }

    @Test
    void validHeaderIsKeptOnRequestAndResponse() {
        MockServerWebExchange exchange = exchangeWith("abc-123-DEF");

        run(exchange);

        assertThat(forwardedId()).isEqualTo("abc-123-DEF");
        assertThat(exchange.getResponse().getHeaders().getFirst(HEADER)).isEqualTo("abc-123-DEF");
    }

    @Test
    void headerOfExactly64CharactersIsKept() {
        String id = "a".repeat(64);
        MockServerWebExchange exchange = exchangeWith(id);

        run(exchange);

        assertThat(forwardedId()).isEqualTo(id);
        assertThat(exchange.getResponse().getHeaders().getFirst(HEADER)).isEqualTo(id);
    }

    @Test
    void missingHeaderIsGeneratedAsUuid() {
        MockServerWebExchange exchange = exchangeWith();

        run(exchange);

        assertIsUuid(forwardedId());
        assertThat(exchange.getResponse().getHeaders().getFirst(HEADER)).isEqualTo(forwardedId());
    }

    @Test
    void generatedIdsDifferBetweenRequests() {
        run(exchangeWith());
        String first = forwardedId();
        run(exchangeWith());

        assertThat(forwardedId()).isNotEqualTo(first);
    }

    @Test
    void invalidHeadersAreReplacedByUuid() {
        String[] invalid = {
                "has space",
                "semi;colon",
                "under_score",
                "a".repeat(65),
                "<script>alert(1)</script>",
                "café",
                "   "
        };
        for (String value : invalid) {
            MockServerWebExchange exchange = exchangeWith(value);

            run(exchange);

            assertThat(forwardedId()).as("forwarded id for '%s'", value).isNotEqualTo(value);
            assertIsUuid(forwardedId());
            assertThat(exchange.getResponse().getHeaders().getFirst(HEADER)).isEqualTo(forwardedId());
        }
    }

    @Test
    void repeatedHeaderIsReplacedByOneUuid() {
        MockServerWebExchange exchange = exchangeWith("first-id", "second-id");

        run(exchange);

        assertIsUuid(forwardedId());
        assertThat(forwarded.get().getRequest().getHeaders().get(HEADER)).hasSize(1);
        assertThat(exchange.getResponse().getHeaders().get(HEADER)).containsExactly(forwardedId());
    }

    @Test
    void runsBeforeEveryOtherGlobalFilter() {
        assertThat(filter.getOrder()).isEqualTo(Ordered.HIGHEST_PRECEDENCE);
    }
}
