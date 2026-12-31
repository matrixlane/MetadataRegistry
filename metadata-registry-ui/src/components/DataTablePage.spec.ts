import { describe, it, expect, vi, beforeEach, afterEach } from 'vitest';
import { mount, flushPromises } from '@vue/test-utils';
import ElementPlus, { ElTable, ElMessage, ElMessageBox } from 'element-plus';
import { createI18n } from 'vue-i18n';
import type { VueWrapper } from '@vue/test-utils';
import DataTablePage from './DataTablePage.vue';
import zhCN from '@/i18n/zh-CN.json';

vi.mock('@/utils/request', () => ({
  withSilentErrors: vi.fn((fn: () => unknown) => fn()),
}));

const i18n = createI18n({
  legacy: false,
  locale: 'zh-CN',
  messages: { 'zh-CN': zhCN },
});

const confirmSpy = vi.spyOn(ElMessageBox, 'confirm');
const successSpy = vi.spyOn(ElMessage, 'success');
const warningSpy = vi.spyOn(ElMessage, 'warning');

const PAGE = {
  content: [
    { id: '1', name: '甲' },
    { id: '2', name: '乙' },
  ],
  totalElements: 2,
  number: 0,
  size: 20,
};

const mounted: VueWrapper[] = [];

function mountTable(props: Record<string, unknown> = {}, slots: Record<string, string> = {}) {
  const wrapper = mount(DataTablePage, {
    attachTo: document.body,
    props: { fetchFn: vi.fn().mockResolvedValue(PAGE), ...props },
    global: { plugins: [ElementPlus, i18n] },
    slots: {
      columns: `<el-table-column prop="name" label="名称" />`,
      ...slots,
    },
  });
  mounted.push(wrapper);
  return wrapper;
}

/** 直接驱动 el-table 的 selection-change（等价于勾选行） */
function selectRows(wrapper: VueWrapper, rows: Record<string, unknown>[]) {
  wrapper.findComponent(ElTable).vm.$emit('selection-change', rows);
}

async function clickBatchDelete(wrapper: VueWrapper) {
  const btn = wrapper.findAll('button').find((b) => b.text().includes('批量删除'));
  expect(btn).toBeTruthy();
  await btn!.trigger('click');
  await flushPromises();
}

beforeEach(() => {
  vi.clearAllMocks();
  confirmSpy.mockResolvedValue(undefined as never);
});

afterEach(() => {
  while (mounted.length) mounted.pop()!.unmount();
  document.body.innerHTML = '';
});

describe('DataTablePage 批量删除', () => {
  it('未传 deleteFn：不渲染多选列与批量入口', async () => {
    const wrapper = mountTable();
    await flushPromises();

    expect(wrapper.find('.batch-bar').exists()).toBe(false);
    // 表头无 selection 列的复选框
    expect(wrapper.find('.el-table__header-wrapper .el-checkbox').exists()).toBe(false);
  });

  it('传入 selectable：渲染多选列但不渲染批量删除条，勾选后向父组件抛出 selection-change', async () => {
    const wrapper = mountTable({ selectable: true });
    await flushPromises();

    expect(wrapper.find('.batch-bar').exists()).toBe(false);
    expect(wrapper.find('.el-table__header-wrapper .el-checkbox').exists()).toBe(true);

    const rows = [{ id: '1' }, { id: '2' }];
    selectRows(wrapper, rows);
    await wrapper.vm.$nextTick();

    expect(wrapper.emitted('selection-change')?.[0]).toEqual([rows]);
    expect((wrapper.vm as any).selectedRows).toEqual(rows);
  });

  it('传入 deleteFn：渲染多选列与批量条，勾选后确认删除→按 id 调用→成功汇总→重新取数', async () => {
    const fetchFn = vi.fn().mockResolvedValue(PAGE);
    const deleteFn = vi.fn().mockResolvedValue(undefined);
    const wrapper = mountTable({ fetchFn, deleteFn });
    await flushPromises();

    expect(wrapper.find('.batch-bar').exists()).toBe(true);
    expect(wrapper.find('.el-table__header-wrapper .el-checkbox').exists()).toBe(true);

    const btn = wrapper.findAll('button').find((b) => b.text().includes('批量删除'));
    expect((btn!.element as HTMLButtonElement).disabled).toBe(true);

    selectRows(wrapper, [{ id: '1' }, { id: '2' }]);
    await wrapper.vm.$nextTick();
    expect(wrapper.find('.batch-bar-text').text()).toContain('已选 2 条');

    await clickBatchDelete(wrapper);

    expect(confirmSpy).toHaveBeenCalledWith('确认删除选中的 2 条记录？', '提示', { type: 'warning' });
    expect(deleteFn.mock.calls.map((c) => c[0]).sort()).toEqual(['1', '2']);
    expect(successSpy).toHaveBeenCalledWith('已删除 2 条记录');
    expect(fetchFn).toHaveBeenCalledTimes(2);
  });

  it('部分失败：warning 汇总首条原因且仍重新取数', async () => {
    const fetchFn = vi.fn().mockResolvedValue(PAGE);
    const deleteFn = vi
      .fn()
      .mockResolvedValueOnce(undefined)
      .mockRejectedValueOnce(new Error('被引用，无法删除'));
    const wrapper = mountTable({ fetchFn, deleteFn });
    await flushPromises();

    selectRows(wrapper, [{ id: '1' }, { id: '2' }]);
    await wrapper.vm.$nextTick();
    await clickBatchDelete(wrapper);

    expect(warningSpy).toHaveBeenCalledWith('成功 1 条，失败 1 条：被引用，无法删除');
    expect(successSpy).not.toHaveBeenCalled();
    expect(fetchFn).toHaveBeenCalledTimes(2);
  });

  it('用户取消确认：不调用 deleteFn，不重新取数', async () => {
    const fetchFn = vi.fn().mockResolvedValue(PAGE);
    const deleteFn = vi.fn().mockResolvedValue(undefined);
    confirmSpy.mockRejectedValue('cancel' as never);
    const wrapper = mountTable({ fetchFn, deleteFn });
    await flushPromises();

    selectRows(wrapper, [{ id: '1' }]);
    await wrapper.vm.$nextTick();
    await clickBatchDelete(wrapper);

    expect(deleteFn).not.toHaveBeenCalled();
    expect(fetchFn).toHaveBeenCalledTimes(1);
  });
});

describe('DataTablePage 自定义批量条', () => {
  it('未传 #batch-actions：不渲染批量条', async () => {
    const wrapper = mountTable({ selectable: true });
    await flushPromises();

    expect(wrapper.find('.batch-bar').exists()).toBe(false);

    selectRows(wrapper, [{ id: '1' }]);
    await wrapper.vm.$nextTick();

    expect(wrapper.find('.batch-bar').exists()).toBe(false);
  });

  it('传 #batch-actions 插槽：勾选后渲染批量条，表格仍然可见且插槽内容出现', async () => {
    const wrapper = mountTable(
      { selectable: true },
      {
        'batch-actions': `<el-button data-testid="custom-batch-btn">批量提交</el-button>`,
      }
    );
    await flushPromises();

    expect(wrapper.find('.batch-bar').exists()).toBe(false);

    selectRows(wrapper, [{ id: '1' }, { id: '2' }]);
    await wrapper.vm.$nextTick();

    expect(wrapper.find('.batch-bar').exists()).toBe(true);
    expect(wrapper.find('.batch-bar-text').text()).toContain('已选 2 条');
    expect(wrapper.find('[data-testid="custom-batch-btn"]').exists()).toBe(true);
    expect(wrapper.find('.el-table').exists()).toBe(true);
  });

  it('批量条显隐跟随选中行变化：取消勾选后批量条隐藏', async () => {
    const wrapper = mountTable(
      { selectable: true },
      {
        'batch-actions': `<el-button data-testid="custom-batch-btn">批量提交</el-button>`,
      }
    );
    await flushPromises();

    selectRows(wrapper, [{ id: '1' }]);
    await wrapper.vm.$nextTick();
    expect(wrapper.find('.batch-bar').exists()).toBe(true);

    selectRows(wrapper, []);
    await wrapper.vm.$nextTick();
    expect(wrapper.find('.batch-bar').exists()).toBe(false);
  });
});

describe('DataTablePage 远程表头枚举筛选', () => {
  it('filter-change 将单选与多选值按 column-key 逗号拼接并回到第 1 页请求', async () => {
    const fetchFn = vi.fn().mockResolvedValue(PAGE);
    const wrapper = mountTable(
      { fetchFn },
      {
        columns: `
          <el-table-column prop="meta.registrationStatus" column-key="status" label="状态" :filters="[{ text: '不完整', value: 'INCOMPLETE' }, { text: '已记录', value: 'RECORDED' }]" />
          <el-table-column prop="type" column-key="type" label="类型" :filters="[{ text: '描述型', value: 'DESCRIBED' }, { text: '本地枚举型', value: 'LOCAL_ENUMERATED' }]" />
        `,
      }
    );
    await flushPromises();
    expect(fetchFn).toHaveBeenLastCalledWith(expect.objectContaining({ page: 0 }));

    wrapper.findComponent(ElTable).vm.$emit('filter-change', {
      status: ['INCOMPLETE', 'RECORDED'],
      type: ['LOCAL_ENUMERATED'],
    });
    await flushPromises();

    const lastParams = fetchFn.mock.calls.at(-1)![0] as Record<string, unknown>;
    expect(lastParams.status).toBe('INCOMPLETE,RECORDED');
    expect(lastParams.type).toBe('LOCAL_ENUMERATED');
    expect(lastParams.page).toBe(0);
  });

  it('空数组清空该列筛选参数；翻页保留已生效筛选', async () => {
    const fetchFn = vi.fn().mockResolvedValue({ ...PAGE, totalElements: 45 });
    const wrapper = mountTable(
      { fetchFn },
      {
        columns: `<el-table-column prop="meta.registrationStatus" column-key="status" label="状态" :filters="[{ text: '不完整', value: 'INCOMPLETE' }]" />`,
      }
    );
    await flushPromises();

    wrapper.findComponent(ElTable).vm.$emit('filter-change', { status: ['INCOMPLETE'] });
    await flushPromises();
    expect(fetchFn.mock.calls.at(-1)![0]).toMatchObject({ status: 'INCOMPLETE', page: 0 });

    const pagination = wrapper.findComponent({ name: 'ElPagination' });
    pagination.vm.$emit('update:current-page', 3);
    await wrapper.vm.$nextTick();
    pagination.vm.$emit('current-change', 3);
    await flushPromises();
    expect(fetchFn.mock.calls.at(-1)![0]).toMatchObject({ status: 'INCOMPLETE', page: 2 });

    const callsAtPage3 = fetchFn.mock.calls.length;
    wrapper.findComponent(ElTable).vm.$emit('filter-change', { status: ['INCOMPLETE'] });
    await flushPromises();
    expect(fetchFn.mock.calls.length).toBe(callsAtPage3 + 1);
    expect(fetchFn.mock.calls.at(-1)![0]).toMatchObject({ status: 'INCOMPLETE', page: 0 });

    wrapper.findComponent(ElTable).vm.$emit('filter-change', { status: [] });
    await flushPromises();
    expect((fetchFn.mock.calls.at(-1)![0] as Record<string, unknown>).status).toBeUndefined();
  });

  it('顶部重置清空非空表头筛选、非空排序、非空关键词与非第1页页码且只发起一次请求', async () => {
    const fetchFn = vi.fn().mockResolvedValue(PAGE);
    const wrapper = mountTable(
      { fetchFn },
      {
        columns: `<el-table-column prop="meta.registrationStatus" column-key="status" label="状态" :filters="[{ text: '不完整', value: 'INCOMPLETE' }]" sortable />`,
      }
    );
    await flushPromises();

    wrapper.findComponent(ElTable).vm.$emit('filter-change', { status: ['INCOMPLETE'] });
    await flushPromises();
    wrapper.findComponent(ElTable).vm.$emit('sort-change', { prop: 'meta.identifier', order: 'ascending' });
    await flushPromises();
    await wrapper.find('input.el-input__inner').setValue('DE-KEY');
    await flushPromises();
    const pagination = wrapper.findComponent({ name: 'ElPagination' });
    pagination.vm.$emit('update:current-page', 2);
    await wrapper.vm.$nextTick();
    pagination.vm.$emit('current-change', 2);
    await flushPromises();

    expect(fetchFn.mock.calls.at(-1)![0]).toMatchObject({
      status: 'INCOMPLETE', q: 'DE-KEY', sort: 'meta.identifier,asc', page: 1,
    });

    const callsBeforeReset = fetchFn.mock.calls.length;
    const tableVm = wrapper.findComponent(ElTable).vm;
    const clearFilterSpy = vi.spyOn(tableVm, 'clearFilter');
    const resetBtn = wrapper.findAll('button').find((b) => b.text() === '重置');
    expect(resetBtn).toBeTruthy();
    await resetBtn!.trigger('click');
    await flushPromises();

    expect(clearFilterSpy).toHaveBeenCalled();
    expect(fetchFn.mock.calls.length).toBe(callsBeforeReset + 1);
    const lastParams = fetchFn.mock.calls.at(-1)![0] as Record<string, unknown>;
    expect(lastParams.status).toBeUndefined();
    expect(lastParams.q).toBeUndefined();
    expect(lastParams.sort).toBeUndefined();
    expect(lastParams.page).toBe(0);
  });

  it('多列筛选与排序、关键词叠加查询时全部参数保留并回到第 1 页', async () => {
    const fetchFn = vi.fn().mockResolvedValue(PAGE);
    const wrapper = mountTable(
      { fetchFn },
      {
        columns: `
          <el-table-column prop="meta.identifier" label="标识符" sortable />
          <el-table-column prop="meta.registrationStatus" column-key="status" label="状态" :filters="[{ text: '不完整', value: 'INCOMPLETE' }]" />
          <el-table-column prop="type" column-key="type" label="类型" :filters="[{ text: '描述型', value: 'DESCRIBED' }]" />
        `,
      }
    );
    await flushPromises();

    wrapper.findComponent(ElTable).vm.$emit('filter-change', { status: ['INCOMPLETE'], type: ['DESCRIBED'] });
    await flushPromises();
    wrapper.findComponent(ElTable).vm.$emit('sort-change', { prop: 'meta.identifier', order: 'descending' });
    await flushPromises();
    await wrapper.find('input.el-input__inner').setValue('DE-9');
    await flushPromises();
    const searchBtn = wrapper.findAll('button').find((b) => b.text() === '搜索');
    await searchBtn!.trigger('click');
    await flushPromises();

    expect(fetchFn.mock.calls.at(-1)![0]).toMatchObject({
      status: 'INCOMPLETE', type: 'DESCRIBED', sort: 'meta.identifier,desc', q: 'DE-9', page: 0,
    });
  });

  it('连续变更筛选时慢返回的旧响应不得覆盖最新筛选结果', async () => {
    const deferreds: Array<{ resolve: (value: unknown) => void }> = [];
    const fetchFn = vi.fn().mockImplementation(() => new Promise((resolve) => {
      deferreds.push({ resolve });
    }));
    const wrapper = mountTable(
      { fetchFn },
      {
        columns: `<el-table-column prop="meta.registrationStatus" column-key="status" label="状态" :filters="[{ text: '不完整', value: 'INCOMPLETE' }, { text: '已记录', value: 'RECORDED' }]" />`,
      }
    );
    await flushPromises();
    expect(deferreds).toHaveLength(1);
    deferreds[0].resolve({ ...PAGE, content: [{ id: 'init' }], totalElements: 1 });
    await flushPromises();

    wrapper.findComponent(ElTable).vm.$emit('filter-change', { status: ['INCOMPLETE'] });
    wrapper.findComponent(ElTable).vm.$emit('filter-change', { status: ['RECORDED'] });
    await flushPromises();
    expect(deferreds).toHaveLength(3);

    deferreds[2].resolve({ ...PAGE, content: [{ id: 'rec-latest' }], totalElements: 5 });
    await flushPromises();
    expect((wrapper.findComponent(ElTable).props('data') as any[])[0].id).toBe('rec-latest');

    deferreds[1].resolve({ ...PAGE, content: [{ id: 'inc-stale' }], totalElements: 99 });
    await flushPromises();

    expect((wrapper.findComponent(ElTable).props('data') as any[])[0].id).toBe('rec-latest');
    expect(wrapper.findComponent({ name: 'ElPagination' }).props('total')).toBe(5);
  });

  it('向父组件抛出 filter-change 事件且参数与后端查询参数一致', async () => {
    const wrapper = mountTable(
      {},
      {
        columns: `<el-table-column prop="status" column-key="status" label="状态" :filters="[{ text: '不完整', value: 'INCOMPLETE' }]" />`,
      }
    );
    await flushPromises();
    wrapper.findComponent(ElTable).vm.$emit('filter-change', { status: ['INCOMPLETE'] });
    await flushPromises();
    expect(wrapper.emitted('filter-change')?.at(-1)).toEqual([{ status: 'INCOMPLETE' }]);
  });
});
describe('DataTablePage 表头筛选 2 秒防抖自动应用', () => {
  const STATUS_COLUMN = `<el-table-column prop="meta.registrationStatus" column-key="status" label="状态" :filters="[{ text: '不完整', value: 'INCOMPLETE' }, { text: '已记录', value: 'RECORDED' }]" />`;

  function mountDebouncedTable(fetchFn = vi.fn().mockResolvedValue(PAGE)) {
    const wrapper = mountTable({ fetchFn }, { columns: STATUS_COLUMN });
    return { wrapper, fetchFn };
  }

  async function openPopper(wrapper: VueWrapper) {
    const trigger = wrapper.find('.el-table__column-filter-trigger');
    expect(trigger.exists()).toBe(true);
    await trigger.trigger('click');
    await vi.advanceTimersByTimeAsync(100);
    await flushPromises();
    const id = (trigger.element as HTMLElement).getAttribute('aria-controls');
    const popper = id ? document.getElementById(id) : null;
    expect(popper, '点击漏斗后应按 aria-controls 找到筛选弹层').toBeTruthy();
    return { trigger: trigger.element as HTMLElement, popper: popper as HTMLElement };
  }

  function clickStatusCheckbox(popper: HTMLElement, value: string) {
    const input = Array.from(popper.querySelectorAll('input.el-checkbox__original')).find(
      (el) => (el as HTMLInputElement).value === value
    ) as HTMLInputElement | undefined;
    expect(input, `弹层内应存在 value=${value} 的复选框`).toBeTruthy();
    input!.click();
  }

  function clickPopperButton(popper: HTMLElement, text: string) {
    const labels = text === '筛选' ? ['筛选', 'Confirm'] : ['重置', 'Reset'];
    const btn = Array.from(popper.querySelectorAll('button')).find((b) =>
      labels.includes(b.textContent?.trim() || '')
    );
    expect(btn, `弹层内应存在「${text}」按钮`).toBeTruthy();
    (btn as HTMLButtonElement).click();
  }

  beforeEach(() => {
    vi.useFakeTimers();
  });

  afterEach(() => {
    vi.useRealTimers();
  });

  it('勾选后未满 2 秒不发请求，满 2 秒自动应用一次并回到第 1 页', async () => {
    const { wrapper, fetchFn } = mountDebouncedTable();
    await flushPromises();
    const calls0 = fetchFn.mock.calls.length;

    const { popper } = await openPopper(wrapper);
    clickStatusCheckbox(popper, 'INCOMPLETE');

    await vi.advanceTimersByTimeAsync(1999);
    expect(fetchFn.mock.calls.length).toBe(calls0);

    await vi.advanceTimersByTimeAsync(1);
    await flushPromises();
    expect(fetchFn.mock.calls.length).toBe(calls0 + 1);
    expect(fetchFn.mock.calls.at(-1)![0]).toMatchObject({ status: 'INCOMPLETE', page: 0 });
    expect(wrapper.emitted('filter-change')?.at(-1)).toEqual([{ status: 'INCOMPLETE' }]);
  });

  it('勾选后不点任何按钮直接点击外部关闭浮层，满 2 秒仍自动应用', async () => {
    const { wrapper, fetchFn } = mountDebouncedTable();
    await flushPromises();
    const calls0 = fetchFn.mock.calls.length;

    const { popper } = await openPopper(wrapper);
    clickStatusCheckbox(popper, 'INCOMPLETE');
    // 点击表格外标题区域关闭浮层（不点「筛选」按钮）
    await wrapper.find('h2, .search-form, .batch-bar, .page-card').trigger('click');
    document.body.click();
    await vi.advanceTimersByTimeAsync(2050);
    await flushPromises();

    expect(fetchFn.mock.calls.length).toBe(calls0 + 1);
    expect(fetchFn.mock.calls.at(-1)![0]).toMatchObject({ status: 'INCOMPLETE', page: 0 });
  });

  it('2 秒内连续变更重新计时，仅按最终勾选在最后一次满 2 秒后请求一次', async () => {
    const { wrapper, fetchFn } = mountDebouncedTable();
    await flushPromises();
    const calls0 = fetchFn.mock.calls.length;

    const { popper } = await openPopper(wrapper);
    clickStatusCheckbox(popper, 'INCOMPLETE');
    await vi.advanceTimersByTimeAsync(1000);
    expect(fetchFn.mock.calls.length).toBe(calls0);

    clickStatusCheckbox(popper, 'RECORDED');
    await vi.advanceTimersByTimeAsync(1900);
    expect(fetchFn.mock.calls.length).toBe(calls0);

    await vi.advanceTimersByTimeAsync(100);
    await flushPromises();
    expect(fetchFn.mock.calls.length).toBe(calls0 + 1);
    const statusParam = String((fetchFn.mock.calls.at(-1)![0] as Record<string, unknown>).status);
    expect(statusParam.split(',').sort()).toEqual(['INCOMPLETE', 'RECORDED']);
  });

  it('2 秒内手动点击浮层「筛选」立即生效，后续不再重复请求', async () => {
    const { wrapper, fetchFn } = mountDebouncedTable();
    await flushPromises();
    const calls0 = fetchFn.mock.calls.length;

    const { popper } = await openPopper(wrapper);
    clickStatusCheckbox(popper, 'INCOMPLETE');
    await vi.advanceTimersByTimeAsync(500);

    clickPopperButton(popper, '筛选');
    await flushPromises();
    expect(fetchFn.mock.calls.length).toBe(calls0 + 1);
    expect(fetchFn.mock.calls.at(-1)![0]).toMatchObject({ status: 'INCOMPLETE' });

    await vi.advanceTimersByTimeAsync(5000);
    await flushPromises();
    expect(fetchFn.mock.calls.length).toBe(calls0 + 1);
  });

  it('2 秒内点击顶部「重置」立即恢复全量，倒计时后旧勾选不复活', async () => {
    const { wrapper, fetchFn } = mountDebouncedTable();
    await flushPromises();

    const { popper } = await openPopper(wrapper);
    clickStatusCheckbox(popper, 'INCOMPLETE');
    await vi.advanceTimersByTimeAsync(500);

    const resetBtn = wrapper.find('.search-form').findAll('button').find((b) => b.text() === '重置');
    expect(resetBtn).toBeTruthy();
    const callsBeforeReset = fetchFn.mock.calls.length;
    await resetBtn!.trigger('click');
    await flushPromises();

    expect(fetchFn.mock.calls.length).toBe(callsBeforeReset + 1);
    expect((fetchFn.mock.calls.at(-1)![0] as Record<string, unknown>).status).toBeUndefined();

    await vi.advanceTimersByTimeAsync(5000);
    await flushPromises();
    expect(fetchFn.mock.calls.length).toBe(callsBeforeReset + 1);
    expect((fetchFn.mock.calls.at(-1)![0] as Record<string, unknown>).status).toBeUndefined();
  });

  it('2 秒内点击浮层内「重置」立即清空该列且不二次请求', async () => {
    const { wrapper, fetchFn } = mountDebouncedTable();
    await flushPromises();
    const calls0 = fetchFn.mock.calls.length;

    const { popper } = await openPopper(wrapper);
    clickStatusCheckbox(popper, 'INCOMPLETE');
    await vi.advanceTimersByTimeAsync(500);
    clickPopperButton(popper, '重置');
    await flushPromises();

    expect(fetchFn.mock.calls.length).toBe(calls0 + 1);
    expect((fetchFn.mock.calls.at(-1)![0] as Record<string, unknown>).status).toBeUndefined();

    await vi.advanceTimersByTimeAsync(5000);
    expect(fetchFn.mock.calls.length).toBe(calls0 + 1);
  });

  it('取消全部勾选时即使原生筛选按钮禁用也能在 2 秒后自动清除筛选', async () => {
    const { wrapper, fetchFn } = mountDebouncedTable();
    await flushPromises();

    const { popper } = await openPopper(wrapper);
    clickStatusCheckbox(popper, 'INCOMPLETE');
    await vi.advanceTimersByTimeAsync(2000);
    await flushPromises();
    expect((fetchFn.mock.calls.at(-1)![0] as Record<string, unknown>).status).toBe('INCOMPLETE');

    clickStatusCheckbox(popper, 'INCOMPLETE');
    await vi.advanceTimersByTimeAsync(2000);
    await flushPromises();

    expect((fetchFn.mock.calls.at(-1)![0] as Record<string, unknown>).status).toBeUndefined();
    expect(fetchFn.mock.calls.at(-1)![0]).toMatchObject({ page: 0 });
  });

  it('多实例互不串扰，且组件卸载后未到期的自动应用不再触发', async () => {
    const { wrapper: wrapperA, fetchFn: fetchFnA } = mountDebouncedTable();
    const { wrapper: wrapperB, fetchFn: fetchFnB } = mountDebouncedTable();
    await flushPromises();
    const a0 = fetchFnA.mock.calls.length;
    const b0 = fetchFnB.mock.calls.length;

    const { popper: popperA } = await openPopper(wrapperA);
    clickStatusCheckbox(popperA, 'INCOMPLETE');
    await vi.advanceTimersByTimeAsync(2000);
    await flushPromises();

    expect(fetchFnA.mock.calls.length).toBe(a0 + 1);
    expect(fetchFnB.mock.calls.length).toBe(b0);

    // 在第二个实例发起倒计时但未到期时卸载它，不应触发新请求
    const { popper: popperB } = await openPopper(wrapperB);
    clickStatusCheckbox(popperB, 'RECORDED');
    wrapperB.unmount();
    await vi.advanceTimersByTimeAsync(5000);
    await flushPromises();
    expect(fetchFnB.mock.calls.length).toBe(b0);
  });
});

describe('DataTablePage 筛选变更等待期加载动画反馈', () => {
  const COL = `<el-table-column prop="meta.registrationStatus" column-key="status" label="状态" :filters="[{ text: '不完整', value: 'INCOMPLETE' }, { text: '已记录', value: 'RECORDED' }]" />`;

  function makeDeferred() {
    let resolve!: (value: any) => void;
    const promise = new Promise<any>((res) => {
      resolve = res;
    });
    return { promise, resolve };
  }

  async function mountWithDeferreds() {
    const deferreds: Array<ReturnType<typeof makeDeferred>> = [];
    const fetchFn = vi.fn().mockImplementation(() => {
      const d = makeDeferred();
      deferreds.push(d);
      return d.promise;
    });
    const wrapper = mountTable({ fetchFn }, { columns: COL });
    await flushPromises();
    deferreds[0].resolve({ ...PAGE, content: [{ id: 'old-1', name: '旧数据' }], totalElements: 99 });
    await vi.advanceTimersByTimeAsync(500);
    await flushPromises();
    expect((wrapper.vm as any).loading).toBe(false);
    return { wrapper, fetchFn, deferreds };
  }

  async function openPopper(wrapper: VueWrapper) {
    const trigger = wrapper.find('.el-table__column-filter-trigger');
    await trigger.trigger('click');
    await vi.advanceTimersByTimeAsync(100);
    await flushPromises();
    const id = (trigger.element as HTMLElement).getAttribute('aria-controls');
    const popper = id ? document.getElementById(id) : null;
    expect(popper).toBeTruthy();
    return popper as HTMLElement;
  }

  function clickCheckbox(popper: HTMLElement, value: string) {
    const input = Array.from(popper.querySelectorAll('input.el-checkbox__original')).find(
      (el) => (el as HTMLInputElement).value === value
    ) as HTMLInputElement;
    expect(input).toBeTruthy();
    input.click();
  }

  beforeEach(() => {
    vi.useFakeTimers();
  });

  afterEach(() => {
    vi.useRealTimers();
  });

  it('勾选瞬间出现加载动画与提示，2 秒内不请求不改行，响应写入后才撤下动画', async () => {
    const { wrapper, fetchFn, deferreds } = await mountWithDeferreds();

    const popper = await openPopper(wrapper);
    clickCheckbox(popper, 'INCOMPLETE');
    await vi.advanceTimersByTimeAsync(20);
    await flushPromises();

    expect((wrapper.vm as any).loading, '勾选瞬间应立即进入 loading').toBe(true);
    expect(wrapper.find('.el-table').attributes('element-loading-text')).toContain('2 秒');
    const mask = wrapper.find('.el-loading-mask');
    expect(mask.exists()).toBe(true);
    expect(mask.isVisible()).toBe(true);
    expect(mask.text()).toContain('2 秒');

    await vi.advanceTimersByTimeAsync(1979);
    expect(fetchFn, '勾选后合计 1999ms 内不应发请求').toHaveBeenCalledTimes(1);
    await flushPromises();
    expect(fetchFn, '2 秒倒计时内不应发请求').toHaveBeenCalledTimes(1);
    expect((wrapper.vm as any).loading, '2 秒倒计时期间加载动画应持续').toBe(true);
    expect((wrapper.findComponent(ElTable).props('data') as any[])[0].id).toBe('old-1');

    await vi.advanceTimersByTimeAsync(1);
    await flushPromises();
    expect(fetchFn).toHaveBeenCalledTimes(2);
    expect((wrapper.vm as any).loading, '请求发出但响应未回时动画不能撤').toBe(true);

    await vi.advanceTimersByTimeAsync(1000);
    await flushPromises();
    expect((wrapper.vm as any).loading).toBe(true);

    deferreds[1].resolve({ ...PAGE, content: [{ id: 'new-inc', name: '新结果' }], totalElements: 1 });
    await flushPromises();
    expect((wrapper.vm as any).loading, '响应写入后动画才消失').toBe(false);
    expect((wrapper.findComponent(ElTable).props('data') as any[])[0].id).toBe('new-inc');
  });

  it('倒计时内连续修改时加载动画连续不闪断', async () => {
    const { wrapper, fetchFn, deferreds } = await mountWithDeferreds();
    const popper = await openPopper(wrapper);

    clickCheckbox(popper, 'INCOMPLETE');
    await flushPromises();
    expect((wrapper.vm as any).loading).toBe(true);
    await vi.advanceTimersByTimeAsync(1500);

    clickCheckbox(popper, 'RECORDED');
    await flushPromises();
    expect((wrapper.vm as any).loading, '第二次勾选瞬间不得闪断 loading').toBe(true);
    await vi.advanceTimersByTimeAsync(1999);
    expect(fetchFn).toHaveBeenCalledTimes(1);
    expect((wrapper.vm as any).loading).toBe(true);

    await vi.advanceTimersByTimeAsync(1);
    await flushPromises();
    expect(fetchFn).toHaveBeenCalledTimes(2);
    deferreds[1].resolve(PAGE);
    await flushPromises();
    expect((wrapper.vm as any).loading).toBe(false);
  });

  it('请求在途期间又触发新防抖时，旧请求完成不提前撤下新等待期遮罩', async () => {
    const { wrapper, fetchFn, deferreds } = await mountWithDeferreds();
    const popper = await openPopper(wrapper);

    clickCheckbox(popper, 'INCOMPLETE');
    await vi.advanceTimersByTimeAsync(2000);
    await flushPromises();
    expect(fetchFn).toHaveBeenCalledTimes(2);
    expect((wrapper.vm as any).loading).toBe(true);

    // 第一次请求还在飞时，用户又改了勾选（新 2 秒倒计时开始）
    clickCheckbox(popper, 'RECORDED');
    await flushPromises();
    deferreds[1].resolve({ ...PAGE, content: [{ id: 'stale-ok' }], totalElements: 1 });
    await flushPromises();
    expect((wrapper.vm as any).loading, '新防抖倒计时未结束前不得被旧请求撤掉 loading').toBe(true);

    await vi.advanceTimersByTimeAsync(2000);
    await flushPromises();
    expect(fetchFn).toHaveBeenCalledTimes(3);
    deferreds[2].resolve(PAGE);
    await flushPromises();
    expect((wrapper.vm as any).loading).toBe(false);
  });

  it('2 秒内手动点筛选或顶部重置时动画平滑延续且不二次请求', async () => {
    const { wrapper, fetchFn, deferreds } = await mountWithDeferreds();
    const popper = await openPopper(wrapper);

    clickCheckbox(popper, 'INCOMPLETE');
    await vi.advanceTimersByTimeAsync(500);
    const confirmBtn = Array.from(popper.querySelectorAll('button')).find((b) => b.textContent?.trim() === 'Confirm');
    expect(confirmBtn).toBeTruthy();
    (confirmBtn as HTMLButtonElement).click();
    await flushPromises();
    expect((wrapper.vm as any).loading).toBe(true);

    await vi.advanceTimersByTimeAsync(2000);
    expect(fetchFn).toHaveBeenCalledTimes(2);
    expect((wrapper.vm as any).loading).toBe(true);
    deferreds[1].resolve(PAGE);
    await flushPromises();
    expect((wrapper.vm as any).loading).toBe(false);

    // 顶部重置：重置前先改动勾选进入加载，再点顶部重置
    clickCheckbox(popper, 'INCOMPLETE');
    await flushPromises();
    expect((wrapper.vm as any).loading).toBe(true);
    const resetBtn = wrapper.find('.search-form').findAll('button').find((b) => b.text() === '重置')!;
    await resetBtn.trigger('click');
    await flushPromises();
    expect(fetchFn).toHaveBeenCalledTimes(3);
    expect((fetchFn.mock.calls.at(-1)![0] as Record<string, unknown>).status).toBeUndefined();
    expect((wrapper.vm as any).loading).toBe(true);
    deferreds[2].resolve(PAGE);
    await flushPromises();
    expect((wrapper.vm as any).loading).toBe(false);
    await vi.advanceTimersByTimeAsync(5000);
    expect(fetchFn).toHaveBeenCalledTimes(3);
  });

  it('取消全部勾选后自动清空筛选时加载动画正常撤下', async () => {
    const { wrapper, fetchFn, deferreds } = await mountWithDeferreds();
    const popper = await openPopper(wrapper);

    clickCheckbox(popper, 'INCOMPLETE');
    await vi.advanceTimersByTimeAsync(2000);
    await flushPromises();
    deferreds[1].resolve({ ...PAGE, content: [{ id: 'inc-1' }], totalElements: 1 });
    await flushPromises();
    expect((wrapper.vm as any).loading).toBe(false);

    clickCheckbox(popper, 'INCOMPLETE');
    await flushPromises();
    expect((wrapper.vm as any).loading).toBe(true);
    await vi.advanceTimersByTimeAsync(2000);
    await flushPromises();
    expect(fetchFn).toHaveBeenCalledTimes(3);
    deferreds[2].resolve(PAGE);
    await flushPromises();
    expect((wrapper.vm as any).loading).toBe(false);
    expect((fetchFn.mock.calls.at(-1)![0] as Record<string, unknown>).status).toBeUndefined();
  });
});
