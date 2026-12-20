import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { environment } from '../../../environments/environment';

@Injectable({ providedIn: 'root' })
export class ApiClient {
  private readonly http = inject(HttpClient);
  private readonly base = environment.apiBaseUrl;
  get<T>(path: string, params?: Record<string, string | number>): Observable<T> {
    let query = new HttpParams();
    for (const [key, value] of Object.entries(params ?? {})) query = query.set(key, value);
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
  delete<T>(path: string): Observable<T> {
    return this.http.delete<T>(`${this.base}${path}`);
  }
}
