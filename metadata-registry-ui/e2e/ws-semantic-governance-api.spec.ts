import { test, expect } from '@playwright/test';

const API_BASE = 'http://localhost:18001';

test.describe('WS/T 363/364-2023 衍生元数据全量语义治理 API 冒烟验证', () => {
  test('1. 四类标准关联覆盖率与多跳一致性（CD_MISMATCH = 0）', async ({ request }) => {
    const covRes = await request.get(`${API_BASE}/api/v1/associations/coverage`);
    expect(covRes.status()).toBe(200);
    const covBody = await covRes.json();
    const items = Array.isArray(covBody) ? covBody : (covBody.data ?? covBody.items ?? []);
    const byType = Object.fromEntries(items.map((x: any) => [x.associationType, x]));

    // 2,212 DE 100% 绑定 DEC
    expect(byType['data-element-meaning'].totalCount).toBe(2212);
    expect(byType['data-element-meaning'].linkedCount).toBe(2212);
    expect(byType['data-element-meaning'].unlinkedCount).toBe(0);

    // 2,212 DE 中 2,209 绑定 VD，3 条标准缺失 CV 保持 NULL（ERRATA-WS2023-005）
    expect(byType['data-element-domain'].totalCount).toBe(2212);
    expect(byType['data-element-domain'].linkedCount).toBe(2209);
    expect(byType['data-element-domain'].unlinkedCount).toBe(3);

    // 全部 2,144 DEC 100% 绑定 CD
    expect(byType['data-element-concept-domain'].totalCount).toBe(2144);
    expect(byType['data-element-concept-domain'].unlinkedCount).toBe(0);

    // 全部 709 VD (300 CV + 409 衍生 VD) 100% 绑定 CD
    expect(byType['value-domain-meaning'].totalCount).toBe(709);
    expect(byType['value-domain-meaning'].unlinkedCount).toBe(0);

    // 多跳一致性：MISMATCH 必须为 0
    const mmRes = await request.get(
      `${API_BASE}/api/v1/associations/query?associationType=data-element-domain&mode=CD_MISMATCH&consistencyFilter=MISMATCH&page=0&size=20`
    );
    expect(mmRes.status()).toBe(200);
    const mm = await mmRes.json();
    const mmTotal = mm.data?.totalElements ?? mm.totalElements ?? 0;
    expect(mmTotal).toBe(0);
  });

  test('2. 性别代码与民族类别代码值域归并、无「值域」后缀、概念域无表示层词', async ({ request }) => {
    const sexRes = await request.get(`${API_BASE}/api/v1/value-domains?q=${encodeURIComponent('生理性别')}&page=0&size=20`);
    expect(sexRes.status()).toBe(200);
    const sexList = (await sexRes.json()).data.content;
    expect(sexList.length).toBe(1);
    const sexVd = sexList[0];
    expect(sexVd.meta.identifier).toBe('VD.STD.GBT2261.1');
    expect(sexVd.label).toBe('生理性别代码');
    expect(sexVd.conceptualDomainLabel).toBe('生理性别');
    expect(sexVd.label).not.toContain('值域');

    const ethRes = await request.get(`${API_BASE}/api/v1/value-domains?q=${encodeURIComponent('民族类别代码')}&page=0&size=20`);
    expect(ethRes.status()).toBe(200);
    const ethList = (await ethRes.json()).data.content;
    expect(ethList.length).toBe(1);
    expect(ethList[0].meta.identifier).toBe('VD.STD.GB3304');
    expect(ethList[0].label).toBe('民族类别代码');
    expect(ethList[0].conceptualDomainLabel).toBe('民族类别');

    // 概念域抽检：民族类别不含「值域」「代码」
    const cdRes = await request.get(`${API_BASE}/api/v1/conceptual-domains?q=${encodeURIComponent('民族类别')}&page=0&size=20`);
    expect(cdRes.status()).toBe(200);
    const cdList = (await cdRes.json()).data.content;
    expect(cdList.some((c: any) => c.label === '民族类别')).toBe(true);
    for (const c of cdList) {
      expect(String(c.label)).not.toContain('值域');
      expect(String(c.label)).not.toContain('代码');
    }
  });

  test('3. 计量三元体系（MC=20, DIM=20, UoM=60）与全库概念组件（OC=26, PROP=36, DEC=2144）就绪', async ({ request }) => {
    const checks: Array<[string, number]> = [
      ['/api/v1/measure-classes?page=0&size=5', 20],
      ['/api/v1/dimensionalities?page=0&size=5', 20],
      ['/api/v1/units-of-measure?page=0&size=5', 60],
      ['/api/v1/object-classes?page=0&size=5', 26],
      ['/api/v1/properties?page=0&size=5', 36],
      ['/api/v1/data-element-concepts?page=0&size=5', 2144],
      ['/api/v1/data-elements?page=0&size=5', 2212],
      ['/api/v1/value-domains?page=0&size=5', 709],
      ['/api/v1/conceptual-domains?page=0&size=5', 517],
      ['/api/v1/value-domains?type=LOCAL_ENUMERATED&page=0&size=5', 460],
      ['/api/v1/value-domains?type=REFERENCE_ENUMERATED&page=0&size=5', 15],
      ['/api/v1/value-domains?type=DESCRIBED&page=0&size=5', 234],
      ['/api/v1/conceptual-domains?type=LOCAL_ENUMERATED&page=0&size=5', 444],
      ['/api/v1/conceptual-domains?type=REFERENCE_ENUMERATED&page=0&size=5', 13],
      ['/api/v1/conceptual-domains?type=DESCRIBED&page=0&size=5', 60],
    ];
    for (const [path, expected] of checks) {
      const res = await request.get(`${API_BASE}${path}`);
      expect(res.status(), `GET ${path}`).toBe(200);
      const body = await res.json();
      const total = body.data?.totalElements ?? body.totalElements;
      expect(total, `totalElements for ${path}`).toBe(expected);
    }
  });

  test('4. 语义正交性抽检：中医病名 vs 中医证候分立、阴阳性倒置分立值域共享概念域', async ({ request }) => {
    const tcmRes = await request.get(`${API_BASE}/api/v1/value-domains?q=${encodeURIComponent('中医')}&page=0&size=50`);
    expect(tcmRes.status()).toBe(200);
    const tcmList = (await tcmRes.json()).data.content;
    const idents = tcmList.map((v: any) => v.meta.identifier);
    expect(idents).toContain('VD.STD.GBT15657.B');
    expect(idents).toContain('VD.STD.GBT15657.Z');

    const pnRes = await request.get(`${API_BASE}/api/v1/value-domains?q=${encodeURIComponent('阴阳性定性结果代码')}&page=0&size=20`);
    expect(pnRes.status()).toBe(200);
    const pnList = (await pnRes.json()).data.content;
    expect(pnList.length).toBe(2);
    // 码值倒置两条分立值域指向同一个概念域
    const cdIds = new Set(pnList.map((v: any) => v.conceptualDomainId));
    expect(cdIds.size).toBe(1);
    expect(pnList[0].conceptualDomainLabel).toBe('阴阳性定性结果');
  });

  test('5. Phase 2 上游标准与布尔值域三层枚举化（LOCAL_ENUM / REF_ENUM / DESC）实测', async ({ request }) => {
    // 5a. VD.STD.GBT2261.1 生理性别代码 -> LOCAL_ENUMERATED 且含 GB/T 2261.1-2003 4 项允许值 (0/1/2/9)
    const sexListRes = await request.get(`${API_BASE}/api/v1/value-domains?q=${encodeURIComponent('生理性别代码')}&page=0&size=10`);
    expect(sexListRes.status()).toBe(200);
    const sexSummary = (await sexListRes.json()).data.content.find((v: any) => v.meta.identifier === 'VD.STD.GBT2261.1');
    expect(sexSummary).toBeTruthy();
    expect(sexSummary.type).toBe('LOCAL_ENUMERATED');
    const sexDetail = (await (await request.get(`${API_BASE}/api/v1/value-domains/${sexSummary.id}`)).json()).data;
    expect(sexDetail.type).toBe('LOCAL_ENUMERATED');
    const sexCodes = (sexDetail.permissibleValues ?? []).map((p: any) => p.permittedValue).sort();
    expect(sexCodes).toEqual(['0', '1', '2', '9']);

    // 5b. VD.STD.GB3304 民族类别代码 -> LOCAL_ENUMERATED 且含 56 个法定民族（含 36 毛南族）
    const ethListRes = await request.get(`${API_BASE}/api/v1/value-domains?q=${encodeURIComponent('民族类别代码')}&page=0&size=10`);
    const ethSummary = (await ethListRes.json()).data.content.find((v: any) => v.meta.identifier === 'VD.STD.GB3304');
    expect(ethSummary?.type).toBe('LOCAL_ENUMERATED');
    const ethDetail = (await (await request.get(`${API_BASE}/api/v1/value-domains/${ethSummary.id}`)).json()).data;
    expect((ethDetail.permissibleValues ?? []).length).toBe(56);
    const pv36 = ethDetail.permissibleValues.find((p: any) => p.permittedValue === '36');
    expect(pv36?.meaningLabel ?? pv36?.valueMeaningLabel ?? pv36?.label).toContain('毛南族');

    // 5c. VD.COM.BOOL.001 布尔标志 -> LOCAL_ENUMERATED 且含 T/F 2 项允许值
    const boolListRes = await request.get(`${API_BASE}/api/v1/value-domains?q=${encodeURIComponent('布尔标志')}&page=0&size=10`);
    const boolSummary = (await boolListRes.json()).data.content.find((v: any) => v.meta.identifier === 'VD.COM.BOOL.001');
    expect(boolSummary?.type).toBe('LOCAL_ENUMERATED');
    const boolDetail = (await (await request.get(`${API_BASE}/api/v1/value-domains/${boolSummary.id}`)).json()).data;
    expect((boolDetail.permissibleValues ?? []).map((p: any) => p.permittedValue).sort()).toEqual(['F', 'T']);

    // 5d. VD.STD.GBT14396 疾病分类代码 -> REFERENCE_ENUMERATED 且具非空 permittedValuesFieldname
    const icdListRes = await request.get(`${API_BASE}/api/v1/value-domains?q=${encodeURIComponent('疾病分类代码')}&page=0&size=20`);
    const icdSummary = (await icdListRes.json()).data.content.find((v: any) => v.meta.identifier === 'VD.STD.GBT14396');
    expect(icdSummary?.type).toBe('REFERENCE_ENUMERATED');
    const icdDetail = (await (await request.get(`${API_BASE}/api/v1/value-domains/${icdSummary.id}`)).json()).data;
    expect(icdDetail.type).toBe('REFERENCE_ENUMERATED');
    expect(icdDetail.permittedValuesFieldname).toBe('icd10_code');

    // 5e. VD.STD.GB11714 全国组织机构代码 -> 保持 DESCRIBED
    const orgListRes = await request.get(`${API_BASE}/api/v1/value-domains?q=${encodeURIComponent('全国组织机构代码')}&page=0&size=10`);
    const orgSummary = (await orgListRes.json()).data.content.find((v: any) => v.meta.identifier === 'VD.STD.GB11714');
    expect(orgSummary?.type).toBe('DESCRIBED');
  });
});
