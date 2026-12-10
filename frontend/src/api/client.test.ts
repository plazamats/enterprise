import { ApiError, http, refreshSession, setAccessToken, setSessionExpiredHandler } from './client';

function json(body: unknown, status = 200): Response {
  return new Response(status === 204 ? null : JSON.stringify(body), { status, headers: { 'Content-Type': 'application/json' } });
}

describe('api client', () => {
  const fetchMock = vi.fn<(input: RequestInfo | URL, init?: RequestInit) => Promise<Response>>();

  beforeEach(() => {
    fetchMock.mockReset();
    vi.stubGlobal('fetch', fetchMock);
    setAccessToken(null);
    setSessionExpiredHandler(null);
  });
  afterEach(() => vi.unstubAllGlobals());

  it('sends the bearer token and cookies', async () => {
    setAccessToken('token-1');
    fetchMock.mockResolvedValueOnce(json({ ok: true }));

    await http.get('/me');

    const [url, init] = fetchMock.mock.calls[0];
    expect(String(url)).toBe('/api/v1/me');
    expect((init?.headers as Record<string, string>).Authorization).toBe('Bearer token-1');
    expect(init?.credentials).toBe('include');
  });

  it('turns error bodies into ApiError with code and field messages', async () => {
    fetchMock.mockResolvedValueOnce(json({ code: 'VALIDATION_FAILED', detail: 'Invalid', errors: { email: 'Bad email' } }, 400));

    const failure = await http.post('/users', {}).catch((e: unknown) => e);

    expect(failure).toBeInstanceOf(ApiError);
    expect((failure as ApiError).code).toBe('VALIDATION_FAILED');
    expect((failure as ApiError).fieldErrors.email).toBe('Bad email');
  });

  it('refreshes once after a 401 and retries with the new token', async () => {
    setAccessToken('expired');
    fetchMock
      .mockResolvedValueOnce(json({ code: 'UNAUTHORIZED' }, 401))
      .mockResolvedValueOnce(json({ accessToken: 'fresh' }))
      .mockResolvedValueOnce(json({ ok: 1 }));

    const result = await http.get<{ ok: number }>('/users');

    expect(result.ok).toBe(1);
    expect(String(fetchMock.mock.calls[1][0])).toBe('/api/v1/auth/refresh');
    expect((fetchMock.mock.calls[1][1]?.headers as Record<string, string>)['X-Requested-With']).toBe('XMLHttpRequest');
    expect((fetchMock.mock.calls[2][1]?.headers as Record<string, string>).Authorization).toBe('Bearer fresh');
  });

  it('shares a single refresh between concurrent callers', async () => {
    fetchMock.mockResolvedValue(json({ accessToken: 'fresh' }));

    await Promise.all([refreshSession(), refreshSession(), refreshSession()]);

    expect(fetchMock).toHaveBeenCalledTimes(1);
  });

  it('reports an expired session when the refresh fails', async () => {
    const expired = vi.fn();
    setSessionExpiredHandler(expired);
    setAccessToken('expired');
    fetchMock
      .mockResolvedValueOnce(json({ code: 'UNAUTHORIZED' }, 401))
      .mockResolvedValueOnce(json({ code: 'UNAUTHORIZED' }, 401));

    await expect(http.get('/users')).rejects.toBeInstanceOf(ApiError);

    expect(expired).toHaveBeenCalledTimes(1);
  });

  it('does not try to refresh when asked to skip it', async () => {
    fetchMock.mockResolvedValueOnce(json({ code: 'INVALID_CREDENTIALS', detail: 'Invalid email or password' }, 401));

    await expect(http.post('/auth/login', {}, { skipRefresh: true })).rejects.toMatchObject({ code: 'INVALID_CREDENTIALS' });

    expect(fetchMock).toHaveBeenCalledTimes(1);
  });

  it('returns undefined for 204 responses', async () => {
    fetchMock.mockResolvedValueOnce(json(null, 204));
    await expect(http.delete('/users/1')).resolves.toBeUndefined();
  });

  it('skips empty query values', async () => {
    fetchMock.mockResolvedValueOnce(json({}));
    await http.get('/users', { q: '', status: undefined, page: 2 });
    expect(String(fetchMock.mock.calls[0][0])).toBe('/api/v1/users?page=2');
  });
});
