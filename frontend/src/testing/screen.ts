import { provideHttpClient, withFetch, withInterceptors } from '@angular/common/http';
import { TestBed } from '@angular/core/testing';
import { provideNativeDateAdapter } from '@angular/material/core';
import { Router, provideRouter, withComponentInputBinding } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';
import { routes } from '../app/app.routes';
import { apiErrorInterceptor } from '../app/core/api/api-error.interceptor';
import { FakeApi } from './fake-api';

/**
 * Time limit for one screen test. Each test renders real routes and Material components; under load
 * (coverage, files in parallel, the Docker stack running) the first test of a file can pass the
 * default 5 s while it is still working. Measured 2026-12-04: 3.9 s for a whole file run alone.
 */
export const SCREEN_TEST_TIMEOUT = 15_000;

/**
 * Drives the real app (routes, services, interceptor) against the in-memory `FakeApi`, the way a
 * user would: open a URL, type, click, then read the page.
 */
export class Screen {
  readonly api = new FakeApi().install();
  private harness!: RouterTestingHarness;

  static async open(url: string): Promise<Screen> {
    TestBed.configureTestingModule({
      providers: [
        provideRouter(routes, withComponentInputBinding()),
        provideHttpClient(withFetch(), withInterceptors([apiErrorInterceptor])),
        provideNativeDateAdapter(),
      ],
    });
    const screen = new Screen();
    screen.harness = await RouterTestingHarness.create();
    await screen.go(url);
    return screen;
  }

  get root(): HTMLElement {
    return this.harness.fixture.nativeElement as HTMLElement;
  }

  /** Text of the page, plus any dialog or snackbar (they live in the CDK overlay). */
  get text(): string {
    const overlay = document.querySelector('.cdk-overlay-container')?.textContent ?? '';
    return `${this.root.textContent ?? ''} ${overlay}`.replace(/\s+/g, ' ');
  }

  get url(): string {
    return TestBed.inject(Router).url;
  }

  async go(url: string): Promise<void> {
    await this.harness.navigateByUrl(url);
    await this.settle();
  }

  /** Lets pending fetches resolve and the page render. */
  async settle(): Promise<void> {
    for (let i = 0; i < 3; i++) {
      await new Promise((resolve) => setTimeout(resolve, 10));
      this.harness.fixture.detectChanges();
      await this.harness.fixture.whenStable();
    }
  }

  /** Clicks the first element matching `selector` whose text contains `text` (page or overlay). */
  async click(selector: string, text = ''): Promise<void> {
    const candidates = [...document.querySelectorAll<HTMLElement>(selector)];
    const target = candidates.find((el) => (el.textContent ?? '').includes(text));
    if (!target) {
      throw new Error(`Nothing to click: ${selector} "${text}" in: ${this.text}`);
    }
    target.click();
    await this.settle();
  }

  async type(controlName: string, value: string): Promise<void> {
    const input = this.root.querySelector<HTMLInputElement>(`[formControlName="${controlName}"]`);
    if (!input) {
      throw new Error(`No field ${controlName}`);
    }
    input.value = value;
    input.dispatchEvent(new Event('input'));
    input.dispatchEvent(new Event('blur'));
    await this.settle();
  }

  /** Opens a `mat-select` and picks the option whose text contains `option`. */
  async choose(controlName: string, option: string): Promise<void> {
    const select = this.root.querySelector<HTMLElement>(
      `mat-select[formControlName="${controlName}"]`,
    );
    if (!select) {
      throw new Error(`No select ${controlName}`);
    }
    await this.pick(select, option);
  }

  /** Picks `option` in the list filter labelled `label`. */
  async filter(label: string, option: string): Promise<void> {
    const field = [...this.root.querySelectorAll<HTMLElement>('mat-form-field.filter')].find((f) =>
      (f.querySelector('mat-label')?.textContent ?? '').includes(label),
    );
    const select = field?.querySelector<HTMLElement>('mat-select');
    if (!select) {
      throw new Error(`No filter ${label}`);
    }
    await this.pick(select, option);
  }

  /**
   * Opens `select`, clicks `option` in the panel this select opened (found by its `aria-controls`
   * id: a panel that is still closing may also be in the overlay), then waits until it closed.
   */
  private async pick(select: HTMLElement, option: string): Promise<void> {
    select.querySelector<HTMLElement>('.mat-mdc-select-trigger')?.click();
    const target = await this.waitFor(() => {
      const id = select.getAttribute('aria-controls');
      const panel = id ? document.getElementById(id) : null;
      return [...(panel?.querySelectorAll<HTMLElement>('mat-option') ?? [])].find(
        (o) => (o.textContent ?? '').trim() === option || (o.textContent ?? '').includes(option),
      );
    }, `option "${option}"`);
    target.click();
    await this.waitFor(() => select.getAttribute('aria-expanded') === 'false', 'select closed');
    await this.settle();
  }

  /** Checks `found` every 10 ms (rendering as it goes) until it gives a value, for up to 3 s. */
  private async waitFor<T>(found: () => T | null | undefined | false, what: string): Promise<T> {
    for (let i = 0; i < 300; i++) {
      this.harness.fixture.detectChanges();
      const value = found();
      if (value) {
        return value;
      }
      await new Promise((resolve) => setTimeout(resolve, 10));
    }
    throw new Error(`Timed out waiting for ${what}`);
  }

  /** Text of the visible table rows. */
  rows(): string[] {
    return [...this.root.querySelectorAll('tr.mat-mdc-row:not(.no-match)')].map((tr) =>
      (tr.textContent ?? '').replace(/\s+/g, ' ').trim(),
    );
  }

  async submit(): Promise<void> {
    await this.click('button[type="submit"]');
  }

  /** Clicks the button of a row action (`Edit`, `Delete`) in the row containing `rowText`. */
  async rowAction(rowText: string, label: string): Promise<void> {
    const row = [...this.root.querySelectorAll<HTMLElement>('tr.mat-mdc-row')].find((tr) =>
      (tr.textContent ?? '').includes(rowText),
    );
    const button = row?.querySelector<HTMLElement>(`button[aria-label="${label}"]`);
    if (!button) {
      throw new Error(`No ${label} button on row "${rowText}"`);
    }
    button.click();
    await this.settle();
  }

  async openRow(rowText: string): Promise<void> {
    await this.click('tr.mat-mdc-row', rowText);
  }

  /**
   * Answers the open confirmation dialog, then waits until it has closed: the page acts on the
   * answer only once the close animation ends, which a fixed delay does not cover on every machine.
   */
  async confirm(answer: 'Delete' | 'Cancel'): Promise<void> {
    await this.click('mat-dialog-container button', answer);
    await this.waitFor(() => !document.querySelector('mat-dialog-container'), 'dialog closed');
    await this.settle();
  }
}
