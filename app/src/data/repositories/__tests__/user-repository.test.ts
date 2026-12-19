import { createApiClient } from '@/data/api/client';
import { toManagedUser } from '@/data/firestore/user-doc';

import { createUserRepository } from '../user-repository';

jest.mock('@/firebase', () => ({ subscribeToCollection: jest.fn() }));

const userDto = {
  id: 'u1',
  name: 'Maria Souza',
  email: 'maria@school.example',
  role: 'TEACHER',
  is_active: true,
  created_at: '2026-10-13T10:00:00Z',
  updated_at: '2026-10-13T10:00:00Z',
  version: 3,
};

function setup(status: number, body: unknown) {
  const requests: Request[] = [];
  const fetchMock = jest.fn(async (input: Request) => {
    requests.push(input);
    return status === 204
      ? new Response(null, { status })
      : new Response(JSON.stringify(body), {
          status,
          headers: { 'Content-Type': 'application/json' },
        });
  });
  const client = createApiClient({
    baseUrl: 'https://api.test',
    appVersion: '0.1.0',
    getIdToken: async () => 'token',
    fetch: fetchMock as unknown as typeof globalThis.fetch,
  });
  return { repository: createUserRepository(client), requests };
}

describe('user repository', () => {
  it('creates a user with a trimmed name and a lower-case e-mail', async () => {
    const { repository, requests } = setup(201, userDto);

    await repository.create({
      name: '  Maria Souza ',
      email: ' Maria@School.example ',
      role: 'TEACHER',
      isActive: true,
    });

    expect(requests[0]?.method).toBe('POST');
    expect(requests[0]?.url).toBe('https://api.test/v1/users');
    expect(await requests[0]?.json()).toEqual({
      name: 'Maria Souza',
      email: 'maria@school.example',
      role: 'TEACHER',
      is_active: true,
    });
  });

  it('patches only the changed fields as merge-patch with If-Match', async () => {
    const { repository, requests } = setup(200, userDto);

    await repository.update('u1', 3, { role: 'ADMIN' });

    const request = requests[0]!;
    expect(request.method).toBe('PATCH');
    expect(request.url).toBe('https://api.test/v1/users/u1');
    expect(request.headers.get('Content-Type')).toBe('application/merge-patch+json');
    expect(request.headers.get('If-Match')).toBe('"3"');
    expect(await request.json()).toEqual({ role: 'ADMIN' });
  });

  it('maps the deactivation impact', async () => {
    const { repository } = setup(200, {
      requester_open_count: 3,
      requester_past_kept_count: 1,
      substitute_open_count: 2,
      substitute_past_kept_count: 0,
      dependents_flagged_count: 1,
    });

    await expect(repository.deactivationImpact('u1')).resolves.toEqual({
      requesterOpenCount: 3,
      requesterPastKeptCount: 1,
      substituteOpenCount: 2,
      substitutePastKeptCount: 0,
      dependentsFlaggedCount: 1,
    });
  });

  it('resets the access with If-Match and accepts the 204', async () => {
    const { repository, requests } = setup(204, null);

    await expect(repository.resetAccess('u1', 7)).resolves.toBeUndefined();
    expect(requests[0]?.url).toBe('https://api.test/v1/users/u1/reset-access');
    expect(requests[0]?.headers.get('If-Match')).toBe('"7"');
  });

  it('reports a 409 with its code', async () => {
    const { repository } = setup(409, { code: 'LAST_ADMIN' });

    await expect(repository.update('u1', 1, { isActive: false })).rejects.toMatchObject({
      status: 409,
      code: 'LAST_ADMIN',
    });
  });
});

describe('toManagedUser', () => {
  it('maps a users document, including the last login and the link', () => {
    const lastLogin = new Date('2026-10-13T10:42:00Z');
    expect(
      toManagedUser('u1', {
        name: 'Maria Souza',
        email: 'maria@school.example',
        role: 'ADMIN',
        is_active: true,
        photo_url: null,
        last_login_at: { toDate: () => lastLogin },
        firebase_uid: 'abc',
        version: 4,
      }),
    ).toEqual({
      id: 'u1',
      name: 'Maria Souza',
      email: 'maria@school.example',
      role: 'ADMIN',
      isActive: true,
      photoUrl: null,
      lastLoginAt: lastLogin,
      linked: true,
      version: 4,
    });
  });

  it('treats a missing link and login as "not yet"', () => {
    expect(
      toManagedUser('u2', {
        name: 'Novo',
        email: 'novo@school.example',
        role: 'TEACHER',
        is_active: true,
        last_login_at: null,
        firebase_uid: null,
        version: 1,
      }),
    ).toMatchObject({ lastLoginAt: null, linked: false });
  });

  it('skips malformed documents', () => {
    expect(toManagedUser('bad', { name: 'x' })).toBeNull();
  });
});
