// @vitest-environment node
import { afterEach, expect, it, vi } from 'vitest';
import { loadConfigFromFile } from 'vite';

afterEach(() => vi.unstubAllEnvs());

it.each([
  [undefined, undefined, 18001],
  [undefined, '19002', 19002],
  ['19001', '19002', 19001],
] as const)('代理端口优先级 MDR_BACKEND_PORT=%s SERVER_PORT=%s', async (backend, server, expected) => {
  vi.stubEnv('MDR_BACKEND_PORT', backend);
  vi.stubEnv('SERVER_PORT', server);
  const loaded = await loadConfigFromFile({ command: 'serve', mode: 'development' }, 'vite.config.ts');
  expect(loaded?.config.server?.proxy?.['/api']).toMatchObject({
    target: `http://localhost:${expected}`,
  });
});
