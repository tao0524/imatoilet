import { describe, it, expect } from 'vitest';
import {
  KNOWN_DATASETS,
  UNRATED_LABEL, validCleanliness, cleanlinessText, cleanlinessStars, cleanlinessForFilter,
  usageConditionsText, safeHttpsUrl, sourceAttribution,
} from './displayFields';

describe('清潔度の表示', () => {
  it('空や 1〜5 の整数でない値は「未評価」', () => {
    for (const v of [null, undefined, 0, 6, 2.5, '3', Number.NaN]) {
      expect(validCleanliness(v)).toBeNull();
      expect(cleanlinessText(v)).toBe(UNRATED_LABEL);
      expect(cleanlinessStars(v)).toBe(UNRATED_LABEL);
    }
  });

  it('1〜5 は星と数で表示する', () => {
    expect(cleanlinessText(1)).toBe('⭐ (1)');
    expect(cleanlinessText(5)).toBe('⭐⭐⭐⭐⭐ (5)');
    expect(cleanlinessStars(3)).toBe('⭐⭐⭐');
  });

  it('絞り込みでは、空の行を3として数える', () => {
    expect(cleanlinessForFilter(null)).toBe(3);
    expect(cleanlinessForFilter(undefined)).toBe(3);
    expect(cleanlinessForFilter(1)).toBe(1);
    expect(cleanlinessForFilter(5)).toBe(5);
  });

  it('未評価は3以上に含め、4以上には含めず、表示は未評価を維持する', () => {
    for (const value of [null, undefined, 0, 6]) {
      expect(cleanlinessForFilter(value)).toBeGreaterThanOrEqual(3);
      expect(cleanlinessForFilter(value)).toBeLessThan(4);
      expect(cleanlinessText(value)).toBe(UNRATED_LABEL);
    }
  });
});

describe('利用条件の表示', () => {
  it('データがある行だけ表示する', () => {
    expect(usageConditionsText({ usageConditions: '  8:00〜17:00  ' })).toBe('8:00〜17:00');
    expect(usageConditionsText({ usageConditions: '   ' })).toBeNull();
    expect(usageConditionsText({ usageConditions: null })).toBeNull();
    expect(usageConditionsText({})).toBeNull();
    expect(usageConditionsText(null)).toBeNull();
  });
});

describe('出典の表示', () => {
  it('https の URL だけをリンクにする', () => {
    expect(safeHttpsUrl('https://example.com/a')).toBe('https://example.com/a');
    expect(safeHttpsUrl('http://example.com/a')).toBeNull();
    expect(safeHttpsUrl('javascript:alert(1)')).toBeNull();
    expect(safeHttpsUrl('not a url')).toBeNull();
    expect(safeHttpsUrl(null)).toBeNull();
  });

  it('出典も URL もなければ表示しない', () => {
    expect(sourceAttribution({})).toBeNull();
    expect(sourceAttribution({ source: '  ', sourceUrl: 'http://example.com' })).toBeNull();
  });

  it('岐阜県の3つのデータセットは、改変して利用するときの帰属の文を作る', () => {
    const cases = [
      ['https://gifu-opendata.pref.gifu.lg.jp/dataset/c212032-016', '【高山市】公衆トイレ一覧、高山市、'],
      ['https://gifu-opendata.pref.gifu.lg.jp/dataset/c212024-014/', '【大垣市】公衆トイレ一覧、大垣市、'],
      ['https://gifu-opendata.pref.gifu.lg.jp/dataset/c214213-019', '【本巣郡北方町】公衆トイレ一覧、北方町、'],
    ];
    for (const [url, tail] of cases) {
      const a = sourceAttribution({ source: '岐阜県オープンデータ', sourceUrl: url });
      expect(a.credit).toBe(`このデータは以下の著作物を改変して利用しています。${tail}`);
      expect(a.license.name).toBe('クリエイティブ・コモンズ・ライセンス 表示4.0国際');
      expect(a.license.url).toBe('https://creativecommons.org/licenses/by/4.0/deed.ja');
    }
  });

  it('横浜市の掲載ページは、横浜市の帰属の文と CC BY 4.0 を出す', () => {
    const url = 'https://www.city.yokohama.lg.jp/kurashi/sumai-kurashi/gomi-recycle/shinyo/toilet.html';
    const a = sourceAttribution({ source: '横浜市', sourceUrl: url });
    expect(a.source).toBe('横浜市');
    expect(a.url).toBe(url);
    expect(a.credit).toBe('出典：横浜市「横浜市公衆トイレ一覧」、データを加工して作成。');
    expect(a.license.name).toBe('CC BY 4.0');
    expect(a.license.url).toBe('https://creativecommons.org/licenses/by/4.0/legalcode.ja');
  });

  it('横浜市を足しても、岐阜県の3つの文は前と1文字も変わらない', () => {
    const before = {
      'https://gifu-opendata.pref.gifu.lg.jp/dataset/c212032-016': 'このデータは以下の著作物を改変して利用しています。【高山市】公衆トイレ一覧、高山市、',
      'https://gifu-opendata.pref.gifu.lg.jp/dataset/c212024-014': 'このデータは以下の著作物を改変して利用しています。【大垣市】公衆トイレ一覧、大垣市、',
      'https://gifu-opendata.pref.gifu.lg.jp/dataset/c214213-019': 'このデータは以下の著作物を改変して利用しています。【本巣郡北方町】公衆トイレ一覧、北方町、',
    };
    for (const [url, credit] of Object.entries(before)) {
      const a = sourceAttribution({ source: '岐阜県オープンデータ', sourceUrl: url });
      expect(a.credit).toBe(credit);
      expect(a.license).toEqual({ name: 'クリエイティブ・コモンズ・ライセンス 表示4.0国際', url: 'https://creativecommons.org/licenses/by/4.0/deed.ja' });
    }
  });

  it('横浜市のほかのページ（クエリ付きなど）は、知らないデータセットとして扱う', () => {
    const a = sourceAttribution({ source: '横浜市', sourceUrl: 'https://www.city.yokohama.lg.jp/kurashi/sumai-kurashi/gomi-recycle/shinyo/toilet.html?x=1' });
    expect(a.credit).toBeNull();
    expect(a.license).toBeNull();
  });

  it('京都市のデータセットのページは、京都市の帰属の文と CC BY 4.0 を出す（ほかの市の文は変わらない）', () => {
    const url = 'https://data.city.kyoto.lg.jp/dataset/00307/';
    const a = sourceAttribution({ source: '京都市', sourceUrl: url });
    expect(a.source).toBe('京都市');
    expect(a.url).toBe(url);
    expect(a.credit).toBe('出典：京都市「公衆トイレ一覧」、データを加工して作成。');
    expect(a.license.name).toBe('CC BY 4.0');
    expect(a.license.url).toBe('https://creativecommons.org/licenses/by/4.0/deed.ja');
    const y = sourceAttribution({ source: '横浜市', sourceUrl: 'https://www.city.yokohama.lg.jp/kurashi/sumai-kurashi/gomi-recycle/shinyo/toilet.html' });
    expect(y.credit).toBe('出典：横浜市「横浜市公衆トイレ一覧」、データを加工して作成。');
    const g = sourceAttribution({ source: '高山市', sourceUrl: 'https://gifu-opendata.pref.gifu.lg.jp/dataset/c212032-016' });
    expect(g.credit).toBe('このデータは以下の著作物を改変して利用しています。【高山市】公衆トイレ一覧、高山市、');
  });

  it('京都市のほかのページ（リソースのページ・クエリ付き・別のデータセット）は、知らないデータセットとして扱う', () => {
    for (const url of ['https://data.city.kyoto.lg.jp/resource/?id=20314', 'https://data.city.kyoto.lg.jp/dataset/00307/?x=1', 'https://data.city.kyoto.lg.jp/dataset/00308/']) {
      const a = sourceAttribution({ source: '京都市', sourceUrl: url });
      expect(a.credit).toBeNull();
      expect(a.license).toBeNull();
    }
  });

  it('静岡県のカタログの市町の一覧は、静岡県の規約の帰属の文と CC BY 4.0 を出す', () => {
    const url = 'https://opendata.pref.shizuoka.jp/dataset/10239.html';
    const a = sourceAttribution({ source: '藤枝市（静岡県オープンデータカタログ経由）', sourceUrl: url });
    expect(a.source).toBe('藤枝市（静岡県オープンデータカタログ経由）');
    expect(a.url).toBe(url);
    expect(a.credit).toBe('このデータは以下の著作物を改変して利用しています。藤枝市公衆トイレ一覧、静岡県、藤枝市、');
    expect(a.license.name).toBe('クリエイティブ・コモンズ・ライセンス 表示 4.0 国際');
    expect(a.license.url).toBe('https://creativecommons.org/licenses/by/4.0/deed.ja');
    const b = sourceAttribution({ source: '伊豆の国市（静岡県オープンデータカタログ経由）', sourceUrl: 'https://opendata.pref.shizuoka.jp/dataset/fuji-1027.html' });
    expect(b.credit).toBe('このデータは以下の著作物を改変して利用しています。伊豆の国市観光トイレ一覧、静岡県、伊豆の国市、');
    expect(Object.keys(KNOWN_DATASETS).filter((k) => k.startsWith('https://opendata.pref.shizuoka.jp/')).length).toBe(21);
  });

  it('静岡県のカタログのほかのページは、知らないデータセットとして扱う', () => {
    for (const url of ['https://opendata.pref.shizuoka.jp/dataset/12649.html', 'https://opendata.pref.shizuoka.jp/dataset/10239.html?x=1', 'https://opendata.pref.shizuoka.jp/']) {
      const a = sourceAttribution({ source: '静岡県', sourceUrl: url });
      expect(a.credit).toBeNull();
      expect(a.license).toBeNull();
    }
  });

  it('千葉県・埼玉県のサイトの市町の一覧は、2県の規約の「加工して作成」の文と、公共データ利用規約（第1.0版）を出す', () => {
    const url = 'https://opendata.pref.chiba.lg.jp/datasets/3469';
    const a = sourceAttribution({ source: '流山市（千葉県オープンデータサイト経由）', sourceUrl: url });
    expect(a.url).toBe(url);
    expect(a.credit).toBe('「【流山市】公衆トイレ一覧」（千葉県オープンデータサイト）（https://opendata.pref.chiba.lg.jp/datasets/3469）を加工して作成（加工：imatoilet）。');
    expect(a.license.name).toBe('公共データ利用規約（第1.0版）');
    expect(a.license.url).toBe('https://www.digital.go.jp/resources/open_data/public_data_license_v1.0');
    const b = sourceAttribution({ source: '川越市（埼玉県オープンデータポータルサイト経由）', sourceUrl: 'https://opendata.pref.saitama.lg.jp/datasets/14' });
    expect(b.credit).toBe('「【川越市】公衆トイレ一覧」（埼玉県オープンデータポータルサイト）（https://opendata.pref.saitama.lg.jp/datasets/14）を加工して作成（加工：imatoilet）。');
    expect(Object.keys(KNOWN_DATASETS).filter((k) => k.startsWith('https://opendata.pref.chiba.lg.jp/')).length).toBe(7);
    expect(Object.keys(KNOWN_DATASETS).filter((k) => k.startsWith('https://opendata.pref.saitama.lg.jp/')).length).toBe(10);
  });

  it('千葉県・埼玉県のサイトのほかのページは、知らないデータセットとして扱う', () => {
    for (const url of ['https://opendata.pref.chiba.lg.jp/datasets/3289', 'https://opendata.pref.chiba.lg.jp/datasets/3469?x=1', 'https://opendata.pref.saitama.lg.jp/datasets/3469']) {
      const a = sourceAttribution({ source: '千葉県', sourceUrl: url });
      expect(a.credit).toBeNull();
      expect(a.license).toBeNull();
    }
  });

  it('知らないデータセットは、出典名と URL だけ', () => {
    const a = sourceAttribution({ source: 'OpenStreetMap', sourceUrl: 'https://www.openstreetmap.org/' });
    expect(a.source).toBe('OpenStreetMap');
    expect(a.url).toBe('https://www.openstreetmap.org/');
    expect(a.credit).toBeNull();
    expect(a.license).toBeNull();
  });
});
