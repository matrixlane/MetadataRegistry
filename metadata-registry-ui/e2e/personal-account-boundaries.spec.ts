import { expect, test } from '@playwright/test';

test.beforeEach(async ({ request }) => {
  const response = await request.get('/api/v1/init-wizard/status');
  expect(response.ok()).toBeTruthy();
  const { data } = await response.json();
  test.skip(!data.initialized || data.edition !== 'PERSONAL', '需要已初始化的个人版');
  expect(data.capabilities).toEqual(['OWN_PROFILE']);
});

test('个人版保留本人资料和免登录身份，拒绝管理账号', async ({ page, request }) => {
  const me = await request.get('/api/v1/auth/me');
  expect(me.ok()).toBeTruthy();
  expect((await me.json()).data.id).toBeTruthy();
  expect((await request.get('/api/v1/accounts')).status()).toBe(403);
  expect((await (await request.get('/api/v1/auth/allow-registration')).json()).data).toBe(false);
  await page.goto('/my-profile');
  await expect(page.getByTestId('contact-default-badge').first()).toBeVisible();
  await expect(page.locator('body')).not.toContainText(/登录用户名|最后登录|账号状态|修改密码/);
});

test('系统首页和旧用户管理地址只打开数据库设置', async ({ page }) => {
  const requests: string[] = [];
  page.on('request', request => {
    const path = new URL(request.url()).pathname;
    if (/^\/api\/v1\/(accounts|system\/settings)(\/|$)/.test(path)) requests.push(path);
  });
  for (const path of ['/system', '/system/users', '/app-users', '/system-settings/general', '/system/general']) {
    await page.goto(path);
    await expect(page.getByTestId('system-nav-datasource')).toBeVisible();
    await expect(page).toHaveURL(/\/system\/datasource$/);
    await expect(page.getByTestId('system-nav-users')).toHaveCount(0);
    await expect(page.getByTestId('system-nav-general')).toHaveCount(0);
  }
  expect(requests).toEqual([]);
});
