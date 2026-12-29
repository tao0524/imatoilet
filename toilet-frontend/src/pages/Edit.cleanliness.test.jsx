import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { loadUserToilets, saveUserToilets } from '../utils';
import Edit from './Edit';

vi.mock('../utils', () => ({
  loadUserToilets: vi.fn(),
  saveUserToilets: vi.fn(),
  buildEquipmentArray: () => [],
  normalizeEquipment: () => new Set(),
}));

vi.mock('../components/ToiletForm', () => ({
  default: ({ formData, setFormData, onSubmit }) => (
    <form onSubmit={onSubmit}>
      <input aria-label="名称" value={formData.name}
        onChange={(event) => setFormData({ ...formData, name: event.target.value })} />
      <button type="button" onClick={() => setFormData({ ...formData, cleanliness: 4 })}>星4</button>
      <button type="submit">保存</button>
    </form>
  ),
}));

describe('未評価の編集', () => {
  beforeEach(() => {
    loadUserToilets.mockReturnValue([{ id: 'u_1', name: '変更前', lat: 36, lng: 137, cleanliness: null }]);
    vi.stubGlobal('confirm', vi.fn(() => true));
    vi.stubGlobal('alert', vi.fn());
  });
  afterEach(() => {
    vi.clearAllMocks();
    vi.unstubAllGlobals();
  });

  function openEdit() {
    render(
      <MemoryRouter initialEntries={['/edit/u_1']}>
        <Routes>
          <Route path="/edit/:id" element={<Edit />} />
          <Route path="/detail/:id" element={null} />
        </Routes>
      </MemoryRouter>,
    );
  }

  it('名称だけを変更しても清潔度はnullのまま保存する', async () => {
    openEdit();
    fireEvent.change(await screen.findByRole('textbox', { name: '名称' }), { target: { value: '変更後' } });
    fireEvent.click(screen.getByRole('button', { name: '保存' }));
    await waitFor(() => expect(saveUserToilets).toHaveBeenCalledWith([
      expect.objectContaining({ name: '変更後', cleanliness: null }),
    ]));
  });

  it('星を選択したときは明示した評価を保存する', async () => {
    openEdit();
    fireEvent.click(await screen.findByRole('button', { name: '星4' }));
    fireEvent.click(screen.getByRole('button', { name: '保存' }));
    await waitFor(() => expect(saveUserToilets).toHaveBeenCalledWith([
      expect.objectContaining({ cleanliness: 4 }),
    ]));
  });
});
