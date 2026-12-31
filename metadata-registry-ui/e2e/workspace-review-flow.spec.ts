import { test, expect } from '@playwright/test';

test('工作空间：类型列中文、详情抽屉可查指称、候选提示含标准原文', async ({ page }) => {
  const itemsResP = page.waitForResponse((r) => r.url().includes('/api/v1/workspace/items') && r.status() === 200);
  await page.goto('/workspace');
  const itemsJson = await (await itemsResP).json();
  const first = itemsJson.data.content[0];
  test.skip(!first, '当前账号工作空间无草稿项可验证');

  const firstRow = page.locator('tbody tr').first();
  await expect(firstRow).toBeVisible();
  const typeCell = firstRow.locator('td').nth(2);
  await expect(typeCell).toContainText(/[\u4e00-\u9fa5]/);
  await expect(typeCell).not.toContainText(/Domain|Element|Property/);

  await firstRow.locator('[data-testid="row-request-candidate"]').hover();
  const popper = page.locator('.el-popper').filter({ hasText: '管理项可由提交人酌情记录为' }).first();
  await expect(popper).toBeVisible();
  await expect(popper).toContainText('管理项可由提交人酌情记录为“不完整”或“候选”注册状态。');
  await expect(popper).not.toContainText('11179');
  await page.mouse.move(0, 0);

  const relRespP = page.waitForResponse(
    (r) => r.url().includes(`/items/${first.itemId}/designation-definition-relationships`) && r.status() === 200,
    { timeout: 10000 },
  );
  await firstRow.locator('.workspace-name-link').click();
  const drawer = page.locator('.workspace-detail-drawer').last();
  await expect(drawer).toBeVisible();
  await expect(drawer.locator('.header-title')).toBeVisible();
  await drawer.getByRole('tab', { name: '指称' }).click();
  await relRespP;
  await page.waitForTimeout(300);
  await expect(drawer).not.toContainText('*** End of File');
  await page.screenshot({ path: '../scratch/workspace-detail-drawer.png' });
  await drawer.locator('.el-drawer__close-btn').click();
  await expect(drawer).toBeHidden();
});

test('工作空间：点修订跳转到原生编辑弹窗并带出完整字段，取消不报错', async ({ page }) => {
  const errors: string[] = [];
  page.on('pageerror', (err) => errors.push(err.message));

  await page.goto('/workspace');
  await page.waitForLoadState('networkidle');
  const firstRow = page.locator('tbody tr').first();
  await expect(firstRow).toBeVisible();
  const reviseBtn = firstRow.locator('[data-testid="row-revise"]');
  await expect(reviseBtn).toBeVisible();
  await reviseBtn.click();

  await page.waitForURL(/edit=/, { timeout: 10000 });
  const dialog = page.locator('.el-dialog.item-form-dialog');
  await expect(dialog).toBeVisible({ timeout: 15000 });
  await page.waitForTimeout(1200);
  const hasDesignationValue = await dialog.locator('input').evaluateAll((inputs) =>
    inputs.some((i) => (i as HTMLInputElement).value.trim().length > 0)
  );
  expect(hasDesignationValue).toBe(true);
  await expect(page).not.toHaveURL(/edit=/);
  await page.screenshot({ path: '../scratch/workspace-revise-native-dialog.png' });

  await dialog.locator('.el-dialog__footer').getByRole('button', { name: '取消' }).click();
  await expect(dialog).toBeHidden();
  expect(errors).toEqual([]);
});
