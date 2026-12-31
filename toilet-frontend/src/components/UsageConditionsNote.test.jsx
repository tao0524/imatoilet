import { render, screen, within, waitFor } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { describe, it, expect, vi, beforeEach, afterEach } from 'vitest';
import '@testing-library/jest-dom';
import UsageConditionsNote from './UsageConditionsNote';
import ListPanel from '../pages/Search/ListPanel';
import MapPanel from '../pages/Search/MapPanel';
import Favorites from '../pages/Favorites';
import { server } from '../mocks/server';
import { http, HttpResponse } from 'msw';
import { API_BASE_URL } from '../config/api';

// 地図の部品だけを置きかえる（Google には通信しない）。吹き出しの中身は本物の MapPanel が作る。
vi.mock('./SafeGoogleMap', () => ({ SafeGoogleMap: ({ children }) => <div>{children}</div> }));
vi.mock('@react-google-maps/api', () => ({
  InfoWindow: ({ children }) => <div data-testid="info-window">{children}</div>,
  DirectionsRenderer: () => null,
}));

const winter = { id: 1, name: '国府グラウンド', lat: 36.2, lng: 137.2, equipment: ['WHEELCHAIR'], usageConditions: '冬期利用不可' };
const always = { id: 2, name: '駅前ポケットパーク公衆便所', lat: 36.1, lng: 137.3, equipment: ['OPEN_24H'], usageConditions: null };

describe('利用条件の注意書き', () => {
  it('データがある行だけ表示する', () => {
    const { container, rerender } = render(<UsageConditionsNote toilet={winter} />);
    expect(screen.getByText('利用条件: 冬期利用不可')).toBeInTheDocument();
    for (const v of [null, undefined, '', '   ']) {
      rerender(<UsageConditionsNote toilet={{ ...winter, usageConditions: v }} />);
      expect(container).toBeEmptyDOMElement();
    }
  });

  it('検索の一覧で、利用条件がある行のカードだけに出る', () => {
    render(<MemoryRouter><ListPanel filteredToilets={[winter, always]} /></MemoryRouter>);
    const card = (name) => screen.getByText(name).closest('.toilet-card');
    expect(within(card(winter.name)).getByText('利用条件: 冬期利用不可')).toBeInTheDocument();
    expect(within(card(always.name)).queryByText(/利用条件/)).toBeNull();
  });

  describe('地図の吹き出し', () => {
    beforeEach(() => { window.google = { maps: { Size: class {} } }; });
    afterEach(() => { delete window.google; });
    const popup = (id) => render(
      <MemoryRouter>
        <MapPanel filteredToilets={[winter, always]} selectedToiletId={id} setSelectedToiletId={() => {}} setMapBounds={() => {}} />
      </MemoryRouter>
    );

    it('利用条件があれば、名前のあと・「詳細を見る」の前に出る', () => {
      popup(1);
      const box = screen.getByTestId('info-window');
      const text = box.textContent;
      expect(text.indexOf('国府グラウンド')).toBeLessThan(text.indexOf('冬期利用不可'));
      expect(text.indexOf('冬期利用不可')).toBeGreaterThan(-1);
      expect(text.indexOf('冬期利用不可')).toBeLessThan(text.indexOf('徒歩'));
    });

    it('利用条件がなければ出ない', () => {
      popup(2);
      expect(within(screen.getByTestId('info-window')).queryByText(/利用条件/)).toBeNull();
    });
  });

  it('よく使うトイレにも出る', async () => {
    localStorage.setItem('imatoilet_favorites', JSON.stringify(['1', '2']));
    server.use(http.get(`${API_BASE_URL}/:id`, ({ params }) => HttpResponse.json(params.id === '1' ? winter : always)));
    render(<MemoryRouter><Favorites /></MemoryRouter>);
    await waitFor(() => expect(screen.getByText(winter.name)).toBeInTheDocument());
    expect(screen.getAllByText(/利用条件/)).toHaveLength(1);
    expect(within(screen.getByText(winter.name).closest('.fav-card')).getByText('利用条件: 冬期利用不可')).toBeInTheDocument();
    localStorage.removeItem('imatoilet_favorites');
  });
});
