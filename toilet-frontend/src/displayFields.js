// toilet-frontend/src/displayFields.js
// 清潔度・利用条件・出典の表示を1か所で決める。
// - 清潔度が空（null・未入力・1〜5の整数でない）の行は「未評価」と表示する。星3にしない。
// - 利用条件と出典は、データがある行だけ表示する。
// - 出典の帰属（CC BY）は、手元の資料で確かめたデータセットだけ文を作る。知らないデータセットは、出典名と URL だけを出す。
// - 検索の「清潔度◯以上」の絞り込みでは、空の行を3として数える（今までと同じ動き）。

export const UNRATED_LABEL = '未評価';

/** 清潔度が 1〜5 の整数なら、その値。それ以外（null・undefined・0・6・小数・文字）は null。 */
export function validCleanliness(value) {
  return Number.isInteger(value) && value >= 1 && value <= 5 ? value : null;
}

/** 詳細画面の清潔度の表示。空なら「未評価」。 */
export function cleanlinessText(value) {
  const c = validCleanliness(value);
  return c === null ? UNRATED_LABEL : `${'⭐'.repeat(c)} (${c})`;
}

/** 地図の吹き出しの清潔度の表示（星だけ）。空なら「未評価」。 */
export function cleanlinessStars(value) {
  const c = validCleanliness(value);
  return c === null ? UNRATED_LABEL : '⭐'.repeat(c);
}

/** 検索の絞り込み用の値。今の動きのまま、空の行は3として数える。 */
export function cleanlinessForFilter(value) {
  const c = validCleanliness(value);
  return c === null ? 3 : c;
}

/** 利用条件。空白だけ・空・null なら null（表示しない）。 */
export function usageConditionsText(toilet) {
  const v = toilet && typeof toilet.usageConditions === 'string' ? toilet.usageConditions.trim() : '';
  return v === '' ? null : v;
}

/** https の URL だけを返す（それ以外は null。リンクにしない）。 */
export function safeHttpsUrl(value) {
  if (typeof value !== 'string') return null;
  try {
    const u = new URL(value.trim());
    return u.protocol === 'https:' ? u.toString() : null;
  } catch {
    return null;
  }
}

// 岐阜県オープンデータカタログサイト利用規約（記事ID 0075247、2025-10-01 更新）で帰属の形を確かめた3つ。
const CC_BY_40 = { name: 'クリエイティブ・コモンズ・ライセンス 表示4.0国際', url: 'https://creativecommons.org/licenses/by/4.0/deed.ja' };
// 第81工程（案）：静岡県オープンデータカタログの利用規約（2027-01-02 に確かめた写し）の「改変して利用されるとき」の形。
// 「このデータは以下の著作物を改変して利用しています。[題名]、静岡県[その他の著作権者]、（ライセンスへのリンク）」
const CC_BY_40_SHIZUOKA = { name: 'クリエイティブ・コモンズ・ライセンス 表示 4.0 国際', url: 'https://creativecommons.org/licenses/by/4.0/deed.ja' };
const SHIZUOKA_LISTS = [
  ['12493', '静岡市道路休憩施設（推奨データセット）', '静岡市'],
  ['9155', '公衆トイレ一覧', '沼津市'],
  ['10770', '三島市　公衆トイレ一覧', '三島市'],
  ['9573', '伊東市公衆トイレ一覧', '伊東市'],
  ['10911', '焼津市_0008_公衆トイレ一覧', '焼津市'],
  ['9776', '掛川市公衆トイレ一覧', '掛川市'],
  ['10239', '藤枝市公衆トイレ一覧', '藤枝市'],
  ['9490', '御殿場市公衆トイレ一覧', '御殿場市'],
  ['9500', '下田市公衆トイレ一覧', '下田市'],
  ['10922', '裾野市　013_公衆トイレ一覧', '裾野市'],
  ['12251', '公衆トイレ一覧', '湖西市'],
  ['12973', '自治体標準オープンデータセット（R7）', '伊豆市'],
  ['8706', '御前崎市公衆トイレ一覧', '御前崎市'],
  ['11012', '菊川市公衆トイレ一覧', '菊川市'],
  ['fuji-1027', '伊豆の国市観光トイレ一覧', '伊豆の国市'],
  ['9850', '08_公衆トイレ一覧（牧之原市）', '牧之原市'],
  ['8079', '公衆トイレ一覧', '西伊豆町'],
  ['10228', '公衆トイレ一覧', '函南町'],
  ['9619', '公衆トイレ一覧', '長泉町'],
  ['8299', '公衆トイレ一覧', '小山町'],
  ['12665', '公衆トイレ一覧', '森町'],
];
const SHIZUOKA_DATASETS = Object.fromEntries(SHIZUOKA_LISTS.map(([id, title, city]) => [
  `https://opendata.pref.shizuoka.jp/dataset/${id}.html`, { title, holder: `静岡県、${city}`, license: CC_BY_40_SHIZUOKA },
]));
// 第82工程（案）：千葉県・埼玉県のオープンデータのサイトの利用規約（2027-01-02 に確かめた写し）。公共データ利用規約（第1.0版）で、CC BY ではない。
// 加工して使うときの記載例「「○○動向調査」（千葉県オープンデータサイト）（当該ページのURL）を加工して作成」の形に、加工した人の名前を足す。
const PDL_10 = { name: '公共データ利用規約（第1.0版）', url: 'https://www.digital.go.jp/resources/open_data/public_data_license_v1.0' };
const PDL_SITES = [
  ['千葉県オープンデータサイト', 'https://opendata.pref.chiba.lg.jp/datasets/', [
    ['2419', '【銚子市】公衆トイレ一覧', '銚子市'],
    ['3050', '【館山市】公衆トイレ一覧', '館山市'],
    ['3469', '【流山市】公衆トイレ一覧', '流山市'],
    ['3754', '【浦安市】浦安市公衆トイレ一覧', '浦安市'],
    ['3898', '【匝瑳市】公衆トイレ一覧', '匝瑳市'],
    ['4046', '【栄町】公衆トイレ一覧', '栄町'],
    ['4053', '【多古町】公衆トイレ一覧', '多古町'],
  ]],
  ['埼玉県オープンデータポータルサイト', 'https://opendata.pref.saitama.lg.jp/datasets/', [
    ['14', '【川越市】公衆トイレ一覧', '川越市'],
    ['1480', '【本庄市】公衆トイレ一覧', '本庄市'],
    ['3055', '【春日部市】公衆トイレ一覧', '春日部市'],
    ['1004', '【狭山市】公衆トイレ一覧', '狭山市'],
    ['1081', '【鴻巣市】公衆トイレ一覧', '鴻巣市'],
    ['153', '【上尾市】公衆トイレ一覧', '上尾市'],
    ['531', '【越谷市】公衆トイレ一覧', '越谷市'],
    ['885', '【和光市】公衆トイレ一覧', '和光市'],
    ['203', '【新座市】公衆トイレ一覧', '新座市'],
    ['2530', '【坂戸市】公衆トイレ一覧', '坂戸市'],
  ]],
];
const PDL_DATASETS = Object.fromEntries(PDL_SITES.flatMap(([site, base, lists]) => lists.map(([id, title, city]) => [
  base + id, { title, holder: city, license: PDL_10, credit: `「${title}」（${site}）（${base}${id}）を加工して作成（加工：imatoilet）。` },
])));
export const KNOWN_DATASETS = {
  'https://gifu-opendata.pref.gifu.lg.jp/dataset/c212024-014': { title: '【大垣市】公衆トイレ一覧', holder: '大垣市', license: CC_BY_40 },
  'https://gifu-opendata.pref.gifu.lg.jp/dataset/c212032-016': { title: '【高山市】公衆トイレ一覧', holder: '高山市', license: CC_BY_40 },
  'https://gifu-opendata.pref.gifu.lg.jp/dataset/c214213-019': { title: '【本巣郡北方町】公衆トイレ一覧', holder: '北方町', license: CC_BY_40 },
  // 第78工程（案）：横浜市の掲載ページの本文（2026-12-19 に確かめた写し evidence/from_v1/yokohama_toilet_page.html）の帰属の形。
  // 岐阜県の規約の文の形ではないので、文をそのまま持たせる（credit があれば、その文を使う）。
  'https://www.city.yokohama.lg.jp/kurashi/sumai-kurashi/gomi-recycle/shinyo/toilet.html': {
    title: '横浜市公衆トイレ一覧', holder: '横浜市',
    license: { name: 'CC BY 4.0', url: 'https://creativecommons.org/licenses/by/4.0/legalcode.ja' },
    credit: '出典：横浜市「横浜市公衆トイレ一覧」、データを加工して作成。',
  },
  // 第80工程（案）：京都市オープンデータのデータセット 00307 のページ（2026-12-19 と 2027-01-02 に確かめた写し）。
  // ページの表示は「データのライセンス CC-BY 4.0（表示）」「著作権者 京都市」。決まった文の形は書かれていないので、横浜市と同じ形にする。
  'https://data.city.kyoto.lg.jp/dataset/00307': {
    title: '公衆トイレ一覧', holder: '京都市',
    license: { name: 'CC BY 4.0', url: 'https://creativecommons.org/licenses/by/4.0/deed.ja' },
    credit: '出典：京都市「公衆トイレ一覧」、データを加工して作成。',
  },
  ...SHIZUOKA_DATASETS,
  ...PDL_DATASETS,
};

/**
 * 出典の表示。source も sourceUrl もなければ null（表示しない）。
 * 知っているデータセットなら、岐阜県の規約の「改変して利用するとき」のクレジットの形の文と、ライセンスへのリンクを返す。
 */
export function sourceAttribution(toilet) {
  const source = toilet && typeof toilet.source === 'string' && toilet.source.trim() !== '' ? toilet.source.trim() : null;
  const url = safeHttpsUrl(toilet && toilet.sourceUrl);
  if (source === null && url === null) return null;
  const known = url !== null ? KNOWN_DATASETS[url.replace(/\/$/, '')] : undefined;
  if (!known) return { source, url, credit: null, license: null };
  return {
    source, url,
    credit: known.credit || `このデータは以下の著作物を改変して利用しています。${known.title}、${known.holder}、`,
    license: known.license,
  };
}
