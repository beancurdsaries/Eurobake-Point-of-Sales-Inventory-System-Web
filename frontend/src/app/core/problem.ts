import { HttpErrorResponse } from '@angular/common/http';
import { Problem } from './models';

/** A failed request, normalised for display: a sentence for the cashier plus the trace id for support. */
export interface ApiError {
  status: number;
  code: string;
  message: string;
  traceId?: string;
  fields: Record<string, string>;
  problem?: Problem;
  /** True when no response arrived, so the outcome on the server is unknown. */
  network: boolean;
}

export function toApiError(error: unknown): ApiError {
  if (error instanceof HttpErrorResponse) {
    if (error.status === 0) {
      return {
        status: 0,
        code: 'NETWORK',
        message: 'The server could not be reached. Check the connection and try again.',
        fields: {},
        network: true,
      };
    }
    const body = (typeof error.error === 'object' && error.error) as Problem | false;
    const traceId = (body && body.traceId) || error.headers?.get('X-Trace-Id') || undefined;
    return {
      status: error.status,
      code: (body && body.code) || `HTTP_${error.status}`,
      message: (body && body.detail) || fallback(error.status),
      traceId,
      fields: (body && body.fields) || {},
      problem: body || undefined,
      network: false,
    };
  }
  return {
    status: -1,
    code: 'CLIENT_ERROR',
    message: error instanceof Error ? error.message : 'Something went wrong.',
    fields: {},
    network: false,
  };
}

function fallback(status: number): string {
  switch (status) {
    case 401:
      return 'Your session has ended. Sign in again.';
    case 403:
      return 'Your role cannot perform this action.';
    case 404:
      return 'That record no longer exists.';
    case 502:
    case 503:
    case 504:
      return 'A Eurobake service is restarting. Try again in a moment.';
    default:
      return 'Something went wrong.';
  }
}
