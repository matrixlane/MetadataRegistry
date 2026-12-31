<!--
  ValueDomainList —— ISO/IEC 11179-31 §7.4.2 三层 UI（与概念域同构）。
  关联 picker 全部替换为 SmartItemPicker（smart-item-picker）。
-->
<template>
  <div>
    <h2 style="margin-top: 0;">值域</h2>
    <DataTablePage
      ref="tableRef"
      :fetch-fn="valueDomainApi.list"
      :delete-fn="valueDomainApi.delete"
      @create="handleCreate"
      @edit="handleEdit"
      @delete="handleDelete"
    >
      <template #columns>
        <el-table-column prop="meta.identifier" label="标识符" width="160" sortable />
        <!-- meta.label 为虚拟排序键:后端 ItemListSorts 改写为 designation 标量子查询排序 -->
        <el-table-column prop="meta.label" label="名称" sortable>
          <template #default="{ row }">
            {{ row.designations?.find((d: any) => d.languageCode === 'zh-CN')?.value || row.designations?.[0]?.value || '-' }}
          </template>
        </el-table-column>
        <!-- value_domain_meaning(§7.4.4.1)统一视图:后端按子类分派填充 conceptualDomainLabel -->
        <el-table-column label="概念域" width="160">
          <template #default="{ row }">{{ row.conceptualDomainLabel || '-' }}</template>
        </el-table-column>
        <el-table-column prop="type" column-key="type" label="值域类型" width="120" :filters="typeFilters">
          <template #default="{ row }">
            <el-tag size="small" :type="typeTagType(row.type)">{{ typeLabel(row.type) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="dataTypeLabel" column-key="dataTypeId" label="数据类型" width="140" :filters="dataTypeFilters" />
        <el-table-column prop="meta.registrationStatus" column-key="status" label="状态" width="120" :filters="statusFilters">
          <template #default="{ row }">
            <el-tag size="small">{{ (row.meta?.registrationStatus ? $t('registrationStatus.' + row.meta.registrationStatus) : '-') }}</el-tag>
          </template>
        </el-table-column>
      </template>
    </DataTablePage>

    <ItemFormDialog
      ref="dialog"
      item-type="valueDomain"
      :submit-fn="submitFn"
      @success="tableRef?.fetchData()"
    >
      <template #fields="{ form }">
        <el-form-item label="值域类型" prop="type" required>
          <div style="display: flex; gap: 8px; align-items: center;">
            <el-select
              v-model="form.kind"
              style="width: 160px;"
              @change="() => onKindChange(form)"
            >
              <el-option label="描述型" value="DESCRIBED" />
              <el-option label="枚举型" value="ENUMERATED" />
            </el-select>
            <el-select
              v-if="form.kind === 'ENUMERATED'"
              v-model="form.enumKind"
              style="width: 160px;"
              @change="() => onEnumKindChange(form)"
            >
              <el-option label="本地枚举型" value="LOCAL" />
              <el-option label="引用枚举型" value="REFERENCE" />
            </el-select>
          </div>
        </el-form-item>

        <!-- 公共属性：ISO/IEC 11179-31:2023 §7.4.2.8.4 Table 5 定义于 Value_Domain，所有子类继承 -->
        <el-form-item label="数据类型">
          <SmartItemPicker
            v-model="form.dataTypeId"
            :item-types="['DataType']"
            :show-advanced-filter="false"
            label-only
            placeholder="搜索数据类型"
          />
        </el-form-item>
        <el-form-item label="计量单位">
          <SmartItemPicker
            v-model="form.unitOfMeasureId"
            :item-types="['UnitOfMeasure']"
            :show-advanced-filter="false"
            placeholder="搜索计量单位"
          />
        </el-form-item>
        <el-form-item label="最大字符数">
          <el-input-number v-model="form.maximumCharacterQuantity" :min="0" style="width: 100%;" />
        </el-form-item>
        <el-form-item label="格式">
          <el-input v-model="form.format" placeholder="如 yyyy-MM-dd" />
        </el-form-item>

        <!-- 值域有效期(ISO/IEC 11179-31 表 5 valid_period 基数为 1,起始必备;结束留空表示仍有效) -->
        <el-form-item
          :label="$t('validPeriod.label')"
          prop="validPeriodStart"
          required
          :rules="[{ required: true, message: $t('validPeriod.startRequired') }]"
        >
          <div style="display: flex; gap: 8px; width: 100%;">
            <el-date-picker
              v-model="form.validPeriodStart"
              type="datetime"
              :placeholder="$t('validPeriod.startPlaceholder')"
              size="small"
              style="flex: 1;"
              value-format="YYYY-MM-DDTHH:mm:ss"
            />
            <el-date-picker
              v-model="form.validPeriodEnd"
              type="datetime"
              :placeholder="$t('validPeriod.endPlaceholder')"
              size="small"
              style="flex: 1;"
              value-format="YYYY-MM-DDTHH:mm:ss"
            />
          </div>
        </el-form-item>

        <!-- LOCAL_ENUMERATED -->
        <el-card
          v-if="form.kind === 'ENUMERATED' && form.enumKind === 'LOCAL'"
          class="permissible-value-card"
          shadow="never"
          style="margin-top: 8px;"
        >
          <template #header>
            <div class="pv-card-header">
              <span>许可值</span>
              <span class="pv-total-hint">共 {{ (form.permissibleValues || []).length }} 项</span>
            </div>
          </template>

          <div class="pv-toolbar">
            <el-input
              v-model="pvKeyword"
              class="pv-search-input"
              placeholder="搜索取值或默认指称"
              clearable
              size="small"
              @input="pvPage = 1"
              @clear="pvPage = 1"
            />
            <el-button type="primary" size="small" class="pv-add-btn" @click="addPermissibleValue(form)">
              <el-icon><Plus /></el-icon>
              添加许可值
            </el-button>
          </div>

          <div v-if="pagedPvEntries.length" class="pv-list">
            <div class="pv-list-header">
              <span class="pv-col-value">取值</span>
              <span class="pv-col-designation">默认指称</span>
              <span class="pv-col-actions">操作</span>
            </div>
            <div v-for="entry in pagedPvEntries" :key="getPvKey(entry.pv)" class="pv-row-item">
              <div
                v-if="isEditingPv(entry.pv)"
                class="pv-editor-panel"
              >
                <div class="pv-editor-header">
                  <span class="pv-editor-title">{{ pvEditIsNew ? '新增许可值' : `编辑许可值 #${entry.index + 1}` }}</span>
                </div>
                <div class="pv-field-row">
                  <span class="pv-field-label required">取值</span>
                  <el-input
                    v-model="pvEditDraft!.permittedValue"
                    class="pv-value-input"
                    placeholder="允许值的实际取值（必填）"
                    size="small"
                  />
                </div>
                <DesignationDefinitionSection
                  :designations="pvEditDraft!.designations || []"
                  :definitions="pvEditDraft!.definitions || []"
                  :show-pairings="false"
                  :default-language-id="defaultLanguageId || undefined"
                  @update:designations="pvEditDraft!.designations = $event"
                  @update:definitions="pvEditDraft!.definitions = $event"
                />
                <div class="pv-field-row">
                  <span class="pv-field-label">有效期</span>
                  <div class="pv-period-inputs">
                    <el-date-picker
                      v-model="pvEditDraft!.validPeriodStart"
                      type="datetime"
                      placeholder="有效开始时间"
                      size="small"
                      style="flex: 1;"
                      value-format="YYYY-MM-DDTHH:mm:ss"
                    />
                    <el-date-picker
                      v-model="pvEditDraft!.validPeriodEnd"
                      type="datetime"
                      placeholder="有效结束时间（留空仍有效）"
                      size="small"
                      style="flex: 1;"
                      value-format="YYYY-MM-DDTHH:mm:ss"
                    />
                  </div>
                </div>
                <div class="pv-editor-actions">
                  <el-button size="small" class="pv-cancel-btn" @click="cancelPvEdit()">取消</el-button>
                  <el-button type="primary" size="small" class="pv-confirm-btn" @click="confirmPvEdit()">确定</el-button>
                </div>
              </div>

              <el-tooltip
                v-else
                :content="defaultDefinitionTooltip(entry.pv)"
                placement="top"
                :show-after="200"
                popper-class="pv-default-definition-popper"
              >
                <div class="pv-browse-row" @mouseenter="ensurePvPairings(entry.pv)">
                  <span class="pv-col-value pv-value-text" :title="entry.pv.permittedValue">
                    {{ entry.pv.permittedValue || '—' }}
                  </span>
                  <span class="pv-col-designation pv-designation-text" :title="defaultDesignationText(entry.pv)">
                    {{ defaultDesignationText(entry.pv) || '—' }}
                  </span>
                  <span class="pv-col-actions">
                    <el-button type="primary" size="small" text class="pv-edit-btn" @click.stop="startEditPv(entry.pv, form)">编辑</el-button>
                    <el-button type="danger" size="small" text class="pv-remove-btn" @click.stop="removePermissibleValue(form, entry.index)">删除</el-button>
                  </span>
                </div>
              </el-tooltip>
            </div>
          </div>
          <el-empty v-else :description="pvKeyword ? '无匹配的许可值' : '暂无许可值'" :image-size="48" />

          <div v-if="filteredPvEntries.length" class="pv-pagination-bar">
            <el-pagination
              v-model:current-page="pvPage"
              v-model:page-size="pvPageSize"
              class="pv-pagination"
              size="small"
              background
              layout="total, sizes, prev, pager, next"
              :page-sizes="[10, 20, 50, 100]"
              :total="filteredPvEntries.length"
            />
          </div>
        </el-card>

        <!-- REFERENCE_ENUMERATED -->
        <el-card
          v-if="form.kind === 'ENUMERATED' && form.enumKind === 'REFERENCE'"
          shadow="never"
          style="margin-top: 8px;"
        >
          <template #header><span>外部源</span></template>
          <el-form-item label="外部源字段名" required>
            <el-input v-model="form.permittedValuesFieldname" placeholder="如 code / alpha2" />
          </el-form-item>
        </el-card>
      </template>

      <!-- 关联 tab：value_domain_meaning（§7.4.4.1，→ CD 0..1，§7.4.5.2.1 子类型一致）+ data_element_domain（§7.6.3.1） -->
      <template #associations="{ form }">
        <el-form-item label="概念域">
          <SmartItemPicker
            :model-value="form[cdField(form)]"
            :item-types="['ConceptualDomain']"
            :show-advanced-filter="false"
            placeholder="搜索概念域（须与值域类型一致）"
            @update:model-value="(v: string | string[] | null) => { form[cdField(form)] = v; }"
          />
          <div class="assoc-hint">
            值域与概念域子类型须一致（描述 ↔ 描述 / 本地枚举 ↔ 本地枚举 / 引用枚举 ↔ 引用枚举）
          </div>
        </el-form-item>
        <ItemAssociationsPanel
          :item-id="form.id || null"
          :sections="panelSections"
          @changed="tableRef?.fetchData()"
        />
      </template>
    </ItemFormDialog>
  </div>
</template>

<script setup lang="ts">
import { useRegistryDefaultLanguage } from '@/composables/useRegistryDefaultLanguage';

const { defaultLanguageId } = useRegistryDefaultLanguage();

import { computed, onMounted, ref, shallowRef, toRaw } from 'vue';
import { useI18n } from 'vue-i18n';
import { buildRegistrationStatusFilters } from '@/constants/registrationStatus';
import { Plus } from '@element-plus/icons-vue';
import { ElMessage } from 'element-plus';
import { dataTypeApi, pairingApi, valueDomainApi } from '@/api/resources';
import type { PairingForm } from '@/types/common';
import DataTablePage from '@/components/DataTablePage.vue';
import ItemFormDialog from '@/components/ItemFormDialog.vue';
import { useAutoOpenEdit } from '@/composables/useAutoOpenEdit';
import SmartItemPicker from '@/components/SmartItemPicker.vue';
import DesignationDefinitionSection from '@/components/DesignationDefinitionSection.vue';
import ItemAssociationsPanel, { type AssociationPanelSection } from '@/components/ItemAssociationsPanel.vue';

/** data_element_domain（§7.6.3.1）：关联到本值域的数据元（0..*，标准允许值域被多个数据元复用）。 */
const panelSections: AssociationPanelSection[] = [
  {
    relationType: 'DATA_ELEMENT_DOMAIN',
    pathType: 'data-element-domain',
    direction: 'INCOMING',
    focusRole: 'target',
    title: '数据元',
    targetItemTypes: ['DataElement'],
    addPlaceholder: '搜索要关联的数据元（输入业务标识符或名称）',
  },
];

/** value_domain_meaning（§7.4.4.1）统一入口：按值域类型落到对应子类字段。 */
function cdField(form: Record<string, any>): string {
  if (form.kind === 'DESCRIBED') return 'describedConceptualDomainId';
  if (form.kind === 'ENUMERATED' && form.enumKind === 'REFERENCE') return 'referencedConceptualDomainId';
  return 'localEnumeratedConceptualDomainId';
}

const TYPE_LABEL: Record<string, string> = {
  DESCRIBED: '描述型',
  LOCAL_ENUMERATED: '本地枚举型',
  REFERENCE_ENUMERATED: '引用枚举型',
};
const TYPE_TAG_TYPE: Record<string, 'primary' | 'success' | 'warning' | 'info' | 'danger'> = {
  DESCRIBED: 'info',
  LOCAL_ENUMERATED: 'success',
  REFERENCE_ENUMERATED: 'warning',
};
function typeLabel(t?: string): string {
  return (t && TYPE_LABEL[t]) || '描述型';
}
function typeTagType(t?: string): 'primary' | 'success' | 'warning' | 'info' | 'danger' {
  return (t && TYPE_TAG_TYPE[t]) || 'info';
}

const { t } = useI18n();
const statusFilters = computed(() => buildRegistrationStatusFilters(t));
const typeFilters = computed(() =>
  ['DESCRIBED', 'LOCAL_ENUMERATED', 'REFERENCE_ENUMERATED'].map((code) => ({ text: typeLabel(code), value: code }))
);
const dataTypeItems = ref<Array<{ id: string; label: string }>>([]);
const dataTypeFilters = computed(() =>
  dataTypeItems.value.map((dt) => ({ text: dt.label || dt.id, value: dt.id }))
);

async function loadDataTypeOptions() {
  try {
    const size = 200;
    const all: Array<{ id: string; label: string }> = [];
    const seen = new Set<string>();
    let page = 0;
    while (page < 20) {
      const res = await dataTypeApi.list({ page, size });
      const content = (res.content || []) as Array<{ id?: string; label?: string }>;
      for (const item of content) {
        if (item?.id && !seen.has(item.id)) {
          seen.add(item.id);
          all.push({ id: item.id, label: item.label || '' });
        }
      }
      const total = typeof res.totalElements === 'number' ? res.totalElements : all.length;
      page += 1;
      if (all.length >= total || content.length === 0) break;
    }
    dataTypeItems.value = all;
  } catch {
    // 失败提示由 axios 拦截器统一弹出；列表本身仍可按值域类型/状态筛选
  }
}

onMounted(loadDataTypeOptions);

const tableRef = ref<InstanceType<typeof DataTablePage>>();
const dialog = ref<InstanceType<typeof ItemFormDialog>>();

function kindFromType(t?: string): 'DESCRIBED' | 'ENUMERATED' {
  if (t === 'LOCAL_ENUMERATED' || t === 'REFERENCE_ENUMERATED') return 'ENUMERATED';
  return 'DESCRIBED';
}
function enumKindFromType(t?: string): 'LOCAL' | 'REFERENCE' {
  if (t === 'REFERENCE_ENUMERATED') return 'REFERENCE';
  return 'LOCAL';
}
function computeType(kind?: string, enumKind?: string): string {
  if (kind === 'DESCRIBED') return 'DESCRIBED';
  if (kind === 'ENUMERATED') {
    return enumKind === 'REFERENCE' ? 'REFERENCE_ENUMERATED' : 'LOCAL_ENUMERATED';
  }
  return 'DESCRIBED';
}

function onKindChange(form: Record<string, any>) {
  if (form.kind === 'DESCRIBED') {
    form.permissibleValues = [];
    form.permittedValuesFieldname = null;
    form.referencedConceptualDomainId = null;
    form.localEnumeratedConceptualDomainId = null;
  } else if (form.kind === 'ENUMERATED') {
    if (!form.enumKind) form.enumKind = 'LOCAL';
    form.describedConceptualDomainId = null;
  }
  clearPvEditState();
  form.type = computeType(form.kind, form.enumKind);
}

function onEnumKindChange(form: Record<string, any>) {
  if (form.enumKind === 'LOCAL') {
    form.permittedValuesFieldname = null;
    form.referencedConceptualDomainId = null;
  } else if (form.enumKind === 'REFERENCE') {
    form.permissibleValues = [];
    form.localEnumeratedConceptualDomainId = null;
  }
  clearPvEditState();
  form.type = computeType(form.kind, form.enumKind);
}

const currentForm = shallowRef<Record<string, any> | null>(null);
const pvKeyword = ref('');
const pvPage = ref(1);
const pvPageSize = ref(10);
const editingPvKey = ref<string | null>(null);
const pvEditDraft = ref<Record<string, any> | null>(null);
const pvEditIsNew = ref(false);
const pvPairingsMap = ref<Record<string, PairingForm[]>>({});
const pvPairingsRequested = new Set<string>();
const pvObjectKeys = new WeakMap<object, string>();
let pvKeySeq = 0;

function getPvKey(pv: Record<string, any>): string {
  const raw = toRaw(pv) as object;
  let key = pvObjectKeys.get(raw);
  if (!key) {
    key = `pv-key-${++pvKeySeq}`;
    pvObjectKeys.set(raw, key);
  }
  return key;
}

function isEditingPv(pv: Record<string, any>): boolean {
  return editingPvKey.value !== null && editingPvKey.value === getPvKey(pv);
}

function clearPvEditState() {
  editingPvKey.value = null;
  pvEditDraft.value = null;
  pvEditIsNew.value = false;
}

function resetPvViewState(form?: Record<string, any>) {
  if (form) currentForm.value = form;
  pvKeyword.value = '';
  pvPage.value = 1;
  clearPvEditState();
  pvPairingsMap.value = {};
  pvPairingsRequested.clear();
}

function pickPreferredLine(lines: any[], allowFallbackLabel?: string): any | null {
  const list = (lines || []).filter((d) => d && String(d.value ?? '').trim());
  if (list.length) {
    const byLangId = defaultLanguageId.value
      ? list.find((d) => d.languageId === defaultLanguageId.value)
      : null;
    if (byLangId) return byLangId;
    const byLangCode = list.find((d) => d.languageCode === 'zh-CN');
    if (byLangCode) return byLangCode;
    return list[0];
  }
  return allowFallbackLabel ? { value: allowFallbackLabel } : null;
}

function defaultDesignationLine(pv: Record<string, any>) {
  return pickPreferredLine(pv?.designations, pv?.label || pv?.meta?.preferredDesignation || undefined);
}

function defaultDesignationText(pv: Record<string, any>): string {
  return String(defaultDesignationLine(pv)?.value || '').trim();
}

function defaultDefinitionText(pv: Record<string, any>): string {
  const defs = Array.isArray(pv?.definitions) ? pv.definitions : [];
  if (!defs.length) return '';
  const desig = defaultDesignationLine(pv);
  const pairings = pv?.id ? pvPairingsMap.value[pv.id] || [] : [];
  if (desig?.id && pairings.length) {
    const matched = pairings
      .filter((p) => p.designationId === desig.id)
      .sort((a, b) => (a.acceptability === 'PREFERRED' ? 0 : 1) - (b.acceptability === 'PREFERRED' ? 0 : 1));
    for (const p of matched) {
      const found = defs.find((d: any) => d.id === p.definitionId && d.value);
      if (found) return String(found.value).trim();
    }
  }
  const fallback = pickPreferredLine(defs);
  return String(fallback?.value || '').trim();
}

function defaultDefinitionTooltip(pv: Record<string, any>): string {
  const text = defaultDefinitionText(pv);
  return text ? `默认定义：${text}` : '默认定义：暂无关联定义';
}

async function ensurePvPairings(pv: Record<string, any>) {
  if (!pv?.id || pvPairingsRequested.has(pv.id)) return;
  pvPairingsRequested.add(pv.id);
  if (!Array.isArray(pv.definitions) || pv.definitions.length === 0) return;
  try {
    const res = await pairingApi.list(pv.id);
    const raw = Array.isArray(res) ? res : ((res as any)?.data || []);
    pvPairingsMap.value[pv.id] = raw.map((p: any) => ({
      id: p.id || undefined,
      designationId: p.designationId || p.designation_id || '',
      definitionId: p.definitionId || p.definition_id || '',
      contextId: p.contextId || p.context_id || '',
      acceptability: p.acceptability || 'ADMITTED',
    }));
  } catch {
    // 悬浮提示在配对加载失败时回退到默认语言定义，不阻塞浏览
  }
}

const filteredPvEntries = computed(() => {
  const list = currentForm.value?.permissibleValues || [];
  const kw = pvKeyword.value.trim().toLowerCase();
  return (list as any[])
    .map((pv, index) => ({ pv, index }))
    .filter(({ pv }) => {
      if (!kw) return true;
      return String(pv.permittedValue || '').toLowerCase().includes(kw)
        || defaultDesignationText(pv).toLowerCase().includes(kw);
    });
});

const pagedPvEntries = computed(() => {
  const start = (pvPage.value - 1) * pvPageSize.value;
  return filteredPvEntries.value.slice(start, start + pvPageSize.value);
});

function startEditPv(pv: Record<string, any>, form?: Record<string, any>) {
  const targetForm = form || currentForm.value;
  if (!targetForm) return;
  if (editingPvKey.value === getPvKey(pv)) return;
  if (editingPvKey.value && !confirmPvEdit()) return;
  currentForm.value = targetForm;
  pvEditDraft.value = JSON.parse(JSON.stringify(pv));
  pvEditDraft.value!.designations = pvEditDraft.value!.designations || [];
  pvEditDraft.value!.definitions = pvEditDraft.value!.definitions || [];
  editingPvKey.value = getPvKey(pv);
  pvEditIsNew.value = false;
}

function confirmPvEdit(): boolean {
  const form = currentForm.value;
  const draft = pvEditDraft.value;
  if (!form || !draft) return true;
  const permittedValue = String(draft.permittedValue ?? '').trim();
  const designations = cleanPvTextLines(draft.designations);
  if (!permittedValue) {
    ElMessage.warning('请填写许可值取值');
    return false;
  }
  if (!designations.length) {
    ElMessage.warning('请至少填写一条许可值指称（保存许可值必填）');
    return false;
  }
  const list = (form.permissibleValues || []) as any[];
  const idx = list.findIndex((pv) => getPvKey(pv) === editingPvKey.value);
  if (idx >= 0) {
    list[idx] = {
      ...draft,
      permittedValue,
      label: designations[0].value,
      designations: normalizePvDraftLines(draft.designations),
      definitions: normalizePvDraftLines(draft.definitions),
    };
  }
  clearPvEditState();
  return true;
}

function cancelPvEdit() {
  const form = currentForm.value;
  if (form && pvEditIsNew.value) {
    const list = (form.permissibleValues || []) as any[];
    const idx = list.findIndex((pv) => getPvKey(pv) === editingPvKey.value);
    if (idx >= 0) list.splice(idx, 1);
  }
  clearPvEditState();
}

function addPermissibleValue(form?: Record<string, any>) {
  const targetForm = form || currentForm.value;
  if (!targetForm) return;
  if (editingPvKey.value && !confirmPvEdit()) return;
  currentForm.value = targetForm;
  const list = (targetForm.permissibleValues || []) as any[];
  const item = {
    permittedValue: '',
    designations: [{ languageId: defaultLanguageId.value || '', value: '', contexts: [] }],
    definitions: [],
    validPeriodStart: null,
    validPeriodEnd: null,
  };
  list.push(item);
  targetForm.permissibleValues = list;
  pvKeyword.value = '';
  pvPage.value = Math.max(1, Math.ceil(filteredPvEntries.value.length / pvPageSize.value));
  pvEditDraft.value = JSON.parse(JSON.stringify(item));
  editingPvKey.value = getPvKey(item);
  pvEditIsNew.value = true;
}

function removePermissibleValue(form: Record<string, any>, idx: number) {
  const list = (form.permissibleValues || []) as any[];
  const target = list[idx];
  if (target && editingPvKey.value === getPvKey(target)) {
    clearPvEditState();
  }
  list.splice(idx, 1);
  form.permissibleValues = list;
  const maxPage = Math.max(1, Math.ceil(filteredPvEntries.value.length / pvPageSize.value));
  if (pvPage.value > maxPage) pvPage.value = maxPage;
}

function normalizePvDraftLines(lines: any[] | undefined) {
  return (lines || []).filter((d) => String(d?.value ?? '').trim()).map((d) => ({
    ...d,
    value: String(d.value).trim(),
  }));
}

function cleanPvTextLines(lines: any[] | undefined) {
  return (lines || [])
    .filter((d) => String(d?.value ?? '').trim())
    .map((d) => ({
      ...(d.id ? { id: d.id } : {}),
      languageId: d.languageId || defaultLanguageId.value || null,
      value: String(d.value).trim(),
      sourceId: d.sourceId || null,
      contexts: (d.contexts || [])
        .filter((c: any) => c.contextId)
        .map((c: any) => ({ contextId: c.contextId, acceptability: c.acceptability || 'ADMITTED' })),
      namingConventionIds: d.namingConventionIds || [],
    }));
}

async function handleCreate() {
  await dialog.value?.open();
  const form = (dialog.value as any)?.form as Record<string, any> | undefined;
  if (form) {
    form.kind = 'DESCRIBED';
    form.enumKind = undefined;
    form.type = 'DESCRIBED';
    // 新建预填有效期起始为当日（ISO/IEC 11179-31 表 5 valid_period 必备；编辑模式不回填）
    form.validPeriodStart = todayStart();
    resetPvViewState(form);
  }
}

/** 当日 00:00:00（本地时区），与 date-picker 的 value-format 一致 */
function todayStart(): string {
  const d = new Date();
  const p = (n: number) => String(n).padStart(2, '0');
  return `${d.getFullYear()}-${p(d.getMonth() + 1)}-${p(d.getDate())}T00:00:00`;
}

async function handleEdit(row: Record<string, any>) {
  // 列表接口不返回许可值明细（listView 裁剪），必须拉详情再打开弹窗，
  // 否则表单里的 permissibleValues 为空，保存会清空该值域全部许可值。
  const detail = await valueDomainApi.get(row.id as string);
  await dialog.value?.open(detail as Record<string, unknown>);
  const form = (dialog.value as any)?.form as Record<string, any> | undefined;
  if (form) {
    form.kind = kindFromType(form.type);
    form.enumKind = form.kind === 'ENUMERATED' ? enumKindFromType(form.type) : undefined;
    resetPvViewState(form);
  }
}

function submitFn(data: Record<string, unknown>) {
  if (data.kind === 'DESCRIBED') {
    data.permissibleValues = [];
    data.permittedValuesFieldname = null;
    data.referencedConceptualDomainId = null;
    data.localEnumeratedConceptualDomainId = null;
  } else if (data.kind === 'ENUMERATED' && data.enumKind === 'LOCAL') {
    data.permittedValuesFieldname = null;
    data.referencedConceptualDomainId = null;
    data.describedConceptualDomainId = null;
    const source = [...(Array.isArray(data.permissibleValues) ? data.permissibleValues : [])] as any[];
    if (editingPvKey.value && pvEditDraft.value) {
      const editIdx = source.findIndex((pv) => getPvKey(pv) === editingPvKey.value);
      if (editIdx >= 0) source[editIdx] = { ...source[editIdx], ...pvEditDraft.value };
    }
    data.permissibleValues = source.map((entry: any) => {
      const permittedValue = String(entry?.permittedValue ?? '').trim();
      const designations = cleanPvTextLines(entry?.designations);
      if (!permittedValue || !designations.length) {
        throw new Error('存在未填写完整的许可值：请补全取值和至少一条指称后再保存');
      }
      return {
        permittedValue,
        designations,
        definitions: cleanPvTextLines(entry?.definitions),
        validPeriodStart: entry.validPeriodStart || null,
        validPeriodEnd: entry.validPeriodEnd || null,
      };
    });
  } else if (data.kind === 'ENUMERATED' && data.enumKind === 'REFERENCE') {
    data.permissibleValues = [];
    data.localEnumeratedConceptualDomainId = null;
    data.describedConceptualDomainId = null;
  }
  delete data.kind;
  delete data.enumKind;
  if (data.id) return valueDomainApi.update(data.id as string, data);
  return valueDomainApi.create(data);
}

async function handleDelete(row: Record<string, unknown>) {
  try {
    await valueDomainApi.delete(row.id as string);
    tableRef.value?.fetchData();
  } catch {
    // 失败提示已由 axios 拦截器统一弹出；此处吞掉避免未处理拒绝冒泡到错误边界导致整页崩溃
  }
}
useAutoOpenEdit(async (id) => {
  const detail = await valueDomainApi.get(id);
  await handleEdit(detail as Record<string, any>);
});
</script>

<style scoped>
.assoc-hint {
  margin-top: 4px;
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.pv-card-header {
  display: flex;
  align-items: center;
  gap: 10px;
}

.pv-total-hint {
  font-size: 12px;
  color: var(--el-text-color-secondary);
  font-weight: normal;
}

.pv-toolbar {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 12px;
  margin-bottom: 10px;
}

.pv-search-input {
  max-width: 260px;
}

.pv-list {
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 6px;
  overflow: hidden;
}

.pv-list-header,
.pv-browse-row {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 0 12px;
}

.pv-list-header {
  height: 34px;
  font-size: 12px;
  color: var(--el-text-color-secondary);
  background: var(--el-fill-color-light);
  border-bottom: 1px solid var(--el-border-color-lighter);
}

.pv-browse-row {
  min-height: 38px;
  padding-top: 3px;
  padding-bottom: 3px;
  font-size: 13px;
  background: var(--el-bg-color);
  transition: background-color 0.15s;
}

.pv-row-item + .pv-row-item {
  border-top: 1px solid var(--el-border-color-extra-light);
}

.pv-browse-row:hover {
  background: var(--el-fill-color-light);
}

.pv-col-value {
  flex: 0 0 110px;
  min-width: 0;
}

.pv-col-designation {
  flex: 1;
  min-width: 0;
}

.pv-col-actions {
  flex: 0 0 100px;
  text-align: right;
  white-space: nowrap;
}

.pv-value-text {
  font-weight: 600;
  font-family: ui-monospace, SFMono-Regular, Menlo, Consolas, monospace;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.pv-designation-text {
  color: var(--el-text-color-regular);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.pv-editor-panel {
  padding: 12px 14px 14px;
  background: var(--el-fill-color-lighter);
  border-left: 3px solid var(--el-color-primary);
}

.pv-editor-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 10px;
}

.pv-editor-title {
  font-size: 13px;
  font-weight: 600;
  color: var(--el-text-color-primary);
}

.pv-field-row {
  display: flex;
  align-items: flex-start;
  gap: 10px;
  margin-bottom: 8px;
}

.pv-field-label {
  flex: 0 0 56px;
  font-size: 13px;
  line-height: 24px;
  color: var(--el-text-color-regular);
}

.pv-field-label.required::before {
  content: '*';
  color: var(--el-color-danger);
  margin-right: 4px;
}

.pv-period-inputs {
  flex: 1;
  display: flex;
  gap: 8px;
}

.pv-editor-actions {
  display: flex;
  justify-content: flex-end;
  gap: 8px;
  margin-top: 10px;
}

.pv-pagination-bar {
  display: flex;
  justify-content: flex-end;
  margin-top: 10px;
}
</style>

<style>
.pv-default-definition-popper {
  max-width: 420px;
  line-height: 1.6;
  word-break: break-word;
}
</style>