import { HttpErrorResponse, HttpHeaders } from '@angular/common/http';
import { toApiError } from './problem';

describe('toApiError', () => {
  it('reads an RFC 9457 problem body', () => {
    const error = toApiError(
      new HttpErrorResponse({
        status: 402,
        error: {
          status: 402,
          code: 'PAYMENT_DECLINED',
          detail: 'The card was declined.',
          traceId: 'abc123',
        },
      }),
    );
    expect(error).toMatchObject({
      status: 402,
      code: 'PAYMENT_DECLINED',
      message: 'The card was declined.',
      traceId: 'abc123',
      network: false,
    });
  });

  it('marks a lost response as a network error so the cart keeps its request id', () => {
    const error = toApiError(new HttpErrorResponse({ status: 0 }));
    expect(error.network).toBe(true);
    expect(error.code).toBe('NETWORK');
  });

  it('falls back to the trace header and a friendly message', () => {
    const error = toApiError(
      new HttpErrorResponse({ status: 503, headers: new HttpHeaders({ 'X-Trace-Id': 'def456' }) }),
    );
    expect(error.traceId).toBe('def456');
    expect(error.code).toBe('HTTP_503');
    expect(error.message).toContain('restarting');
  });
});
