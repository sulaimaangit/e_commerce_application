import { Injectable } from '@angular/core';
import { PreloadingStrategy, Route } from '@angular/router';
import { EMPTY, Observable, mergeMap, timer } from 'rxjs';

/**
 * Fetches the code of routes marked `data: { preload: true }` (the shop pages most visits go to next) a few
 * seconds after start-up, so opening them later needs no extra download. Skipped on Save-Data or 2G connections.
 */
@Injectable({ providedIn: 'root' })
export class SelectivePreloading implements PreloadingStrategy {
  preload(route: Route, load: () => Observable<unknown>): Observable<unknown> {
    if (!route.data?.['preload'] || constrainedNetwork()) return EMPTY;
    return timer(PRELOAD_DELAY_MS).pipe(mergeMap(() => load()));
  }
}

export const PRELOAD_DELAY_MS = 3000;

function constrainedNetwork(): boolean {
  const connection = (navigator as Navigator & { connection?: { saveData?: boolean; effectiveType?: string } }).connection;
  return !!connection && (connection.saveData === true || /(^|-)2g$/.test(connection.effectiveType ?? ''));
}
