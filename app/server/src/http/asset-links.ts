import type { Request, Response } from 'express';

const assetLinks = [
  {
    relation: ['delegate_permission/common.handle_all_urls'],
    target: {
      namespace: 'android_app',
      package_name: 'app.projectgraphite.strata',
      sha256_cert_fingerprints: ['16:9B:BA:62:F2:23:CC:1B:02:41:60:6A:0F:85:1C:99:FD:18:B1:66:39:93:47:E1:BC:F5:06:14:5F:12:E6:9F'],
    },
  },
];

export function serveAssetLinks(_request: Request, response: Response) {
  response.json(assetLinks);
}
