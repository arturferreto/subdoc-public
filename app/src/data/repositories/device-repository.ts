import { callWithoutBody } from '@/data/api/call';
import type { ApiClient } from '@/data/api/client';

export interface DeviceRepository {
  register(
    installationId: string,
    fcmToken: string,
    platform: 'ANDROID' | 'IOS',
    appVersion: string,
  ): Promise<void>;
  unregister(installationId: string): Promise<void>;
}

export function createDeviceRepository(client: ApiClient): DeviceRepository {
  return {
    async register(installationId, fcmToken, platform, appVersion) {
      await callWithoutBody((signal) =>
        client.PUT('/v1/me/devices/{installation_id}', {
          params: { path: { installation_id: installationId } },
          body: { fcm_token: fcmToken, platform, app_version: appVersion },
          signal,
        }),
      );
    },

    async unregister(installationId) {
      await callWithoutBody((signal) =>
        client.DELETE('/v1/me/devices/{installation_id}', {
          params: { path: { installation_id: installationId } },
          signal,
        }),
      );
    },
  };
}
