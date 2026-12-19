import { useState } from 'react';

import type { CatalogRepository } from '@/data/repositories/academic-repository';
import { ApiError } from '@/domain/errors';
import type { ActiveChanges, CatalogItem } from '@/domain/models/academic';

export type ToggleDialog<TItem> =
  | { type: 'deactivate'; item: TItem; impact: number | null; impactFailed: boolean }
  | { type: 'reactivate'; item: TItem }
  | { type: 'flagged'; count: number };

export interface ActiveToggleTexts<TItem> {
  toastDeactivated: (item: TItem) => string;
  toastReactivated: (item: TItem) => string;
  versionMismatch: string;
  inactiveReference: string;
  failed: string;
}

export interface ActiveToggleArgs<TItem extends CatalogItem, TInput> {
  repository: CatalogRepository<TItem, TInput, ActiveChanges>;
  texts: ActiveToggleTexts<TItem>;
  onToast: (text: string, kind?: 'success' | 'error') => void;
  onSessionError?: (error: unknown) => boolean;
  confirmReactivation?: boolean;
}

export interface ActiveToggle<TItem> {
  isPending: (id: string) => boolean;
  valueOf: (item: TItem) => boolean;
  dialog: ToggleDialog<TItem> | null;
  setActive: (item: TItem, isActive: boolean) => void;
  confirm: () => void;
  close: () => void;
}

export function useActiveToggle<TItem extends CatalogItem, TInput>({
  repository,
  texts,
  onToast,
  onSessionError,
  confirmReactivation = false,
}: ActiveToggleArgs<TItem, TInput>): ActiveToggle<TItem> {
  const [requested, setRequested] = useState<
    ReadonlyMap<string, { value: boolean; version: number; saving: boolean }>
  >(new Map());

  function track(item: TItem, entry: { value: boolean; saving: boolean } | null) {
    setRequested((current) => {
      const next = new Map(current);
      if (entry === null) next.delete(item.id);
      else next.set(item.id, { ...entry, version: item.version });
      return next;
    });
  }
  const [dialog, setDialog] = useState<ToggleDialog<TItem> | null>(null);

  async function save(item: TItem, isActive: boolean, impact = 0) {
    track(item, { value: isActive, saving: true });
    try {
      await repository.update(item.id, item.version, { isActive });
      track(item, { value: isActive, saving: false });
      const toast = isActive ? texts.toastReactivated(item) : texts.toastDeactivated(item);
      if (!isActive && impact > 0) {
        setDialog({ type: 'flagged', count: impact });
      } else {
        setDialog(null);
      }
      onToast(toast);
    } catch (error) {
      setDialog(null);
      track(item, null);
      if (onSessionError?.(error)) return;
      const code = error instanceof ApiError ? error.code : null;
      const status = error instanceof ApiError ? error.status : null;
      onToast(
        status === 412 || code === 'VERSION_MISMATCH'
          ? texts.versionMismatch
          : code === 'INACTIVE_REFERENCE'
            ? texts.inactiveReference
            : texts.failed,
        'error',
      );
    }
  }

  async function askDeactivation(item: TItem) {
    if (!repository.deactivationImpact) {
      setDialog({ type: 'deactivate', item, impact: 0, impactFailed: false });
      return;
    }
    setDialog({ type: 'deactivate', item, impact: null, impactFailed: false });
    try {
      const impact = await repository.deactivationImpact(item.id);
      setDialog((current) => (current?.type === 'deactivate' ? { ...current, impact } : current));
    } catch {
      setDialog((current) =>
        current?.type === 'deactivate' ? { ...current, impactFailed: true } : current,
      );
    }
  }

  return {
    isPending: (id) => requested.get(id)?.saving ?? false,
    valueOf: (item) => {
      const entry = requested.get(item.id);
      return entry && entry.version === item.version ? entry.value : item.isActive;
    },
    dialog,
    setActive: (item, isActive) => {
      if (isActive && confirmReactivation) {
        setDialog({ type: 'reactivate', item });
      } else if (isActive) {
        void save(item, true);
      } else {
        void askDeactivation(item);
      }
    },
    confirm: () => {
      if (dialog?.type === 'reactivate') {
        void save(dialog.item, true);
        return;
      }
      if (dialog?.type !== 'deactivate' || (dialog.impact === null && !dialog.impactFailed)) {
        return;
      }
      void save(dialog.item, false, dialog.impact ?? 0);
    },
    close: () => setDialog(null),
  };
}
