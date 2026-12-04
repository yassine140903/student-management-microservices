import {
  CallResult,
  ServiceName,
  anyProductId,
  call,
  cancelInvoice,
  circuitBreakerState,
  closeCircuitBreaker,
  createInvoice,
  describe,
  problemDetail,
  resetChaos,
  setChaos,
  svc,
} from './scenario-api';
import { RunContext, Scenario, Tone } from './scenario-model';

const expect = (result: CallResult, wanted: (status: number) => boolean): Tone =>
  wanted(result.status) ? 'ok' : 'fail';
const is2xx = (status: number) => status >= 200 && status < 300;

async function productOrFail(ctx: RunContext): Promise<number | null> {
  const id = await anyProductId();
  if (id === null) {
    ctx.step('No product available and none could be created', 'fail');
  } else {
    ctx.step(`Using product #${id} for the invoice line`, 'info');
  }
  return id;
}

/** Counts how many instances answered, for the load-balancing bars. */
function countBy(values: string[]): { label: string; value: number }[] {
  const counts = new Map<string, number>();
  values.forEach((v) => counts.set(v, (counts.get(v) ?? 0) + 1));
  return [...counts.entries()].map(([label, value]) => ({ label, value }));
}

/** Polls a service's health through the gateway; records every change on a timeline. */
async function watchHealth(
  ctx: RunContext,
  service: ServiceName,
  title: string,
  until: (seenDown: boolean, up: boolean) => boolean,
  maxSeconds: number,
): Promise<boolean> {
  const timeline: { at: string; label: string; tone: Tone }[] = [];
  let last = '';
  let seenDown = false;
  const deadline = Date.now() + maxSeconds * 1000;
  while (Date.now() < deadline && !ctx.stopped()) {
    const health = await call('GET', svc(service, '/actuator/health'), undefined, 4000);
    const status =
      (health.json as { status?: string } | null)?.status ??
      (health.status === 0 ? 'NO ANSWER' : `HTTP ${health.status}`);
    const up = status === 'UP';
    seenDown ||= !up;
    const label = `${service}: ${status}${health.instance ? ` (${health.instance})` : ''}`;
    if (label !== last) {
      timeline.push({ at: ctx.elapsed(), label, tone: up ? 'ok' : 'fail' });
      ctx.visual({ kind: 'timeline', title, items: [...timeline] });
      last = label;
    }
    if (until(seenDown, up)) {
      return true;
    }
    await ctx.sleep(1000);
  }
  return false;
}

export const SCENARIOS: Scenario[] = [
  {
    id: 'crud',
    concept: 'REST API via the gateway',
    title: 'CRUD through the API gateway',
    summary:
      'Creates, reads, updates and deletes a stock through http://…/api → API gateway → product-service.',
    expected: 'POST, GET, PUT, DELETE answer 2xx; reading the deleted stock answers 404.',
    async run(ctx) {
      const created = await call('POST', '/stocks', {
        libelleStock: `Scenario stock ${new Date().toLocaleTimeString()}`,
        qte: 10,
        qteMin: 2,
      });
      ctx.step(describe(created), expect(created, is2xx), 'Create');
      const id = (created.json as { idStock?: number } | null)?.idStock;
      if (!id) {
        return;
      }
      await ctx.sleep(300);
      const read = await call('GET', `/stocks/${id}`);
      ctx.step(describe(read), expect(read, is2xx), `Read: answered by ${read.instance ?? '?'}`);
      await ctx.sleep(300);
      const updated = await call('PUT', `/stocks/${id}`, {
        libelleStock: 'Scenario stock (updated)',
        qte: 20,
        qteMin: 2,
      });
      ctx.step(describe(updated), expect(updated, is2xx), 'Update: quantity 10 → 20');
      await ctx.sleep(300);
      const deleted = await call('DELETE', `/stocks/${id}`);
      ctx.step(describe(deleted), expect(deleted, is2xx), 'Delete');
      await ctx.sleep(300);
      const gone = await call('GET', `/stocks/${id}`);
      ctx.step(describe(gone), expect(gone, (s) => s === 404), problemDetail(gone));
    },
  },
  {
    id: 'feign',
    concept: 'Synchronous communication (OpenFeign)',
    title: 'Invoice creation calls product-service',
    summary:
      'purchase-service creates an invoice: it calls product-service with Feign (service name resolved by Eureka) to read the real price, then computes the amount.',
    expected: 'The invoice is created and its amount equals quantity × product price.',
    async run(ctx) {
      const productId = await productOrFail(ctx);
      if (productId === null) {
        return;
      }
      const product = await call('GET', `/produits/${productId}`);
      const price = (product.json as { prix?: number } | null)?.prix ?? 0;
      ctx.step(describe(product), expect(product, is2xx), `Price of product #${productId}: ${price}`);
      const invoice = await createInvoice(productId, 3);
      const amount = (invoice.json as { montantFacture?: number } | null)?.montantFacture;
      ctx.step(describe(invoice), expect(invoice, is2xx), `Invoice amount: ${amount}`);
      ctx.step(
        `3 × ${price} = ${3 * price}`,
        amount !== undefined && Math.abs(amount - 3 * price) < 0.01 ? 'ok' : 'fail',
        'Amount computed by purchase-service with the price fetched from product-service',
      );
      await cancelInvoice(invoice);
      ctx.step('Clean-up: the test invoice was cancelled (archived)', 'info');
    },
  },
  {
    id: 'lb',
    concept: 'Load balancing (Spring Cloud LoadBalancer)',
    title: 'Two supplier-service instances share the traffic',
    summary:
      'supplier-service runs twice (supplier-1, supplier-2). 10 calls go through the gateway (lb://supplier-service), then purchase-service makes 10 Feign calls.',
    expected: 'Both bar charts show the calls spread over supplier-1 and supplier-2 (round robin).',
    async run(ctx) {
      const viaGateway: string[] = [];
      for (let i = 0; i < 10 && !ctx.stopped(); i++) {
        const r = await call('GET', svc('supplier-service', '/lb/whoami'));
        viaGateway.push(r.instance ?? `HTTP ${r.status}`);
        ctx.visual({ kind: 'bars', title: 'Gateway → supplier-service', items: countBy(viaGateway) });
      }
      ctx.step(`Gateway: ${viaGateway.join(' → ')}`, new Set(viaGateway).size > 1 ? 'ok' : 'warn');
      const feign = await call('GET', svc('purchase-service', '/lb/supplier-calls?n=10'));
      const answeredBy = ((feign.json as { answeredBy?: string[] } | null)?.answeredBy ?? []).map(
        (a) => a,
      );
      ctx.visual({
        kind: 'bars',
        title: 'purchase-service (Feign) → supplier-service',
        items: countBy(answeredBy),
      });
      ctx.step(
        `Feign: ${answeredBy.join(' → ') || describe(feign)}`,
        new Set(answeredBy).size > 1 ? 'ok' : 'warn',
      );
      if (new Set([...viaGateway, ...answeredBy]).size < 2) {
        ctx.step(
          'Only one instance answered: is supplier-service-2 running and registered in Eureka?',
          'warn',
        );
      }
    },
  },
  {
    id: 'ratelimit',
    concept: 'Resilience4j RateLimiter',
    title: '5 requests per second, then 429',
    summary: 'Sends 12 requests at the same time to GET /stocks, then one more after 1.2 s.',
    expected: '5 requests pass (green), 7 are refused with 429 (red); after the 1 s refresh a request passes again.',
    async run(ctx) {
      const burst = await Promise.all(Array.from({ length: 12 }, () => call('GET', '/stocks')));
      ctx.visual({
        kind: 'tiles',
        title: '12 simultaneous requests',
        items: burst.map((r, i) => ({
          label: `#${i + 1}: ${r.status}`,
          tone: r.status === 429 ? 'fail' : is2xx(r.status) ? 'ok' : 'warn',
        })),
      });
      const passed = burst.filter((r) => is2xx(r.status)).length;
      const limited = burst.filter((r) => r.status === 429).length;
      ctx.step(`${passed} passed, ${limited} refused with 429`, passed === 5 && limited === 7 ? 'ok' : 'warn');
      const sample = burst.find((r) => r.status === 429);
      if (sample) {
        ctx.step('429 body (RFC 7807)', 'info', problemDetail(sample));
      }
      await ctx.sleep(1200);
      const after = await call('GET', '/stocks');
      ctx.step(`After 1.2 s: ${describe(after)}`, expect(after, is2xx), 'The limit refreshes every second');
    },
  },
  {
    id: 'unavailable',
    concept: 'Failure 1: service unavailable',
    title: 'product-service unavailable → retry, fallback, degraded read',
    summary:
      'product-service answers 503 to every business call. purchase-service retries 3 times (500 ms apart), then its fallback answers.',
    expected:
      'Creating an invoice fails cleanly with 503 (never a fake success); listing invoices still works, flagged "degraded".',
    manual: {
      note: 'Same failure for real: stop the container instead of using the switch, run the scenario, then start it again.',
      commands: ['docker compose stop product-service', 'docker compose start product-service'],
    },
    async run(ctx) {
      const productId = await productOrFail(ctx);
      if (productId === null) {
        return;
      }
      await closeCircuitBreaker('productClient');
      const chaos = await setChaos('product-service', { mode: 'UNAVAILABLE' });
      ctx.step(`product-service switched to UNAVAILABLE (${chaos.status})`, expect(chaos, is2xx));
      try {
        const invoice = await createInvoice(productId);
        ctx.step(describe(invoice), expect(invoice, (s) => s === 503), problemDetail(invoice));
        ctx.step(
          `~${invoice.ms} ms: 3 attempts with 500 ms waits, then the fallback`,
          invoice.ms >= 900 ? 'ok' : 'warn',
        );
        const list = await call('GET', '/facture/retrieve-all-factures');
        const factures = Array.isArray(list.json) ? (list.json as { degraded?: boolean }[]) : [];
        const degraded = factures.filter((f) => f.degraded).length;
        ctx.step(
          describe(list),
          expect(list, is2xx),
          `${factures.length} invoices returned, ${degraded} flagged degraded (no product details)`,
        );
      } finally {
        await resetChaos('product-service');
        await closeCircuitBreaker('productClient');
        ctx.step('product-service back to normal, circuit breaker closed', 'info');
      }
    },
  },
  {
    id: 'latency',
    concept: 'Failure 2: latency > 5 s',
    title: 'product-service answers after 6 s → timeout',
    summary:
      'product-service waits 6 s before every business answer. Feign\'s read timeout is 5 s, so each attempt times out and is retried.',
    expected: 'After about 15 s (3 attempts, each cut at the 5 s read timeout) the invoice creation fails with 503.',
    async run(ctx) {
      const productId = await productOrFail(ctx);
      if (productId === null) {
        return;
      }
      await closeCircuitBreaker('productClient');
      await setChaos('product-service', { mode: 'LATENCY', delayMs: 6000 });
      ctx.step('product-service now answers after 6 000 ms', 'info');
      try {
        ctx.step('Creating an invoice… (about 15 s)', 'info');
        const invoice = await createInvoice(productId);
        ctx.step(describe(invoice), expect(invoice, (s) => s === 503), problemDetail(invoice));
        ctx.step(
          `Took ${(invoice.ms / 1000).toFixed(1)} s: the caller gave up at the 5 s timeout on each attempt`,
          invoice.ms >= 14_000 && invoice.ms < 25_000 ? 'ok' : 'warn',
        );
      } finally {
        await resetChaos('product-service');
        await closeCircuitBreaker('productClient');
        ctx.step('product-service back to normal', 'info');
      }
    },
  },
  {
    id: 'badresponse',
    concept: 'Failure 3: incorrect response',
    title: 'product-service returns an invalid payload',
    summary:
      'product-service answers 200 with a truncated JSON body. Feign cannot decode it; the circuit breaker counts it as a failure and the fallback answers.',
    expected: 'The raw call shows the broken body; invoice creation fails fast with 503 instead of using garbage data.',
    async run(ctx) {
      const productId = await productOrFail(ctx);
      if (productId === null) {
        return;
      }
      await closeCircuitBreaker('productClient');
      await setChaos('product-service', { mode: 'BAD_RESPONSE' });
      ctx.step('product-service now returns a broken JSON body', 'info');
      try {
        const raw = await call('GET', `/produits/${productId}`);
        ctx.step(describe(raw), raw.json === null ? 'ok' : 'warn', `Body: ${raw.text.slice(0, 60)}`);
        const invoice = await createInvoice(productId);
        ctx.step(describe(invoice), expect(invoice, (s) => s === 503), problemDetail(invoice));
      } finally {
        await resetChaos('product-service');
        await closeCircuitBreaker('productClient');
        ctx.step('product-service back to normal', 'info');
      }
    },
  },
  {
    id: 'misconfig',
    concept: 'Failure 4: network / URL misconfiguration',
    title: 'purchase-service calls a misspelled service name',
    summary:
      'purchase-service switches its Feign clients to "product-servce" (typo). Eureka knows no such service, so the load balancer has no instance to call.',
    expected: 'Invoice creation fails fast with 503; after switching back, the same request succeeds.',
    async run(ctx) {
      const productId = await productOrFail(ctx);
      if (productId === null) {
        return;
      }
      await closeCircuitBreaker('productClient');
      await setChaos('purchase-service', { misroute: true });
      ctx.step('purchase-service now uses the service name "product-servce"', 'info');
      try {
        const invoice = await createInvoice(productId);
        ctx.step(describe(invoice), expect(invoice, (s) => s === 503), problemDetail(invoice));
      } finally {
        await resetChaos('purchase-service');
        await closeCircuitBreaker('productClient');
      }
      ctx.step('Configuration fixed: back to "product-service"', 'info');
      const fixed = await createInvoice(productId);
      ctx.step(describe(fixed), expect(fixed, is2xx), 'Same request, now successful');
      await cancelInvoice(fixed);
    },
  },
  {
    id: 'database',
    concept: 'Failure 5: external dependency down (database)',
    title: 'MySQL stops, then comes back',
    summary:
      'The browser cannot stop a container: run the first command, start watching, then run the second one. The page follows product-service\'s health (it includes the database).',
    expected:
      'Health goes DOWN while MySQL is stopped, then back UP by itself after MySQL restarts (the connection pool reconnects; no service restart).',
    manual: {
      note: 'Type these in a terminal in backend/ while the page is watching:',
      commands: ['docker compose stop mysql', 'docker compose start mysql'],
    },
    async run(ctx) {
      ctx.step('Watching product-service health for up to 3 minutes…', 'info');
      const recovered = await watchHealth(
        ctx,
        'product-service',
        'product-service health (database included)',
        (seenDown, up) => seenDown && up,
        180,
      );
      ctx.step(
        recovered ? `Recovered on its own after the database came back (${ctx.elapsed()})` : 'Stopped watching',
        recovered ? 'ok' : 'warn',
      );
    },
  },
  {
    id: 'circuitbreaker',
    concept: 'Resilience4j CircuitBreaker',
    title: 'Circuit breaker: CLOSED → OPEN → HALF_OPEN → CLOSED',
    summary:
      'product-service fails every call. After ≥ 50 % failures over at least 5 calls the breaker opens: calls fail at once without reaching product-service. After 10 s it lets 3 trial calls through.',
    expected:
      'The state goes OPEN, the failing calls get much faster, then HALF_OPEN after 10 s, then CLOSED once product-service is healthy again.',
    async run(ctx) {
      const productId = await productOrFail(ctx);
      if (productId === null) {
        return;
      }
      const timeline: { at: string; label: string; tone: Tone }[] = [];
      const record = async (label: string) => {
        const state = await circuitBreakerState('productClient');
        timeline.push({
          at: ctx.elapsed(),
          label: `${label} → ${state}`,
          tone: state === 'CLOSED' ? 'ok' : state === 'OPEN' ? 'fail' : 'warn',
        });
        ctx.visual({ kind: 'timeline', title: 'productClient circuit breaker', items: [...timeline] });
        return state;
      };
      await closeCircuitBreaker('productClient');
      await record('Start');
      await setChaos('product-service', { mode: 'ERROR' });
      ctx.step('product-service now answers 500 to every call', 'info');
      try {
        for (let i = 1; i <= 4 && !ctx.stopped(); i++) {
          const invoice = await createInvoice(productId);
          await record(`Call ${i}: ${invoice.status} in ${invoice.ms} ms`);
        }
      } finally {
        await resetChaos('product-service');
      }
      ctx.step('product-service healthy again; waiting for HALF_OPEN (10 s in OPEN)…', 'info');
      for (let i = 0; i < 15 && !ctx.stopped(); i++) {
        await ctx.sleep(1000);
        if ((await circuitBreakerState('productClient')) === 'HALF_OPEN') {
          break;
        }
      }
      await record('After the wait');
      for (let i = 1; i <= 3 && !ctx.stopped(); i++) {
        const invoice = await createInvoice(productId);
        await record(`Trial call ${i}: ${invoice.status}`);
        await cancelInvoice(invoice);
      }
      const final = await circuitBreakerState('productClient');
      ctx.step(`Final state: ${final}`, final === 'CLOSED' ? 'ok' : 'warn');
    },
  },
  {
    id: 'recovery',
    concept: 'Recovery after a crash',
    title: 'product-service crashes and comes back on its own',
    summary:
      'Asks product-service to kill its own JVM (exit code 1), like a crash. Docker\'s restart policy (unless-stopped) restarts the container; it registers again in Eureka and the gateway routes to it.',
    expected: 'Health goes from UP to unreachable, then back to UP without anyone touching it (usually under a minute).',
    async run(ctx) {
      const crash = await call('POST', svc('product-service', '/chaos/crash'));
      ctx.step(describe(crash), expect(crash, (s) => s === 202), 'JVM exits with code 1 in 300 ms');
      const recovered = await watchHealth(
        ctx,
        'product-service',
        'product-service after the crash',
        (seenDown, up) => seenDown && up,
        240,
      );
      ctx.step(
        recovered ? `Back online on its own in ${ctx.elapsed()}` : 'Not back yet: check docker compose ps',
        recovered ? 'ok' : 'fail',
      );
    },
  },
  {
    id: 'cqrs',
    concept: 'CQRS with Axon',
    title: 'Command → event → projection → query',
    summary:
      'POST /cqrs/produits sends a CreateProductCommand to the ProductAggregate; the ProductCreatedEvent is stored in Axon Server; the projection (@EventHandler) writes the read model; GET runs a @QueryHandler.',
    expected: 'The command answers 202 with an id; the query finds the product (eventual consistency: it may take a moment).',
    async run(ctx) {
      const command = await call('POST', '/cqrs/produits', {
        codeProduit: `CQRS-${Date.now()}`,
        libelleProduit: 'Produit CQRS (scenario)',
        prix: 42,
      });
      const id = command.text.replace(/"/g, '');
      ctx.step(describe(command), expect(command, (s) => s === 202), `Aggregate id: ${id}`);
      if (!is2xx(command.status)) {
        return;
      }
      for (let i = 0; i < 10 && !ctx.stopped(); i++) {
        const query = await call('GET', `/cqrs/produits/${id}`);
        if (is2xx(query.status) && query.json) {
          ctx.step(describe(query), 'ok', `Read model: ${JSON.stringify(query.json)}`);
          ctx.step(`Projection updated within ${ctx.elapsed()}`, 'info', 'Event visible in the Axon Server dashboard (:8024)');
          return;
        }
        await ctx.sleep(300);
      }
      ctx.step('The projection did not return the product', 'fail');
    },
  },
];
