import { AxiosError, type AxiosAdapter } from 'axios';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { api, authApi, setAdapterForTests, setAuthFailureHandler } from '../api/client';
import { tokenStore } from '../auth/tokenStore';
import { createFakeBackend } from './fakeBackend';

async function signedInBackend() {
  const backend = createFakeBackend();
  setAdapterForTests(backend.adapter);
  const { data } = await authApi.post('/api/auth/register', { name: 'Ada', email: 'ada@example.com', password: 'Password123!' });
  tokenStore.setTokens(data.accessToken, data.refreshToken);
  return backend;
}

describe('Axios client', () => {
  const onFailure = vi.fn();
  beforeEach(() => {
    onFailure.mockReset();
    setAuthFailureHandler(onFailure);
  });
  afterEach(() => {
    setAdapterForTests(undefined);
    setAuthFailureHandler(() => {});
  });

  it('attaches the access token as a bearer header', async () => {
    const backend = await signedInBackend();
    const res = await api.get('/api/auth/me');
    expect(res.data.email).toBe('ada@example.com');
    expect(backend.stats.refreshCalls).toBe(0);
  });

  it('refreshes once on 401, retries the original request, and stores the new tokens', async () => {
    const backend = await signedInBackend();
    const oldAccess = tokenStore.getAccess();
    backend.expireAccessTokens();

    const res = await api.get('/api/auth/me');

    expect(res.status).toBe(200);
    expect(backend.stats.refreshCalls).toBe(1);
    expect(tokenStore.getAccess()).not.toBe(oldAccess);
    expect(onFailure).not.toHaveBeenCalled();
    // sequence: failed call, refresh, successful retry
    expect(backend.stats.requests.slice(-3)).toEqual(['GET /api/auth/me', 'POST /api/auth/refresh', 'GET /api/auth/me']);
  });

  it('shares ONE refresh request between concurrent 401s', async () => {
    const backend = await signedInBackend();
    backend.expireAccessTokens();
    const results = await Promise.all([api.get('/api/auth/me'), api.get('/api/applications/stats'), api.get('/api/applications')]);
    expect(results.map((r) => r.status)).toEqual([200, 200, 200]);
    expect(backend.stats.refreshCalls).toBe(1);
  });

  it('clears tokens and signals auth failure when the refresh token is rejected', async () => {
    const backend = await signedInBackend();
    backend.expireAccessTokens();
    backend.expireRefreshTokens();

    await expect(api.get('/api/auth/me')).rejects.toMatchObject({ response: { status: 401 } });

    expect(onFailure).toHaveBeenCalledTimes(1);
    expect(tokenStore.getAccess()).toBeNull();
    expect(tokenStore.getRefresh()).toBeNull();
  });

  it('never loops: if the retried request is still 401 it gives up after a single refresh', async () => {
    let refreshCalls = 0;
    let meCalls = 0;
    const adapter: AxiosAdapter = async (config) => {
      const url = config.url ?? '';
      const respond = (status: number, data: unknown) => {
        const response = { data, status, statusText: '', headers: {}, config, request: {} };
        if (status < 300) return response;
        throw new AxiosError('fail', 'ERR_BAD_REQUEST', config, {}, response);
      };
      if (url.includes('/refresh')) {
        refreshCalls++;
        return respond(200, { accessToken: 'new', refreshToken: 'new-refresh', tokenType: 'Bearer', expiresIn: 900, user: {} });
      }
      meCalls++;
      return respond(401, { message: 'nope' });
    };
    setAdapterForTests(adapter);
    tokenStore.setTokens('stale', 'refresh');

    await expect(api.get('/api/auth/me')).rejects.toMatchObject({ response: { status: 401 } });
    expect(refreshCalls).toBe(1);
    expect(meCalls).toBe(2);
  });

  it('does not touch non-401 errors', async () => {
    const backend = await signedInBackend();
    await expect(api.get('/api/applications/999')).rejects.toMatchObject({ response: { status: 404 } });
    expect(backend.stats.refreshCalls).toBe(0);
    expect(onFailure).not.toHaveBeenCalled();
  });
});
