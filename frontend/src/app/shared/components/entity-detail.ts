import { DestroyRef, Directive, inject, input } from '@angular/core';
import { takeUntilDestroyed, toObservable, toSignal } from '@angular/core/rxjs-interop';
import { Router } from '@angular/router';
import { BehaviorSubject, Observable, combineLatest, switchMap } from 'rxjs';
import { LOADING, loadState } from '../../core/api/load-state';
import { ConfirmDialogData } from '../dialogs/confirm-dialog';
import { ConfirmService } from '../dialogs/confirm.service';

/**
 * What the student and course detail screens share: the `id` route parameter, the item and its
 * enrollments loaded separately (the item still shows when enrollment-service is down), reload, and
 * delete-then-leave.
 */
@Directive()
export abstract class EntityDetail<T, R> {
  protected readonly router = inject(Router);
  private readonly confirm = inject(ConfirmService);
  private readonly destroyRef = inject(DestroyRef);
  private readonly reload$ = new BehaviorSubject<void>(undefined);

  readonly id = input.required<string>();

  private readonly id$ = combineLatest([toObservable(this.id), this.reload$]);

  protected readonly state = toSignal(
    this.id$.pipe(switchMap(([id]) => loadState(this.fetch(Number(id))))),
    { initialValue: LOADING },
  );

  protected readonly related = toSignal(
    this.id$.pipe(switchMap(([id]) => loadState(this.fetchRelated(Number(id))))),
    { initialValue: LOADING },
  );

  protected abstract fetch(id: number): Observable<T>;

  protected abstract fetchRelated(id: number): Observable<R>;

  protected reload(): void {
    this.reload$.next();
  }

  /** Asks for confirmation, deletes, then goes back to the list at `listPath`. */
  protected removeAndLeave(
    dialog: ConfirmDialogData,
    request: () => Observable<unknown>,
    success: string,
    listPath: string,
  ): void {
    this.confirm
      .confirmAndRun(dialog, request, success)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe(() => void this.router.navigate([listPath]));
  }
}
