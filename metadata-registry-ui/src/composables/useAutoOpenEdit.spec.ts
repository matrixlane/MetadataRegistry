import { describe, it, expect, vi, beforeEach } from 'vitest';
import { defineComponent } from 'vue';
import { mount, flushPromises } from '@vue/test-utils';
import { useAutoOpenEdit } from './useAutoOpenEdit';

const state = vi.hoisted(() => ({
  query: {} as Record<string, unknown>,
  replace: vi.fn(),
  useRouteAvailable: true,
}));

vi.mock('vue-router', () => ({
  get useRoute() {
    if (!state.useRouteAvailable) throw new Error("No useRoute export on mock");
    return () => ({ query: state.query });
  },
  useRouter: () => ({ replace: state.replace }),
}));

function mountHarness(openById: (id: string) => Promise<unknown> | void) {
  const Comp = defineComponent({
    setup() {
      useAutoOpenEdit(openById);
      return () => null;
    },
  });
  return mount(Comp);
}

describe('useAutoOpenEdit', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    state.query = {};
    state.useRouteAvailable = true;
    state.replace.mockResolvedValue(undefined);
  });

  it('URL 带 edit 参数时清除该参数并调用 openById', async () => {
    state.query = { edit: 'item-42', other: 'keep' };
    const openById = vi.fn().mockResolvedValue(undefined);
    mountHarness(openById);
    await flushPromises();
    expect(state.replace).toHaveBeenCalledWith({ query: { other: 'keep' } });
    expect(openById).toHaveBeenCalledWith('item-42');
  });

  it('无 edit 参数时不触发编辑', async () => {
    state.query = {};
    const openById = vi.fn();
    mountHarness(openById);
    await flushPromises();
    expect(state.replace).not.toHaveBeenCalled();
    expect(openById).not.toHaveBeenCalled();
  });

  it('openById 抛错时不产生未处理异常', async () => {
    state.query = { edit: 'bad-id' };
    const openById = vi.fn().mockRejectedValue(new Error('not found'));
    mountHarness(openById);
    await flushPromises();
    expect(openById).toHaveBeenCalledWith('bad-id');
  });
});
