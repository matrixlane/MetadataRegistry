import { onMounted } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { ElMessage } from 'element-plus';

export function useAutoOpenEdit(openById: (id: string) => Promise<unknown> | void) {
  onMounted(async () => {
    let route: ReturnType<typeof useRoute>;
    let router: ReturnType<typeof useRouter>;
    try {
      route = useRoute();
      router = useRouter();
    } catch {
      return;
    }
    const editId = route?.query?.edit;
    if (typeof editId !== 'string' || !editId) return;
    const nextQuery = { ...route.query };
    delete nextQuery.edit;
    await router.replace({ query: nextQuery }).catch(() => undefined);
    try {
      await openById(editId);
    } catch {
      ElMessage.error('加载条目详情失败，无法打开编辑');
    }
  });
}
