import { environment } from '../../../environments/environment';

/** Result of one HTTP call made by a scenario: status, duration and the useful response headers. */
export interface CallResult {
  method: string;
  path: string;
  /** HTTP status, or 0 when the request never got an answer (network error / timeout). */
  status: number;
  ok: boolean;
  ms: number;
  text: string;
  json: unknown;
  /** `X-Instance-Id` set by the business services: which instance answered. */
  instance: string | null;
}

/** Business services that can be reached through the gateway's `/svc/<name>/...` technical routes. */
export type ServiceName = 'product-service' | 'supplier-service' | 'purchase-service';

export type ChaosMode = 'NONE' | 'LATENCY' | 'ERROR' | 'BAD_RESPONSE' | 'UNAVAILABLE';

export interface ChaosSnapshot {
  mode: ChaosMode;
  delayMs: number;
  misroute: boolean;
}

/**
 * Calls the API through the gateway with `fetch` rather than `HttpClient`: scenarios expect errors
 * (429, 503...) and must not trigger the app's global error notifications; they also need raw
 * status, timing and headers.
 */
export async function call(
  method: string,
  path: string,
  body?: unknown,
  timeoutMs = 60_000,
): Promise<CallResult> {
  const controller = new AbortController();
  const timer = setTimeout(() => controller.abort(), timeoutMs);
  const start = performance.now();
  try {
    const response = await fetch(`${environment.apiUrl}${path}`, {
      method,
      headers: body === undefined ? undefined : { 'Content-Type': 'application/json' },
      body: body === undefined ? undefined : JSON.stringify(body),
      signal: controller.signal,
      cache: 'no-store',
    });
    const text = await response.text();
    let json: unknown = null;
    try {
      json = text ? JSON.parse(text) : null;
    } catch {
      json = null;
    }
    return {
      method,
      path,
      status: response.status,
      ok: response.ok,
      ms: Math.round(performance.now() - start),
      text,
      json,
      instance: response.headers.get('X-Instance-Id'),
    };
  } catch (error) {
    return {
      method,
      path,
      status: 0,
      ok: false,
      ms: Math.round(performance.now() - start),
      text: error instanceof Error ? error.message : String(error),
      json: null,
      instance: null,
    };
  } finally {
    clearTimeout(timer);
  }
}

export const svc = (service: ServiceName, path: string) => `/svc/${service}${path}`;

export function setChaos(service: ServiceName, chaos: Partial<ChaosSnapshot>): Promise<CallResult> {
  return call('PUT', svc(service, '/chaos'), {
    mode: chaos.mode ?? 'NONE',
    delayMs: chaos.delayMs ?? 0,
    misroute: chaos.misroute ?? false,
  });
}

export function resetChaos(service: ServiceName): Promise<CallResult> {
  return call('DELETE', svc(service, '/chaos'));
}

/** Forces a purchase-service circuit breaker back to CLOSED (Resilience4j actuator write operation). */
export function closeCircuitBreaker(name: string): Promise<CallResult> {
  return call('POST', svc('purchase-service', `/actuator/circuitbreakers/${name}`), {
    updateState: 'CLOSE',
  });
}

export async function circuitBreakerState(name: string): Promise<string> {
  const result = await call('GET', svc('purchase-service', '/actuator/circuitbreakers'));
  const breakers = (result.json as { circuitBreakers?: Record<string, { state?: string }> } | null)
    ?.circuitBreakers;
  return breakers?.[name]?.state ?? (result.ok ? 'not used yet' : 'unknown');
}

export function today(): string {
  return new Date().toISOString().slice(0, 10);
}

/** First product id, creating a demo product when the catalogue is empty. */
export async function anyProductId(): Promise<number | null> {
  const list = await call('GET', '/produits');
  const products = Array.isArray(list.json) ? (list.json as { idProduit: number }[]) : [];
  if (products.length) {
    return products[0].idProduit;
  }
  const created = await call('POST', '/produits', {
    codeProduit: `SCN-${Date.now()}`,
    libelleProduit: 'Scenario product',
    prix: 25,
  });
  return (created.json as { idProduit?: number } | null)?.idProduit ?? null;
}

export function createInvoice(productId: number, quantity = 1): Promise<CallResult> {
  return call('POST', '/facture/add-facture', {
    dateCreationFacture: today(),
    archivee: false,
    detailsFacture: [{ qteCommandee: quantity, pourcentageRemise: 0, produit: { idProduit: productId } }],
  });
}

/** Archives an invoice a scenario created, so scenario data does not pile up as active invoices. */
export async function cancelInvoice(result: CallResult): Promise<void> {
  const id = (result.json as { idFacture?: number } | null)?.idFacture;
  if (id) {
    await call('PUT', `/facture/cancel-facture/${id}`);
  }
}

export const sleep = (ms: number) => new Promise<void>((resolve) => setTimeout(resolve, ms));

export function describe(result: CallResult): string {
  const status = result.status === 0 ? 'no answer' : String(result.status);
  return `${result.method} ${result.path} → ${status} (${result.ms} ms)`;
}

/** `detail` of an RFC 7807 problem body, or the first characters of the body. */
export function problemDetail(result: CallResult): string {
  const detail = (result.json as { detail?: string } | null)?.detail;
  return detail ?? result.text.slice(0, 160);
}
