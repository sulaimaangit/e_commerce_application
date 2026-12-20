import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { environment } from '../../../environments/environment';

export type QueryParams = Record<
  string,
  string | number | boolean | null | undefined | readonly (string | number)[]
>;

@Injectable({ providedIn: 'root' })
export class ApiClient {
  private readonly http = inject(HttpClient);
  private readonly base = environment.apiBaseUrl;
  get<T>(path: string, params?: QueryParams): Observable<T> {
    let query = new HttpParams();
    for (const [key, value] of Object.entries(params ?? {})) {
      if (value === undefined || value === null || value === '') continue;
      // arrays become repeated parameters: brandId=1&brandId=2
      for (const item of Array.isArray(value) ? value : [value]) query = query.append(key, String(item));
    }
    return this.http.get<T>(`${this.base}${path}`, { params: query });
  }
  post<T>(
    path: string,
    body: unknown,
    options: { withCredentials?: boolean; headers?: Record<string, string> } = {},
  ): Observable<T> {
    return this.http.post<T>(`${this.base}${path}`, body, options);
  }
  put<T>(path: string, body: unknown): Observable<T> {
    return this.http.put<T>(`${this.base}${path}`, body);
  }
  patch<T>(path: string, body: unknown): Observable<T> {
    return this.http.patch<T>(`${this.base}${path}`, body);
  }
  /** DELETE, optionally with a JSON body (account deactivation sends its confirmation that way). */
  delete<T>(path: string, body?: unknown): Observable<T> {
    return this.http.delete<T>(`${this.base}${path}`, body === undefined ? undefined : { body });
  }
}
