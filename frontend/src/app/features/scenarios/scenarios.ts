import {
  ChangeDetectionStrategy,
  Component,
  DestroyRef,
  OnInit,
  computed,
  inject,
  signal,
} from '@angular/core';
import { MatButton } from '@angular/material/button';
import { MatIcon } from '@angular/material/icon';
import { MatProgressBar } from '@angular/material/progress-bar';
import { MatTooltip } from '@angular/material/tooltip';
import { PageHeader } from '../../shared/components/page-header';
import {
  ChaosSnapshot,
  ServiceName,
  call,
  circuitBreakerState,
  closeCircuitBreaker,
  resetChaos,
  sleep,
  svc,
} from './scenario-api';
import { SCENARIOS } from './scenario-defs';
import { Scenario, Step, Tone, Visual } from './scenario-model';

interface ScenarioRun {
  running: boolean;
  steps: Step[];
  visuals: Visual[];
  verdict: Tone | null;
  startedAt: number;
}

interface ServiceStatus {
  name: string;
  status: string;
  instance: string | null;
  chaos: string | null;
}

const EMPTY_RUN: ScenarioRun = {
  running: false,
  steps: [],
  visuals: [],
  verdict: null,
  startedAt: 0,
};

/**
 * Live demo page: runs every test scenario against the real system through the gateway and shows
 * the results visually, with a status bar of the services, circuit breakers and failure switches.
 */
@Component({
  selector: 'app-scenarios',
  imports: [PageHeader, MatButton, MatIcon, MatProgressBar, MatTooltip],
  template: `
    <app-page-header title="Test scenarios" />

    <section class="status" aria-label="System status">
      <div class="status-row">
        @for (s of statuses(); track s.name) {
          <div class="svc" [class]="toneOf(s.status)" [matTooltip]="s.instance ?? ''">
            <span class="dot"></span>
            <strong>{{ s.name }}</strong>
            <span>{{ s.status }}</span>
            @if (s.chaos) {
              <span class="chaos" matTooltip="Failure switch currently on">⚡ {{ s.chaos }}</span>
            }
          </div>
        }
        @for (cb of breakers(); track cb.name) {
          <div class="svc" [class]="cbTone(cb.state)">
            <mat-icon>electrical_services</mat-icon>
            <strong>{{ cb.name }}</strong>
            <span>{{ cb.state }}</span>
          </div>
        }
      </div>
      <div class="status-row">
        <button mat-stroked-button type="button" (click)="resetAll()">
          <mat-icon>restart_alt</mat-icon> Reset failures &amp; breakers
        </button>
        @for (link of links; track link.label) {
          <a mat-button [href]="link.url" target="_blank" rel="noopener">
            <mat-icon>open_in_new</mat-icon> {{ link.label }}
          </a>
        }
      </div>
    </section>

    <div class="grid">
      @for (scenario of scenarios; track scenario.id; let i = $index) {
        <article class="card" [class]="'verdict-' + (run(scenario.id).verdict ?? 'none')">
          <header>
            <span class="num">{{ i + 1 }}</span>
            <div>
              <span class="concept">{{ scenario.concept }}</span>
              <h2>{{ scenario.title }}</h2>
            </div>
          </header>
          <p>{{ scenario.summary }}</p>
          <p class="expected"><strong>Expected:</strong> {{ scenario.expected }}</p>
          @if (scenario.manual; as manual) {
            <div class="manual">
              <span>{{ manual.note }}</span>
              @for (cmd of manual.commands; track cmd) {
                <code>{{ cmd }}</code>
              }
            </div>
          }
          <div class="actions">
            @if (run(scenario.id).running) {
              <button mat-stroked-button type="button" (click)="stop(scenario.id)">
                <mat-icon>stop</mat-icon> Stop
              </button>
            } @else {
              <button
                mat-flat-button
                type="button"
                [disabled]="anyRunning()"
                (click)="start(scenario)"
              >
                <mat-icon>play_arrow</mat-icon> Run
              </button>
            }
          </div>
          @if (run(scenario.id).running) {
            <mat-progress-bar mode="indeterminate" />
          }

          @for (visual of run(scenario.id).visuals; track visual.title) {
            <figure class="visual">
              <figcaption>{{ visual.title }}</figcaption>
              @switch (visual.kind) {
                @case ('bars') {
                  @for (bar of visual.items; track bar.label) {
                    <div class="bar">
                      <span class="bar-label">{{ bar.label }}</span>
                      <span class="bar-track">
                        <span class="bar-fill" [style.width.%]="barWidth(visual, bar.value)"></span>
                      </span>
                      <span class="bar-value">{{ bar.value }}</span>
                    </div>
                  }
                }
                @case ('tiles') {
                  <div class="tiles">
                    @for (tile of visual.items; track $index) {
                      <span class="tile" [class]="tile.tone" [matTooltip]="tile.label">{{
                        tile.label
                      }}</span>
                    }
                  </div>
                }
                @case ('timeline') {
                  <ol class="timeline">
                    @for (item of visual.items; track $index) {
                      <li [class]="item.tone">
                        <time>{{ item.at }}</time> {{ item.label }}
                      </li>
                    }
                  </ol>
                }
              }
            </figure>
          }

          @if (run(scenario.id).steps.length) {
            <ol class="steps">
              @for (step of run(scenario.id).steps; track $index) {
                <li [class]="step.tone">
                  <mat-icon>{{ icon(step.tone) }}</mat-icon>
                  <div>
                    <span>{{ step.label }}</span>
                    @if (step.detail) {
                      <small>{{ step.detail }}</small>
                    }
                  </div>
                </li>
              }
            </ol>
          }
        </article>
      }
    </div>
  `,
  styles: `
    .status {
      display: flex;
      flex-direction: column;
      gap: 8px;
      margin-bottom: 16px;
      padding: 12px;
      border-radius: 12px;
      background: var(--mat-sys-surface-container);
    }
    .status-row {
      display: flex;
      flex-wrap: wrap;
      gap: 8px;
      align-items: center;
    }
    .svc {
      display: inline-flex;
      align-items: center;
      gap: 6px;
      padding: 4px 10px;
      border-radius: 999px;
      background: var(--mat-sys-surface-container-high);
      font-size: 0.85rem;
    }
    .svc mat-icon {
      font-size: 18px;
      width: 18px;
      height: 18px;
    }
    .dot {
      width: 10px;
      height: 10px;
      border-radius: 50%;
      background: currentColor;
    }
    .chaos {
      color: #b26a00;
      font-weight: 600;
    }
    .grid {
      display: grid;
      grid-template-columns: repeat(auto-fill, minmax(420px, 1fr));
      gap: 16px;
    }
    .card {
      display: flex;
      flex-direction: column;
      gap: 8px;
      padding: 16px;
      border-radius: 12px;
      border: 1px solid var(--mat-sys-outline-variant);
      border-left-width: 6px;
      background: var(--mat-sys-surface);
    }
    .card.verdict-ok {
      border-left-color: #2e7d32;
    }
    .card.verdict-fail {
      border-left-color: var(--mat-sys-error);
    }
    .card.verdict-warn {
      border-left-color: #ed6c02;
    }
    .card header {
      display: flex;
      gap: 12px;
      align-items: flex-start;
    }
    .num {
      flex: none;
      display: grid;
      place-items: center;
      width: 32px;
      height: 32px;
      border-radius: 50%;
      background: var(--mat-sys-primary-container);
      color: var(--mat-sys-on-primary-container);
      font-weight: 600;
    }
    .concept {
      font-size: 0.75rem;
      text-transform: uppercase;
      letter-spacing: 0.04em;
      color: var(--mat-sys-primary);
    }
    h2 {
      margin: 2px 0 0;
      font: var(--mat-sys-title-medium);
    }
    p {
      margin: 0;
    }
    .expected {
      color: var(--mat-sys-on-surface-variant);
    }
    .manual {
      display: flex;
      flex-direction: column;
      gap: 4px;
      padding: 8px;
      border-radius: 8px;
      background: var(--mat-sys-surface-container-high);
      font-size: 0.85rem;
    }
    code {
      font-family: ui-monospace, monospace;
    }
    .actions {
      display: flex;
      gap: 8px;
    }
    .visual {
      margin: 0;
      padding: 8px;
      border-radius: 8px;
      background: var(--mat-sys-surface-container-low);
    }
    figcaption {
      font-weight: 600;
      margin-bottom: 6px;
    }
    .bar {
      display: grid;
      grid-template-columns: 140px 1fr 32px;
      gap: 8px;
      align-items: center;
      margin: 4px 0;
    }
    .bar-track {
      height: 14px;
      border-radius: 7px;
      background: var(--mat-sys-surface-container-highest);
      overflow: hidden;
    }
    .bar-fill {
      display: block;
      height: 100%;
      background: var(--mat-sys-primary);
      transition: width 0.3s;
    }
    .tiles {
      display: flex;
      flex-wrap: wrap;
      gap: 6px;
    }
    .tile {
      padding: 6px 8px;
      border-radius: 6px;
      font-size: 0.8rem;
      color: #fff;
    }
    .tile.ok {
      background: #2e7d32;
    }
    .tile.fail {
      background: #c62828;
    }
    .tile.warn,
    .tile.info {
      background: #ed6c02;
    }
    .timeline {
      margin: 0;
      padding-left: 18px;
    }
    .timeline li {
      margin: 2px 0;
    }
    .timeline time {
      display: inline-block;
      min-width: 56px;
      font-family: ui-monospace, monospace;
      color: var(--mat-sys-on-surface-variant);
    }
    .steps {
      list-style: none;
      margin: 0;
      padding: 0;
      display: flex;
      flex-direction: column;
      gap: 4px;
    }
    .steps li {
      display: flex;
      gap: 8px;
      align-items: flex-start;
      font-size: 0.875rem;
    }
    .steps small {
      display: block;
      color: var(--mat-sys-on-surface-variant);
      word-break: break-word;
    }
    .ok,
    .svc.ok {
      color: #2e7d32;
    }
    .fail,
    .svc.fail {
      color: var(--mat-sys-error);
    }
    .warn,
    .svc.warn {
      color: #b26a00;
    }
    .info {
      color: var(--mat-sys-on-surface-variant);
    }
    .timeline li.ok {
      color: #2e7d32;
    }
  `,
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export default class Scenarios implements OnInit {
  protected readonly scenarios = SCENARIOS;
  private readonly runs = signal<Record<string, ScenarioRun>>({});
  private readonly stopFlags = new Set<string>();
  private readonly destroyed = signal(false);

  protected readonly statuses = signal<ServiceStatus[]>([]);
  protected readonly breakers = signal<{ name: string; state: string }[]>([]);
  protected readonly anyRunning = computed(() => Object.values(this.runs()).some((r) => r.running));

  private readonly host = window.location.hostname;
  protected readonly links = [
    { label: 'Eureka', url: `http://${this.host}:8761` },
    { label: 'Grafana', url: `http://${this.host}:3000/d/sms-microservices/sms-microservices` },
    { label: 'Zipkin', url: `http://${this.host}:9411` },
    { label: 'Prometheus', url: `http://${this.host}:9090/targets` },
    { label: 'Axon Server', url: `http://${this.host}:8024` },
    { label: 'Swagger (enrollment)', url: `http://${this.host}:8083/swagger-ui/index.html` },
  ];

  constructor() {
    inject(DestroyRef).onDestroy(() => {
      this.destroyed.set(true);
      this.scenarios.forEach((s) => this.stopFlags.add(s.id));
    });
  }

  ngOnInit(): void {
    void this.pollStatus();
  }

  protected run(id: string): ScenarioRun {
    return this.runs()[id] ?? EMPTY_RUN;
  }

  private patch(id: string, change: (run: ScenarioRun) => ScenarioRun): void {
    this.runs.update((runs) => ({ ...runs, [id]: change(runs[id] ?? EMPTY_RUN) }));
  }

  protected async start(scenario: Scenario): Promise<void> {
    const id = scenario.id;
    this.stopFlags.delete(id);
    const startedAt = performance.now();
    this.patch(id, () => ({ running: true, steps: [], visuals: [], verdict: null, startedAt }));
    try {
      await scenario.run({
        step: (label, tone, detail) =>
          this.patch(id, (r) => ({ ...r, steps: [...r.steps, { label, tone, detail }] })),
        visual: (visual) =>
          this.patch(id, (r) => ({
            ...r,
            visuals: [...r.visuals.filter((v) => v.title !== visual.title), visual],
          })),
        sleep: (ms) => sleep(ms),
        stopped: () => this.stopFlags.has(id),
        elapsed: () => `${((performance.now() - startedAt) / 1000).toFixed(1)} s`,
      });
    } catch (error) {
      this.patch(id, (r) => ({
        ...r,
        steps: [...r.steps, { label: `Scenario error: ${String(error)}`, tone: 'fail' }],
      }));
    }
    this.patch(id, (r) => {
      const tones = r.steps.map((s) => s.tone);
      const verdict: Tone = tones.includes('fail')
        ? 'fail'
        : tones.includes('warn')
          ? 'warn'
          : 'ok';
      return { ...r, running: false, verdict };
    });
  }

  protected stop(id: string): void {
    this.stopFlags.add(id);
  }

  protected async resetAll(): Promise<void> {
    const services: ServiceName[] = ['course-service', 'student-service', 'enrollment-service'];
    // student-service has two instances behind the load balancer: reset both.
    await Promise.all([...services, 'student-service' as const].map((s) => resetChaos(s)));
    await Promise.all(['courseClient', 'studentClient'].map((cb) => closeCircuitBreaker(cb)));
  }

  private async pollStatus(): Promise<void> {
    const services: ServiceName[] = ['course-service', 'student-service', 'enrollment-service'];
    while (!this.destroyed()) {
      const gateway = await call('GET', '/actuator/health', undefined, 3000);
      const results = await Promise.all(
        services.map(async (name): Promise<ServiceStatus> => {
          const [health, chaos] = await Promise.all([
            call('GET', svc(name, '/actuator/health'), undefined, 3000),
            call('GET', svc(name, '/chaos'), undefined, 3000),
          ]);
          const snapshot = chaos.json as ChaosSnapshot | null;
          const active = snapshot
            ? [snapshot.mode !== 'NONE' ? snapshot.mode : '', snapshot.misroute ? 'MISROUTE' : '']
                .filter(Boolean)
                .join(' + ')
            : '';
          return {
            name,
            status: statusOf(health.json, health.status),
            instance: health.instance,
            chaos: active || null,
          };
        }),
      );
      this.statuses.set([
        {
          name: 'api-gateway',
          status: statusOf(gateway.json, gateway.status),
          instance: null,
          chaos: null,
        },
        ...results,
      ]);
      const [course, student] = await Promise.all([
        circuitBreakerState('courseClient'),
        circuitBreakerState('studentClient'),
      ]);
      this.breakers.set([
        { name: 'courseClient', state: course },
        { name: 'studentClient', state: student },
      ]);
      await sleep(2000);
    }
  }

  protected toneOf(status: string): Tone {
    return status === 'UP' ? 'ok' : 'fail';
  }

  protected cbTone(state: string): Tone {
    return state === 'CLOSED' ? 'ok' : state === 'OPEN' ? 'fail' : 'warn';
  }

  protected icon(tone: Tone): string {
    return { ok: 'check_circle', fail: 'cancel', warn: 'warning', info: 'info' }[tone];
  }

  protected barWidth(visual: Visual, value: number): number {
    if (visual.kind !== 'bars') {
      return 0;
    }
    const max = Math.max(...visual.items.map((i) => i.value), 1);
    return (value / max) * 100;
  }
}

function statusOf(json: unknown, httpStatus: number): string {
  const status = (json as { status?: string } | null)?.status;
  if (status) {
    return status;
  }
  return httpStatus === 0 ? 'NO ANSWER' : `HTTP ${httpStatus}`;
}
