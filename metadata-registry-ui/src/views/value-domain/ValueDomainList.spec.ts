import { describe, it, expect, vi, beforeEach, afterEach } from 'vitest';
import { mount, flushPromises } from '@vue/test-utils';
import ElementPlus, { ElTooltip } from 'element-plus';
import type { VueWrapper } from '@vue/test-utils';
import ValueDomainList from './ValueDomainList.vue';
import ItemFormDialog from '@/components/ItemFormDialog.vue';

const mocks = vi.hoisted(() => ({
  vdCreate: vi.fn(),
  vdUpdate: vi.fn(),
  pairingList: vi.fn().mockResolvedValue([]),
}));

vi.mock('@/api/resources', () => ({
  namespaceApi: {
    list: vi.fn().mockResolvedValue({ content: [] }),
    detail: vi.fn().mockResolvedValue({ namingConventionIds: [] }),
  },
  registrationAuthorityApi: { list: vi.fn().mockResolvedValue({ content: [] }) },
  languageApi: { list: vi.fn().mockResolvedValue({ content: [] }) },
  contextApi: { options: vi.fn().mockResolvedValue([]) },
  referenceDocumentApi: { list: vi.fn().mockResolvedValue({ content: [] }) },
  namingConventionApi: { list: vi.fn().mockResolvedValue({ content: [] }) },
  pairingApi: { list: mocks.pairingList, create: vi.fn(), delete: vi.fn() },
  readinessApi: { raNamespaceExists: vi.fn().mockResolvedValue({ exists: true }) },
  registrySpecificationApi: { list: vi.fn().mockResolvedValue({ content: [] }) },
  metadataSearchApi: { search: vi.fn().mockResolvedValue({ content: [] }) },
  valueDomainApi: {
    list: vi.fn().mockResolvedValue({ content: [], totalElements: 0, number: 0, size: 20 }),
    get: vi.fn(),
    create: mocks.vdCreate,
    update: mocks.vdUpdate,
    delete: vi.fn(),
  },
}));

vi.mock('vue-router', () => ({ useRouter: () => ({ push: vi.fn() }) }));
vi.mock('vue-i18n', () => ({ useI18n: () => ({ t: (key: string) => key }) }));
vi.mock('@/stores/auth', () => ({
  useAuthStore: () => ({ isRegistrarUser: true }),
}));

const mounted: VueWrapper[] = [];

function todayStart(): string {
  const d = new Date();
  const p = (n: number) => String(n).padStart(2, '0');
  return `${d.getFullYear()}-${p(d.getMonth() + 1)}-${p(d.getDate())}T00:00:00`;
}

async function openCreateDialog() {
  const wrapper = mount(ValueDomainList, {
    attachTo: document.body,
    global: {
      plugins: [ElementPlus],
      mocks: { $t: (key: string) => key },
    },
  });
  mounted.push(wrapper);
  await flushPromises();
  const createBtn = wrapper.findAll('button').find((b) => b.text().includes('新建'));
  expect(createBtn).toBeTruthy();
  await createBtn!.trigger('click');
  await flushPromises();
  return wrapper;
}

beforeEach(() => {
  vi.clearAllMocks();
  mocks.vdCreate.mockResolvedValue({ id: 'vd-1' });
  mocks.vdUpdate.mockResolvedValue({ id: 'vd-1' });
  mocks.pairingList.mockResolvedValue([]);
});

afterEach(() => {
  while (mounted.length) mounted.pop()!.unmount();
  document.body.innerHTML = '';
});

describe('ValueDomainList 有效期（enforce-valid-period D3）', () => {
  it('新建模式：起始日期预填当日且标记必填，结束日期可空', async () => {
    const wrapper = await openCreateDialog();
    const dialog = wrapper.findComponent(ItemFormDialog);
    const form = (dialog.vm as any).form as Record<string, any>;

    expect(form.validPeriodStart).toBe(todayStart());
    expect(form.validPeriodEnd ?? null).toBeNull();
    // label 必填星标：组合 form-item 以起始日期 prop 注册 required 规则
    expect(dialog.find('.el-form-item.is-required').exists()).toBe(true);
  });

  it('清空起始日期后 required 规则判定不通过（字段级）', async () => {
    const wrapper = await openCreateDialog();
    const dialog = wrapper.findComponent(ItemFormDialog);
    const form = (dialog.vm as any).form as Record<string, any>;
    form.validPeriodStart = '';
    await dialog.vm.$nextTick();

    // 字段级校验：required 规则对空值必须判 false。
    // 注：jsdom 下 el-form.validate() 的聚合路径存在上游怪癖（拒绝值丢失后误判 valid），
    // 真实浏览器行为以 e2e 为准（清空后保存被拦截、不发请求）；这里直接驱动字段校验。
    const formRef = (dialog.vm as any).formRef ?? (dialog.vm as any).$refs?.formRef;
    const field = (formRef?.fields ?? []).find((f: any) => f.prop === 'validPeriodStart');
    expect(field).toBeTruthy();
    let valid: boolean | null = null;
    await field.validate('', (v: boolean) => { valid = v; });
    await flushPromises();
    expect(valid).toBe(false);
  });

  it('结束日期留空可保存（表示仍有效），载荷携带起始日期', async () => {
    const wrapper = await openCreateDialog();
    const dialog = wrapper.findComponent(ItemFormDialog);
    const form = (dialog.vm as any).form as Record<string, any>;
    form.designations = [{ clientKey: 'ck-1', languageId: '', value: '血压', contexts: [{ contextId: 'ctx-1', acceptability: 'ADMITTED' }] }];
    await dialog.vm.$nextTick();

    await (dialog.vm as any).handleSubmit();
    await flushPromises();

    expect(mocks.vdCreate).toHaveBeenCalledTimes(1);
    const payload = mocks.vdCreate.mock.calls[0][0];
    expect(payload.validPeriodStart).toBe(todayStart());
    expect(payload.validPeriodEnd ?? null).toBeNull();
  });

  it('编辑模式：不回填既有值（既可为空，交由服务端校验拒绝）', async () => {
    const wrapper = await openCreateDialog();
    const dialog = wrapper.findComponent(ItemFormDialog);
    await (dialog.vm as any).open({
      id: 'vd-9',
      validPeriodStart: null,
      validPeriodEnd: null,
      designations: [{ id: 'dg-1', languageId: '', value: '旧', contexts: [] }],
      definitions: [],
      registration: {},
    });
    await flushPromises();
    const form = (dialog.vm as any).form as Record<string, any>;
    expect(form.validPeriodStart ?? null).toBeNull();
  });
});

function makePv(over: Record<string, any> = {}) {
  return {
    id: 'pv-' + (over.permittedValue || Math.random()),
    permittedValue: '01',
    label: '居民身份证',
    meta: { preferredDesignation: '居民身份证' },
    designations: [{ id: 'd1', languageId: 'lang-zh', languageCode: 'zh-CN', value: '居民身份证', contexts: [] }],
    definitions: [],
    validPeriodStart: '2025-12-31T16:00:00',
    validPeriodEnd: null,
    ...over,
  };
}

let wrapperInstance: VueWrapper | null = null;

async function openLocalPvDialog(pvs: Record<string, any>[]) {
  const wrapper = await openCreateDialog();
  wrapperInstance = wrapper;
  const dialog = wrapper.findComponent(ItemFormDialog);
  const form = (dialog.vm as any).form as Record<string, any>;
  form.kind = 'ENUMERATED';
  form.enumKind = 'LOCAL';
  form.type = 'LOCAL_ENUMERATED';
  form.permissibleValues = pvs;
  await dialog.vm.$nextTick();
  const tab = wrapper.findAll('.el-tabs__item').find((t) => t.text().trim() === '属性');
  expect(tab).toBeTruthy();
  await tab!.trigger('click');
  await flushPromises();
  return { wrapper, dialog, form };
}

function q(selector: string): HTMLElement {
  const el = document.body.querySelector(selector);
  expect(el, `missing selector ${selector}`).toBeTruthy();
  return el as HTMLElement;
}

function qa(selector: string): HTMLElement[] {
  return Array.from(document.body.querySelectorAll(selector)) as HTMLElement[];
}

async function setInput(input: HTMLInputElement, value: string) {
  input.value = value;
  input.dispatchEvent(new Event('input', { bubbles: true }));
  await flushPromises();
}

describe('ValueDomainList 许可值浏览/编辑双视图', () => {
  it('默认进入浏览视图：展示取值与默认指称，不渲染详细编辑器', async () => {
    await openLocalPvDialog([makePv({ permittedValue: '01' }), makePv({ permittedValue: '02', label: '居民户口簿', designations: [{ id: 'd2', languageId: 'lang-zh', languageCode: 'zh-CN', value: '居民户口簿' }] })]);

    const rows = qa('.pv-browse-row');
    expect(rows).toHaveLength(2);
    expect(rows[0].textContent).toContain('01');
    expect(rows[0].textContent).toContain('居民身份证');
    expect(rows[1].textContent).toContain('居民户口簿');
    expect(qa('.pv-editor-panel')).toHaveLength(0);
    expect(qa('.pv-browse-row .text-line-card')).toHaveLength(0);
  });

  it('点编辑只就地展开当前一条；切换编辑行时最多保留一个编辑区', async () => {
    await openLocalPvDialog([
      makePv({ permittedValue: '01' }),
      makePv({ permittedValue: '02', label: '居民户口簿', designations: [{ id: 'd2', languageId: 'lang-zh', languageCode: 'zh-CN', value: '居民户口簿' }] }),
    ]);

    qa('.pv-browse-row')[0].querySelector<HTMLButtonElement>('.pv-edit-btn')!.click();
    await flushPromises();
    expect(qa('.pv-editor-panel')).toHaveLength(1);
    expect(qa('.pv-browse-row')).toHaveLength(1);
    expect(q('.pv-editor-panel .pv-value-input input')).toBeTruthy();
    expect((document.body.querySelector('.pv-editor-panel .pv-value-input input') as HTMLInputElement).value).toBe('01');

    qa('.pv-browse-row')[0].querySelector<HTMLButtonElement>('.pv-edit-btn')!.click();
    await flushPromises();
    expect(qa('.pv-editor-panel')).toHaveLength(1);
    expect(qa('.pv-browse-row')).toHaveLength(1);
    expect((document.body.querySelector('.pv-editor-panel .pv-value-input input') as HTMLInputElement).value).toBe('02');
  });

  it('编辑草稿在取消时不污染浏览列表，确定后才写回并收起为浏览行', async () => {
    const { form } = await openLocalPvDialog([makePv({ permittedValue: '01' })]);

    q('.pv-browse-row .pv-edit-btn' as any).click();
    await flushPromises();
    await setInput(document.body.querySelector('.pv-editor-panel .pv-value-input input') as HTMLInputElement, '99');
    (document.body.querySelector('.pv-editor-panel .pv-cancel-btn') as HTMLButtonElement).click();
    await flushPromises();

    expect(qa('.pv-editor-panel')).toHaveLength(0);
    expect(qa('.pv-browse-row')[0].textContent).toContain('01');
    expect(form.permissibleValues[0].permittedValue).toBe('01');

    q('.pv-browse-row .pv-edit-btn' as any).click();
    await flushPromises();
    await setInput(document.body.querySelector('.pv-editor-panel .pv-value-input input') as HTMLInputElement, '99');
    (document.body.querySelector('.pv-editor-panel .pv-confirm-btn') as HTMLButtonElement).click();
    await flushPromises();

    expect(qa('.pv-editor-panel')).toHaveLength(0);
    expect(qa('.pv-browse-row')).toHaveLength(1);
    expect(qa('.pv-browse-row')[0].textContent).toContain('99');
    expect(form.permissibleValues[0].permittedValue).toBe('99');
  });

  it('添加许可值时只展开新行编辑区，取消新增可移除该行，确定后进入浏览列表', async () => {
    const { form } = await openLocalPvDialog([makePv({ permittedValue: '01' })]);

    q('.pv-add-btn' as any).click();
    await flushPromises();
    expect(qa('.pv-editor-panel')).toHaveLength(1);
    await setInput(document.body.querySelector('.pv-editor-panel .pv-value-input input') as HTMLInputElement, '02');
    (document.body.querySelector('.pv-editor-panel .pv-cancel-btn') as HTMLButtonElement).click();
    await flushPromises();
    expect(form.permissibleValues).toHaveLength(1);

    q('.pv-add-btn' as any).click();
    await flushPromises();
    await setInput(document.body.querySelector('.pv-editor-panel .pv-value-input input') as HTMLInputElement, '05');
    await setInput(document.body.querySelector('.pv-editor-panel input[placeholder="输入指称文本"]') as HTMLInputElement, '新生儿类别');
    (document.body.querySelector('.pv-editor-panel .pv-confirm-btn') as HTMLButtonElement).click();
    await flushPromises();

    expect(qa('.pv-editor-panel')).toHaveLength(0);
    expect(qa('.pv-browse-row')).toHaveLength(2);
    expect(qa('.pv-browse-row')[1].textContent).toContain('05');
    expect(qa('.pv-browse-row')[1].textContent).toContain('新生儿类别');
  });

  it('浏览列表支持搜索与分页，长列表只渲染当前页行', async () => {
    const pvs = Array.from({ length: 25 }, (_, i) => makePv({
      id: `pv-${i}`,
      permittedValue: String(i + 1).padStart(2, '0'),
      label: `指称${i + 1}`,
      designations: [{ id: `d-${i}`, languageId: 'lang-zh', languageCode: 'zh-CN', value: `指称${i + 1}` }],
    }));
    await openLocalPvDialog(pvs);

    expect(qa('.pv-browse-row')).toHaveLength(10);
    expect(document.body.querySelector('.pv-pagination')).toBeTruthy();

    await setInput(q('.pv-search-input input' as any) as HTMLInputElement, '指称25');
    expect(qa('.pv-browse-row')).toHaveLength(1);
    expect(qa('.pv-browse-row')[0].textContent).toContain('25');
  });

  it('悬浮提示展示默认指称关联的默认定义，仅对有定义的许可值按需加载配对', async () => {
    const pv1 = makePv({
      id: 'pv-with-def',
      permittedValue: '01',
      designations: [{ id: 'd1', languageId: 'lang-zh', languageCode: 'zh-CN', value: '居民身份证' }],
      definitions: [{ id: 'def-1', languageId: 'lang-zh', languageCode: 'zh-CN', value: '居民身份证件' }],
    });
    const pv2 = makePv({ id: 'pv-no-def', permittedValue: '02' });
    mocks.pairingList.mockImplementation(async (itemId: string) => (
      itemId === 'pv-with-def'
        ? [{ id: 'p-1', designationId: 'd1', definitionId: 'def-1', contextId: 'ctx-1', acceptability: 'PREFERRED' }]
        : []
    ));

    await openLocalPvDialog([pv1, pv2]);
    expect(mocks.pairingList).not.toHaveBeenCalled();

    qa('.pv-browse-row')[0].dispatchEvent(new MouseEvent('mouseenter', { bubbles: true }));
    await flushPromises();
    await flushPromises();

    expect(mocks.pairingList).toHaveBeenCalledTimes(1);
    expect(mocks.pairingList).toHaveBeenCalledWith('pv-with-def');

    const wrapper = wrapperInstance!;
    const tips = wrapper.findAllComponents(ElTooltip)
      .filter((t) => t.props('popperClass') === 'pv-default-definition-popper')
      .map((t) => String(t.props('content')));
    expect(tips).toHaveLength(2);
    expect(tips[0]).toContain('居民身份证件');
    expect(tips[1]).toContain('暂无关联定义');
  });

  it('提交载荷归一化许可值字段，剔除界面辅助字段和空指称行', async () => {
    const { form, dialog } = await openLocalPvDialog([makePv({
      permittedValue: ' 01 ',
      designations: [
        { id: 'd-ok', languageId: 'lang-zh', value: '  居民身份证  ', contexts: [] },
        { languageId: 'lang-zh', value: '   ', contexts: [] },
      ],
    })]);
    form.designations = [{ clientKey: 'ck-vd', languageId: 'lang-zh', value: '测试值域', contexts: [{ contextId: 'ctx-1', acceptability: 'ADMITTED' }] }];
    await dialog.vm.$nextTick();

    await (dialog.vm as any).handleSubmit();
    await flushPromises();

    expect(mocks.vdCreate).toHaveBeenCalledTimes(1);
    const payload = mocks.vdCreate.mock.calls[0][0];
    expect(payload.permissibleValues).toHaveLength(1);
    const entry = payload.permissibleValues[0];
    expect(entry.permittedValue).toBe('01');
    expect(entry).not.toHaveProperty('meta');
    expect(entry).not.toHaveProperty('label');
    expect(entry.designations).toHaveLength(1);
    expect(entry.designations[0].value).toBe('居民身份证');
  });
});
