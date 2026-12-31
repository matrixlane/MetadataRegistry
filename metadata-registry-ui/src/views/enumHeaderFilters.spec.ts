import { describe, it, expect, vi, beforeEach, afterEach } from 'vitest';
import { mount, flushPromises } from '@vue/test-utils';
import ElementPlus, { ElTable, ElTableColumn } from 'element-plus';
import { createI18n } from 'vue-i18n';
import { createPinia } from 'pinia';
import { createRouter, createMemoryHistory } from 'vue-router';
import type { VueWrapper } from '@vue/test-utils';
import zhCN from '@/i18n/zh-CN.json';

vi.mock('@/utils/request', () => ({
  default: { get: vi.fn(), post: vi.fn(), put: vi.fn(), delete: vi.fn() },
  withSilentErrors: vi.fn((fn: () => unknown) => fn()),
}));

vi.mock('@/api/resources', async (importOriginal) => {
  const actual = await importOriginal<typeof import('@/api/resources')>();
  const makeCrud = () => ({
    list: vi.fn().mockResolvedValue({ content: [], page: 0, size: 20, totalElements: 0, totalPages: 0 }),
    get: vi.fn().mockResolvedValue({}),
    create: vi.fn(),
    update: vi.fn(),
    delete: vi.fn().mockResolvedValue(undefined),
  });
  return {
    ...actual,
    conceptualDomainApi: { ...actual.conceptualDomainApi, ...makeCrud() },
    valueDomainApi: { ...actual.valueDomainApi, ...makeCrud() },
    dataElementApi: { ...actual.dataElementApi, ...makeCrud() },
    dataElementConceptApi: { ...actual.dataElementConceptApi, ...makeCrud() },
    objectClassApi: { ...actual.objectClassApi, ...makeCrud() },
    propertyApi: { ...actual.propertyApi, ...makeCrud() },
    dataTypeApi: { ...actual.dataTypeApi, ...makeCrud() },
    dataTypeSchemeApi: { ...actual.dataTypeSchemeApi, ...makeCrud() },
    valueMeaningApi: { ...actual.valueMeaningApi, ...makeCrud() },
    contextApi: { ...actual.contextApi, ...makeCrud() },
    namingConventionApi: { ...actual.namingConventionApi, ...makeCrud() },
  };
});

vi.mock('@/composables/useAutoOpenEdit', () => ({ useAutoOpenEdit: vi.fn() }));
vi.mock('@/composables/useRegistryDefaultLanguage', () => ({
  useRegistryDefaultLanguage: () => ({ defaultLanguageId: null }),
}));

const i18n = createI18n({ legacy: false, locale: 'zh-CN', messages: { 'zh-CN': zhCN as any } });
const pinia = createPinia();
const router = createRouter({ history: createMemoryHistory(), routes: [] });

const mounted: VueWrapper[] = [];

afterEach(() => {
  while (mounted.length) mounted.pop()!.unmount();
  document.body.innerHTML = '';
});

beforeEach(() => {
  vi.clearAllMocks();
});

async function mountPage(loader: () => Promise<any>) {
  const mod = await loader();
  const wrapper = mount(mod.default, {
    attachTo: document.body,
    global: {
      plugins: [ElementPlus, i18n, pinia, router],
      stubs: {
        ItemFormDialog: true,
        ResourceFormDialog: true,
        SmartItemPicker: true,
        ItemAssociationsPanel: true,
        DesignationDefinitionSection: true,
        ContextUsageDialog: true,
        SchemeReferenceSelect: true,
        MultilingualTextEditor: true,
        ItemRegistrationSection: true,
      },
    },
  });
  mounted.push(wrapper);
  await flushPromises();
  return wrapper;
}

function columnsOf(wrapper: VueWrapper) {
  return wrapper.findAllComponents(ElTableColumn).map((c) => c.props() as Record<string, any>);
}

const EXPECTED_STATUSES = [
  'INCOMPLETE', 'CANDIDATE', 'RECORDED', 'QUALIFIED', 'STANDARD',
  'PREFERRED_STANDARD', 'SUPERSEDED', 'RETIRED', 'HISTORICAL', 'APPLICATION',
];

describe('11 个 Item 实体列表页枚举列表头筛选配置', () => {
  const statusOnlyPages: Array<[string, () => Promise<any>]> = [
    ['数据元', () => import('./data-element/DataElementList.vue')],
    ['数据元概念', () => import('./data-element-concept/DataElementConceptList.vue')],
    ['对象类', () => import('./object-class/ObjectClassList.vue')],
    ['特性', () => import('./property/PropertyList.vue')],
    ['数据类型', () => import('./data-type/DataTypeList.vue')],
    ['数据类型方案', () => import('./data-type-scheme/DataTypeSchemeList.vue')],
    ['值含义', () => import('./value-meaning/ValueMeaningList.vue')],
    ['上下文', () => import('./context/ContextList.vue')],
    ['命名规范', () => import('./naming-convention/NamingConventionList.vue')],
  ];

  it.each(statusOnlyPages)('%s 状态列提供 column-key=status 的全部状态筛选且无 filterMethod', async (_name, loader) => {
    const cols = columnsOf(await mountPage(loader));
    const statusCol = cols.find((c) => c.columnKey === 'status');
    expect(statusCol, '应存在 column-key="status" 的状态列').toBeTruthy();
    expect(statusCol!.prop).toBe('meta.registrationStatus');
    expect(statusCol!.filterMethod).toBeUndefined();
    expect((statusCol!.filters as any[]).map((f) => f.value)).toEqual(EXPECTED_STATUSES);
    expect((statusCol!.filters as any[]).find((f) => f.value === 'INCOMPLETE')?.text).toBe('不完整');
  });

  it.each([
    ['概念域', () => import('./conceptual-domain/ConceptualDomainList.vue')],
    ['值域', () => import('./value-domain/ValueDomainList.vue')],
  ] as Array<[string, () => Promise<any>]>)('%s 类型列与状态列均支持表头筛选', async (_name, loader) => {
    const cols = columnsOf(await mountPage(loader));
    const typeCol = cols.find((c) => c.columnKey === 'type');
    expect(typeCol).toBeTruthy();
    expect(typeCol!.prop).toBe('type');
    expect(typeCol!.filterMethod).toBeUndefined();
    expect((typeCol!.filters as any[]).map((f) => f.value)).toEqual(['DESCRIBED', 'LOCAL_ENUMERATED', 'REFERENCE_ENUMERATED']);
    expect((typeCol!.filters as any[]).map((f) => f.text)).toEqual(['描述型', '本地枚举型', '引用枚举型']);

    const statusCol = cols.find((c) => c.columnKey === 'status');
    expect(statusCol).toBeTruthy();
    expect(statusCol!.prop).toBe('meta.registrationStatus');
    expect(statusCol!.filterMethod).toBeUndefined();
    expect((statusCol!.filters as any[]).map((f) => f.value)).toEqual(EXPECTED_STATUSES);
  });
});

describe('值域「数据类型」列动态表头筛选', () => {
  it('动态加载数据类型候选并展示与单元格标签一致的选项', async () => {
    const { dataTypeApi } = await import('@/api/resources');
    vi.mocked(dataTypeApi.list).mockResolvedValue({
      content: [
        { id: 'dt-s1', label: 'S1 字符型' },
        { id: 'dt-n', label: 'N 数值型' },
      ],
      page: 0, size: 200, totalElements: 2, totalPages: 1,
    } as any);

    const wrapper = await mountPage(() => import('./value-domain/ValueDomainList.vue'));
    await flushPromises();

    const col = columnsOf(wrapper).find((c) => c.columnKey === 'dataTypeId');
    expect(col, '数据类型列应配置 column-key="dataTypeId"').toBeTruthy();
    expect(col!.prop).toBe('dataTypeLabel');
    expect(col!.filterMethod).toBeUndefined();
    expect(col!.filters).toEqual([
      { text: 'S1 字符型', value: 'dt-s1' },
      { text: 'N 数值型', value: 'dt-n' },
    ]);
  });

  it('数据类型超过单页时循环拉全候选', async () => {
    const { dataTypeApi } = await import('@/api/resources');
    vi.mocked(dataTypeApi.list).mockImplementation(async (params?: any) => {
      const page = params?.page ?? 0;
      return (page === 0
        ? { content: [{ id: 'dt-a', label: '类型甲' }], page: 0, size: 1, totalElements: 2, totalPages: 2 }
        : { content: [{ id: 'dt-b', label: '类型乙' }], page: 1, size: 1, totalElements: 2, totalPages: 2 }) as any;
    });

    const wrapper = await mountPage(() => import('./value-domain/ValueDomainList.vue'));
    await flushPromises();

    const col = columnsOf(wrapper).find((c) => c.columnKey === 'dataTypeId');
    expect((col?.filters as any[] | undefined)?.map((f) => f.text)).toEqual(['类型甲', '类型乙']);
  });

  it('数据类型表头有筛选触发器，选择后透传逗号拼接 dataTypeId 并回到第 1 页', async () => {
    const { dataTypeApi, valueDomainApi } = await import('@/api/resources');
    vi.mocked(dataTypeApi.list).mockResolvedValue({
      content: [{ id: 'dt-s1', label: 'S1 字符型' }, { id: 'dt-n', label: 'N 数值型' }],
      page: 0, size: 200, totalElements: 2, totalPages: 1,
    } as any);

    const wrapper = await mountPage(() => import('./value-domain/ValueDomainList.vue'));
    await flushPromises();

    const th = wrapper.findAll('.el-table__header-wrapper th').find((t) => t.text().includes('数据类型'));
    expect(th).toBeTruthy();
    expect(th!.find('.el-table__column-filter-trigger').exists()).toBe(true);

    vi.mocked(valueDomainApi.list).mockClear();
    wrapper.findComponent(ElTable).vm.$emit('filter-change', { dataTypeId: ['dt-s1', 'dt-n'] });
    await flushPromises();
    expect(vi.mocked(valueDomainApi.list).mock.calls.at(-1)![0]).toMatchObject({
      dataTypeId: 'dt-s1,dt-n', page: 0,
    });

    wrapper.findComponent(ElTable).vm.$emit('filter-change', { dataTypeId: ['dt-n'] });
    await flushPromises();
    expect(vi.mocked(valueDomainApi.list).mock.calls.at(-1)![0]).toMatchObject({ dataTypeId: 'dt-n' });
  });
});
