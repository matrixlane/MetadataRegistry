import { test, expect } from '@playwright/test';

test('值域编辑弹窗许可值默认浏览视图，点编辑仅展开当前一项', async ({ page }) => {
  await page.goto('/value-domains');
  await page.waitForLoadState('networkidle');
  await page.locator('input').first().fill('结核患者发现方式');
  await page.getByRole('button', { name: '搜索' }).click();
  const tr = page.locator('tr', { hasText: '结核患者发现方式代码' }).first();
  await expect(tr).toBeVisible();
  await tr.getByRole('button', { name: '编辑' }).click();
  await page.getByRole('tab', { name: '属性' }).click();

  const pvCard = page.locator('.permissible-value-card');
  await expect(pvCard).toBeVisible();
  await expect(pvCard.locator('.pv-browse-row')).toHaveCount(7);
  await expect(pvCard.locator('.pv-editor-panel')).toHaveCount(0);
  await expect(pvCard.locator('.pv-browse-row .pv-value-text').first()).toHaveText('1');

  await pvCard.locator('.pv-browse-row .pv-edit-btn').first().click();
  await expect(pvCard.locator('.pv-editor-panel')).toHaveCount(1);
  await expect(pvCard.locator('.pv-browse-row')).toHaveCount(6);
  await expect(pvCard.locator('.pv-editor-panel .pv-value-input input')).toHaveValue('1');

  await pvCard.locator('.pv-editor-panel .pv-value-input input').fill('999');
  await pvCard.locator('.pv-editor-panel .pv-cancel-btn').click();
  await expect(pvCard.locator('.pv-editor-panel')).toHaveCount(0);
  await expect(pvCard.locator('.pv-browse-row')).toHaveCount(7);
  await expect(pvCard.locator('.pv-browse-row .pv-value-text').first()).toHaveText('1');
});

test('许可值浏览支持分页与悬浮默认定义，添加取消不留痕', async ({ page }) => {
  await page.goto('/value-domains');
  await page.waitForLoadState('networkidle');
  await page.locator('input[placeholder="搜索标识符或名称"]').fill('CV02.01.101');
  await page.getByRole('button', { name: '搜索' }).click();
  const tr = page.locator('tr', { hasText: 'CV02.01.101' }).first();
  await expect(tr).toBeVisible();
  await tr.getByRole('button', { name: '编辑' }).click();
  await page.getByRole('tab', { name: '属性' }).click();

  const pvCard = page.locator('.permissible-value-card');
  await expect(pvCard.locator('.pv-browse-row')).toHaveCount(10);
  await pvCard.locator('.pv-browse-row').first().hover();
  await expect(page.locator('.pv-default-definition-popper')).toBeVisible();

  await pvCard.locator('.el-pagination .el-pager li', { hasText: '2' }).click();
  await expect(pvCard.locator('.pv-browse-row')).toHaveCount(3);

  const countBefore = await pvCard.locator('.pv-browse-row').count();
  await pvCard.locator('.pv-add-btn').click();
  await expect(pvCard.locator('.pv-editor-panel')).toHaveCount(1);
  await pvCard.locator('.pv-editor-panel .pv-value-input input').fill('TMP-ADD');
  await pvCard.locator('.pv-editor-panel .pv-cancel-btn').click();
  await expect(pvCard.locator('.pv-editor-panel')).toHaveCount(0);
  await pvCard.locator('.el-pagination .el-pager li', { hasText: '2' }).click();
  await expect(pvCard.locator('.pv-browse-row')).toHaveCount(countBefore);

  await page.getByRole('button', { name: '取消' }).click();
  await expect(pvCard).toHaveCount(0);
});
