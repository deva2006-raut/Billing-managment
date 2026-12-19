import { readFileSync } from 'node:fs';
import { dirname, resolve } from 'node:path';
import { fileURLToPath } from 'node:url';
import { describe, expect, it } from 'vitest';

const frontendDir = dirname(fileURLToPath(import.meta.url));
const rootDir = resolve(frontendDir, '..');

const configs = [
  ['root', resolve(rootDir, 'vercel.json')],
  ['frontend', resolve(frontendDir, 'vercel.json')],
];

const requiredHeaders = {
  'X-Content-Type-Options': 'nosniff',
  'X-Frame-Options': 'DENY',
  'Referrer-Policy': 'strict-origin-when-cross-origin',
  'Permissions-Policy': 'camera=(), microphone=(), geolocation=()',
};

describe('Vercel security headers', () => {
  it.each(configs)('configures required headers in %s vercel.json', (_label, configPath) => {
    const config = JSON.parse(readFileSync(configPath, 'utf8'));
    const catchAll = config.headers.find((entry) => entry.source === '/(.*)');

    expect(catchAll).toBeDefined();
    for (const [key, value] of Object.entries(requiredHeaders)) {
      expect(catchAll.headers).toContainEqual({ key, value });
    }
  });
});
