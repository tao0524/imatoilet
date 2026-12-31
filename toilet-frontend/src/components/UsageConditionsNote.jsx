// toilet-frontend/src/components/UsageConditionsNote.jsx
// 利用条件（冬期利用不可・利用時間など）の注意書き。データがある行だけ表示する。
// 詳細画面を開かなくても、行く前に気づけるように、地図の吹き出し・検索の一覧・よく使うトイレで使う。
import { usageConditionsText } from '../displayFields';

const NOTE_STYLE = {
  margin: '0 0 10px',
  padding: '6px 8px',
  border: '1px solid #ffb74d',
  borderRadius: '6px',
  background: '#fff8e1',
  color: '#7a2e00',
  fontSize: '0.85rem',
  fontWeight: 'bold',
  lineHeight: 1.4,
  textAlign: 'left',
  whiteSpace: 'pre-wrap',
  overflowWrap: 'anywhere',
};

function UsageConditionsNote({ toilet }) {
  const text = usageConditionsText(toilet);
  if (text === null) return null;
  return (
    <div style={NOTE_STYLE}>
      <span aria-hidden="true">⚠️ </span>
      <span>利用条件: {text}</span>
    </div>
  );
}

export default UsageConditionsNote;
