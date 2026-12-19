import type { Middleware } from 'openapi-fetch';

export type IdTokenProvider = () => Promise<string | null>;

export function authMiddleware(getIdToken: IdTokenProvider): Middleware {
  return {
    async onRequest({ request }) {
      if (request.headers.has('Authorization')) {
        return request;
      }
      const token = await getIdToken();
      if (token) {
        request.headers.set('Authorization', `Bearer ${token}`);
      }
      return request;
    },
  };
}

export function appVersionMiddleware(appVersion: string): Middleware {
  return {
    onRequest({ request }) {
      request.headers.set('X-App-Version', appVersion);
      return request;
    },
  };
}

export function ifMatchMiddleware(): Middleware {
  return {
    onRequest({ request }) {
      const value = request.headers.get('If-Match');
      if (value && !value.startsWith('"') && !value.startsWith('W/')) {
        request.headers.set('If-Match', `"${value}"`);
      }
      return request;
    },
  };
}
