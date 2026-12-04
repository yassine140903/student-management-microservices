import { DestroyRef, Directive, OnInit, inject, input, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { Router } from '@angular/router';
import { Observable, finalize } from 'rxjs';
import { LoadState, loadState } from '../../core/api/load-state';
import { NotificationService } from '../../core/services/notification.service';
import { fieldError } from './field-error';

/**
 * What every create/edit screen shares: the optional `id` route parameter, loading the item to edit,
 * the saving flag, and what happens after a save (snackbar, then the item's detail page).
 */
@Directive()
export abstract class EntityForm<T> implements OnInit {
  protected readonly router = inject(Router);
  protected readonly notify = inject(NotificationService);
  protected readonly destroyRef = inject(DestroyRef);

  /** Route parameter: absent on the "new" screen. */
  readonly id = input<string>();

  protected readonly fieldError = fieldError;
  protected readonly saving = signal(false);
  protected readonly existing = signal<LoadState<T>>({ loading: false, data: null, error: null });

  /** Reads the item to edit. */
  protected abstract fetch(id: number): Observable<T>;

  /** Copies the loaded item into the form. */
  protected abstract fill(item: T): void;

  ngOnInit(): void {
    this.load();
  }

  protected load(): void {
    const id = this.id();
    if (!id) {
      return;
    }
    loadState(this.fetch(Number(id)))
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe((state) => {
        this.existing.set(state);
        if (state.data) {
          this.fill(state.data);
        }
      });
  }

  /**
   * Sends the create or update request; on success shows `created` or `updated` and opens the saved
   * item (`route`), on failure shows the API error.
   */
  protected save(
    request: Observable<T>,
    messages: { created: string; updated: string },
    route: (saved: T) => unknown[],
  ): void {
    const editing = Boolean(this.id());
    this.saving.set(true);
    request
      .pipe(
        finalize(() => this.saving.set(false)),
        takeUntilDestroyed(this.destroyRef),
      )
      .subscribe({
        next: (saved) => {
          this.notify.success(editing ? messages.updated : messages.created);
          void this.router.navigate(route(saved));
        },
        error: (error: unknown) => this.notify.error(error),
      });
  }
}
