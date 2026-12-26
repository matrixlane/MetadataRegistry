import { describe, it, expect, vi, beforeEach } from 'vitest';
import { mount, flushPromises } from '@vue/test-utils';
import ElementPlus from 'element-plus';
import NamespaceList from './NamespaceList.vue';
import DataTablePage from '@/components/DataTablePage.vue';
import ResourceFormDialog from '@/components/ResourceFormDialog.vue';
import MultilingualTextEditor from '@/components/MultilingualTextEditor.vue';

const { namespaceApi, organizationApi, namingConventionApi } = vi.hoisted(() => ({
  namespaceApi: {
    list: vi.fn().mockResolvedValue({ content: [], totalElements: 0 }),
    detail: vi.fn(),
    create: vi.fn().mockResolvedValue({}),
    update: vi.fn().mockResolvedValue({}),
    delete: vi.fn().mockResolvedValue({}),
    deletionCheck: vi.fn().mockResolvedValue({ hasIdentifiers: false, count: 0 }),
  },
  organizationApi: {
    list: vi.fn().mockResolvedValue({ content: [], totalElements: 0 }),
  },
  namingConventionApi: {
    list: vi.fn().mockResolvedValue({
      content: [{ id: 'nc-1', label: 'NC 1', scopeRule: '.*' }],
      totalElements: 1,
    }),
  },
}));

vi.mock('@/api/resources', () => ({
  namespaceApi,
  organizationApi,
  namingConventionApi,
  languageApi: { list: vi.fn().mockResolvedValue({ content: [], totalElements: 0 }) },
  contextApi: { options: vi.fn().mockResolvedValue([]) },
  referenceDocumentApi: { list: vi.fn().mockResolvedValue({ content: [], totalElements: 0 }) },
  registrySpecificationApi: { list: vi.fn().mockResolvedValue({ content: [] }) },
}));

vi.mock('@/api/identifierStrategy', () => ({
  identifierStrategyApi: {
    view: vi.fn(),
    saveDraft: vi.fn(),
    publish: vi.fn(),
    disable: vi.fn(),
    backfill: vi.fn(),
  },
}));

vi.mock('vue-i18n', () => ({
  useI18n: () => ({ t: (key: string) => key }),
}));

describe('NamespaceList', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    namespaceApi.list.mockResolvedValue({ content: [], totalElements: 0 });
    organizationApi.list.mockResolvedValue({ content: [], totalElements: 0 });
    namingConventionApi.list.mockResolvedValue({
      content: [{ id: 'nc-1', label: 'NC 1', scopeRule: '.*' }],
      totalElements: 1,
    });
  });

  it('点击新建能正常打开弹窗、初始化数组字段且不抛出运行时异常', async () => {
    const errors: unknown[] = [];
    const wrapper = mount(NamespaceList, {
      global: {
        plugins: [ElementPlus],
        mocks: { $t: (key: string) => key },
        config: {
          errorHandler(err) {
            errors.push(err);
          },
        },
      },
    });
    await flushPromises();

    wrapper.findComponent(DataTablePage).vm.$emit('create');
    await flushPromises();

    expect(errors).toEqual([]);
    const dialog = wrapper.findComponent(ResourceFormDialog);
    expect(dialog.exists()).toBe(true);

    const editors = wrapper.findAllComponents(MultilingualTextEditor);
    expect(editors.length).toBe(2);
    expect(editors[0].props('modelValue')).toEqual([]);
    expect(editors[1].props('modelValue')).toEqual([]);

    // 能够正常点击添加指称行
    await editors[0].find('.add-row-button').trigger('click');
    await flushPromises();
    expect(errors).toEqual([]);
    expect(editors[0].props('modelValue')).toHaveLength(1);
  });

  it('新建提交携带初始化字段调用 namespaceApi.create', async () => {
    const wrapper = mount(NamespaceList, {
      global: {
        plugins: [ElementPlus],
        mocks: { $t: (key: string) => key },
      },
    });
    await flushPromises();

    wrapper.findComponent(DataTablePage).vm.$emit('create');
    await flushPromises();

    const submitFn = wrapper.findComponent(ResourceFormDialog).props('submitFn') as (
      data: Record<string, unknown>,
    ) => Promise<unknown>;
    await submitFn({
      designations: [{ languageId: 'lang-1', value: '测试命名空间' }],
      definitions: [],
      namingConventionIds: [],
      identifierInputMode: 'AUTO_WITH_OVERRIDE',
      versionInputMode: 'AUTO_WITH_OVERRIDE',
      versioningPolicy: 'SEMVER',
      manualIdentifierPattern: '',
    });

    expect(namespaceApi.create).toHaveBeenCalledTimes(1);
    const payload = namespaceApi.create.mock.calls[0][0] as Record<string, unknown>;
    expect(payload.designations).toEqual([{ languageId: 'lang-1', value: '测试命名空间' }]);
    expect(payload.definitions).toEqual([]);
    expect(payload.namingConventionIds).toEqual([]);
  });
});
