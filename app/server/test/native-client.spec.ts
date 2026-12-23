import express from 'express';
import { describe, expect, it } from 'vitest';
import { deviceLabel } from '../src/auth/device';
import { serveAssetLinks } from '../src/http/asset-links';

describe('the Android app', () => {
  it('is named after the phone in the device list', () => {
    expect(deviceLabel('Strata/2.0.0 (Android 16; Samsung SM-S928B)')).toBe('Strata on Samsung SM-S928B');
    expect(deviceLabel('Mozilla/5.0 (Linux; Android 16) AppleWebKit/537.36 Chrome/140.0 Mobile Safari/537.36')).toBe('Chrome on Android');
  });

  it('can prove it may open this server’s links', async () => {
    const app = express();
    app.use('/.well-known/assetlinks.json', serveAssetLinks);
    const server = app.listen(0, '127.0.0.1');
    await new Promise((resolve) => server.once('listening', resolve));

    const response = await fetch(`http://127.0.0.1:${(server.address() as { port: number }).port}/.well-known/assetlinks.json`);

    expect(response.status).toBe(200);
    expect(response.headers.get('content-type')).toContain('application/json');
    expect(await response.json()).toEqual([
      {
        relation: ['delegate_permission/common.handle_all_urls'],
        target: {
          namespace: 'android_app',
          package_name: 'app.projectgraphite.strata',
          sha256_cert_fingerprints: ['16:9B:BA:62:F2:23:CC:1B:02:41:60:6A:0F:85:1C:99:FD:18:B1:66:39:93:47:E1:BC:F5:06:14:5F:12:E6:9F'],
        },
      },
    ]);
    server.close();
  });
});
