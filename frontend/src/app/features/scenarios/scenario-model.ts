export type Tone = 'ok' | 'fail' | 'info' | 'warn';

export interface Step {
  label: string;
  tone: Tone;
  detail?: string;
}

export interface BarsVisual {
  kind: 'bars';
  title: string;
  items: { label: string; value: number }[];
}

export interface TilesVisual {
  kind: 'tiles';
  title: string;
  items: { label: string; tone: Tone }[];
}

export interface TimelineVisual {
  kind: 'timeline';
  title: string;
  items: { at: string; label: string; tone: Tone }[];
}

export type Visual = BarsVisual | TilesVisual | TimelineVisual;

/** What a running scenario can do: log steps, draw visuals, wait, and see if the user stopped it. */
export interface RunContext {
  step(label: string, tone: Tone, detail?: string): void;
  /** Adds the visual, or replaces the one with the same title. */
  visual(visual: Visual): void;
  sleep(ms: number): Promise<void>;
  stopped(): boolean;
  /** Seconds since the scenario started, e.g. "12.4 s". */
  elapsed(): string;
}

export interface Scenario {
  id: string;
  /** Course requirement shown as a tag, e.g. "Resilience4j Retry". */
  concept: string;
  title: string;
  /** What the scenario does, in one or two sentences. */
  summary: string;
  /** What should happen: the pass criteria. */
  expected: string;
  /** Steps the browser cannot do (stopping a container): commands to type, shown before running. */
  manual?: { note: string; commands: string[] };
  run(ctx: RunContext): Promise<void>;
}
