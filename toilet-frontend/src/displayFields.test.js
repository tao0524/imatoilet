import { describe, it, expect } from 'vitest';
import {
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

  it('知らないデータセットは、出典名と URL だけ', () => {
    const a = sourceAttribution({ source: 'OpenStreetMap', sourceUrl: 'https://www.openstreetmap.org/' });
    expect(a.source).toBe('OpenStreetMap');
    expect(a.url).toBe('https://www.openstreetmap.org/');
    expect(a.credit).toBeNull();
    expect(a.license).toBeNull();
  });
});
