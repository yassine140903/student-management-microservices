import { TestBed } from '@angular/core/testing';
import { FakeApi } from '../../../testing/fake-api';
import Scenarios from './scenarios';

/** Waits until the page has finished what it started (fetches resolve on the microtask queue). */
async function settle(fixture: { detectChanges(): void; whenStable(): Promise<unknown> }, ms = 20) {
  await new Promise((resolve) => setTimeout(resolve, ms));
  fixture.detectChanges();
  await fixture.whenStable();
}

describe('Scenarios page', () => {
  let api: FakeApi;

  beforeEach(() => {
    api = new FakeApi().install();
  });

  afterEach(() => {
    vi.unstubAllGlobals();
    vi.restoreAllMocks();
  });

  it('shows the status bar: gateway, services, failure switches and breakers', async () => {
    api.chaos.set('course-service', { mode: 'LATENCY', delayMs: 6000, misroute: false });
    api.chaos.set('enrollment-service', { mode: 'ERROR', delayMs: 0, misroute: true });
    api.healthScript.set('student-service', ['NO ANSWER']);
    api.failPaths.set('/svc/student-service/chaos', 503);
    const fixture = TestBed.createComponent(Scenarios);
    await settle(fixture);
    const text = (fixture.nativeElement as HTMLElement).querySelector('.status')?.textContent ?? '';
    expect(text).toContain('api-gateway');
    expect(text).toContain('⚡ LATENCY');
    expect(text).toContain('⚡ ERROR + MISROUTE');
    expect(text).toContain('NO ANSWER');
    expect(text).toContain('courseClient');
    expect(text).toContain('CLOSED');
    fixture.destroy();
  });

  it('runs a scenario, shows its steps and its verdict, then can run the next', async () => {
    const fixture = TestBed.createComponent(Scenarios);
    await settle(fixture);
    const page = fixture.componentInstance as unknown as {
      start(s: unknown): Promise<void>;
      scenarios: { id: string }[];
    };
    await page.start(page.scenarios.find((s) => s.id === 'lb'));
    await settle(fixture);
    const card = (fixture.nativeElement as HTMLElement).querySelectorAll('article')[2];
    expect(card.className).toContain('verdict-ok');
    expect(card.querySelectorAll('.bar')).toHaveLength(4);
    expect(card.querySelector('.steps')?.textContent).toContain('Gateway: student-1:8082');

    await page.start(page.scenarios.find((s) => s.id === 'ratelimit'));
    await settle(fixture);
    const tiles = (fixture.nativeElement as HTMLElement).querySelectorAll('article')[3];
    expect(tiles.querySelectorAll('.tile').length).toBe(12);
    fixture.destroy();
  });

  it('marks a scenario that throws as failed', async () => {
    const fixture = TestBed.createComponent(Scenarios);
    await settle(fixture);
    const page = fixture.componentInstance as unknown as { start(s: unknown): Promise<void> };
    await page.start({
      id: 'broken',
      run: async () => {
        throw new Error('boom');
      },
    });
    const runs = (
      page as unknown as { runs(): Record<string, { verdict: string; steps: unknown[] }> }
    ).runs();
    expect(runs['broken'].verdict).toBe('fail');
    fixture.destroy();
  });

  it('gives a warning verdict, stops a running scenario and resets every switch', async () => {
    const fixture = TestBed.createComponent(Scenarios);
    await settle(fixture);
    const page = fixture.componentInstance as unknown as {
      start(s: unknown): Promise<void>;
      stop(id: string): void;
      resetAll(): Promise<void>;
      runs(): Record<string, { verdict: string; running: boolean }>;
    };
    let release: () => void = () => undefined;
    const running = page.start({
      id: 'slow',
      run: async (ctx: { step(l: string, t: string): void; stopped(): boolean }) => {
        await new Promise<void>((resolve) => (release = resolve));
        ctx.step(ctx.stopped() ? 'stopped' : 'not stopped', 'warn');
      },
    });
    await settle(fixture);
    expect(page.runs()['slow'].running).toBe(true);
    page.stop('slow');
    release();
    await running;
    expect(page.runs()['slow'].verdict).toBe('warn');

    api.chaos.set('course-service', { mode: 'ERROR', delayMs: 0, misroute: false });
    api.breakers.set('courseClient', 'OPEN');
    await page.resetAll();
    expect(api.chaos.get('course-service')?.mode).toBe('NONE');
    expect(api.breakers.get('courseClient')).toBe('CLOSED');
    fixture.destroy();
  });

  it('computes the helpers used by the template', () => {
    const fixture = TestBed.createComponent(Scenarios);
    const page = fixture.componentInstance as unknown as {
      toneOf(s: string): string;
      cbTone(s: string): string;
      icon(t: string): string;
      barWidth(v: unknown, value: number): number;
    };
    expect(page.toneOf('UP')).toBe('ok');
    expect(page.toneOf('DOWN')).toBe('fail');
    expect(page.cbTone('CLOSED')).toBe('ok');
    expect(page.cbTone('OPEN')).toBe('fail');
    expect(page.cbTone('HALF_OPEN')).toBe('warn');
    expect(page.icon('info')).toBe('info');
    expect(page.barWidth({ kind: 'bars', items: [{ value: 2 }, { value: 4 }] }, 2)).toBe(50);
    expect(page.barWidth({ kind: 'tiles', items: [] }, 2)).toBe(0);
    fixture.destroy();
  });
});
