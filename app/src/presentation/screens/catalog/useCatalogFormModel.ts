import { useState } from 'react';

import type { CatalogRepository, SaveResult } from '@/data/repositories/academic-repository';
import { ApiError, NetworkError } from '@/domain/errors';
import type { CatalogItem } from '@/domain/models/academic';
import { messageForCode, t } from '@/presentation/i18n';

export type FormValues = Record<string, string | number | null>;

export type FieldErrors<TValues extends FormValues> = Partial<Record<keyof TValues, string>>;

export interface FieldMessage<TValues extends FormValues> {
  field: keyof TValues;
  message: string;
}

export interface CatalogFormSpec<
  TItem extends CatalogItem,
  TValues extends FormValues,
  TInput,
  TChanges,
> {
  empty: TValues;
  valuesOf(item: TItem): TValues;
  validate(values: TValues, mode: 'create' | 'edit'): FieldErrors<TValues>;
  toInput(values: TValues): TInput;
  toChanges(changed: Partial<TValues>, isActive: boolean | undefined): TChanges;
  fieldError(apiField: string, code: string): FieldMessage<TValues> | null;
  problemBanner?(error: ApiError): string | null;
  problemField?(code: string, mode: 'create' | 'edit'): FieldMessage<TValues> | null;
  nameOf(values: TValues): string;
  duplicateOf(values: TValues, items: readonly TItem[], selfId: string | null): TItem | null;
  duplicateField: keyof TValues;
  texts: {
    duplicateField: string;
    duplicate: string;
    duplicateOf: (name: string) => string;
    duplicateOfInactive: (name: string) => string;
    toastCreated: (name: string) => string;
    toastDeactivated: (name: string) => string;
    toastReactivated: (name: string) => string;
    deactivateTitle: (name: string) => string;
    deactivateText: string;
    deactivateImpact: (count: number) => string;
    flaggedTitle: string;
    toastReplaced?: string;
    toastSaved?: string;
  };
}

export interface FormBanner {
  text: string;
  action?: { label: string; onPress: () => void };
}

export type CatalogDialog =
  | { type: 'deactivate'; impact: number | null; impactFailed: boolean }
  | { type: 'flagged'; count: number; toast: string; savedId: string };

export interface CatalogFormModel<TItem extends CatalogItem, TValues extends FormValues> {
  values: TValues;
  active: boolean;
  base: TItem | null;
  errors: FieldErrors<TValues>;
  banner: FormBanner | null;
  saving: boolean;
  dialog: CatalogDialog | null;
  setField: <K extends keyof TValues>(key: K, value: TValues[K]) => void;
  setActive: (value: boolean) => void;
  submit: () => void;
  deactivate: () => void;
  reactivate: () => void;
  confirmDeactivation: () => void;
  closeDialog: () => void;
}

export interface CatalogFormModelArgs<
  TItem extends CatalogItem,
  TValues extends FormValues,
  TInput,
  TChanges,
> {
  mode: 'create' | 'edit';
  item: TItem | null;
  items: readonly TItem[];
  spec: CatalogFormSpec<TItem, TValues, TInput, TChanges>;
  repository: CatalogRepository<TItem, TInput, TChanges>;
  onDone: (toast: string | null, savedId: string | null) => void;
  onOpenExisting: (id: string) => void;
  onSessionError?: (error: unknown) => boolean;
}

function sameValue(a: FormValues[string] | undefined, b: FormValues[string] | undefined): boolean {
  return typeof a === 'string' && typeof b === 'string' ? a.trim() === b.trim() : a === b;
}

function changedFields<TValues extends FormValues>(
  base: TValues,
  values: TValues,
): Partial<TValues> {
  const changed: Partial<TValues> = {};
  for (const key of Object.keys(values) as (keyof TValues)[]) {
    if (values[key] !== base[key]) {
      changed[key] = values[key];
    }
  }
  return changed;
}

export function useCatalogFormModel<
  TItem extends CatalogItem,
  TValues extends FormValues,
  TInput,
  TChanges,
>({
  mode,
  item,
  items,
  spec,
  repository,
  onDone,
  onOpenExisting,
  onSessionError,
}: CatalogFormModelArgs<TItem, TValues, TInput, TChanges>): CatalogFormModel<TItem, TValues> {
  const [base, setBase] = useState<TItem | null>(item);
  const [values, setValues] = useState<TValues>(() => (item ? spec.valuesOf(item) : spec.empty));
  const [active, setActiveState] = useState(item?.isActive ?? true);
  const [errors, setErrors] = useState<FieldErrors<TValues>>({});
  const [banner, setBanner] = useState<FormBanner | null>(null);
  const [saving, setSaving] = useState(false);
  const [dialog, setDialog] = useState<CatalogDialog | null>(null);

  if (mode === 'edit' && item && (!base || item.version !== base.version)) {
    if (!base) {
      setValues(spec.valuesOf(item));
      setActiveState(item.isActive);
    } else {
      const before = spec.valuesOf(base);
      const after = spec.valuesOf(item);
      const keys = Object.keys(after) as (keyof TValues)[];
      const dirty = keys.some((key) => values[key] !== before[key]) || active !== base.isActive;
      const differs =
        keys.some((key) => after[key] !== before[key] && !sameValue(after[key], values[key])) ||
        (item.isActive !== base.isActive && item.isActive !== active);
      const next = { ...values };
      for (const key of keys) {
        if (values[key] === before[key]) {
          next[key] = after[key];
        }
      }
      setValues(next);
      if (active === base.isActive) {
        setActiveState(item.isActive);
      }
      if (dirty && differs) {
        setBanner({ text: t.catalog.versionMismatch });
      }
    }
    setBase(item);
  }

  function showFieldErrors(entries: readonly FieldMessage<TValues>[]) {
    setErrors((current) => {
      const next = { ...current };
      for (const entry of entries) {
        next[entry.field] = entry.message;
      }
      return next;
    });
  }

  function showDuplicate() {
    const existing = spec.duplicateOf(values, items, base?.id ?? null);
    showFieldErrors([{ field: spec.duplicateField, message: spec.texts.duplicateField }]);
    if (!existing) {
      setBanner({ text: spec.texts.duplicate });
      return;
    }
    const name = spec.nameOf(spec.valuesOf(existing));
    setBanner({
      text: existing.isActive ? spec.texts.duplicateOf(name) : spec.texts.duplicateOfInactive(name),
      action: { label: t.catalog.openExisting, onPress: () => onOpenExisting(existing.id) },
    });
  }

  function handleError(error: unknown) {
    if (onSessionError?.(error)) {
      return;
    }
    if (error instanceof NetworkError) {
      setBanner({ text: t.catalog.networkError });
      return;
    }
    if (!(error instanceof ApiError)) {
      setBanner({ text: messageForCode(null) });
      return;
    }
    if (error.status === 412 || error.code === 'VERSION_MISMATCH') {
      setBanner({ text: t.catalog.versionMismatch });
      return;
    }
    if (error.code === 'DUPLICATE_RESOURCE') {
      showDuplicate();
      return;
    }
    const panel = spec.problemBanner?.(error) ?? null;
    if (panel) setBanner({ text: panel });
    const tied = error.code ? spec.problemField?.(error.code, mode) : null;
    if (tied) {
      showFieldErrors([tied]);
      return;
    }
    if (panel) return;
    const mapped = error.fieldErrors
      .map((problem) => spec.fieldError(problem.field, problem.code))
      .filter((entry) => entry !== null);
    if (mapped.length > 0) {
      showFieldErrors(mapped);
      return;
    }
    setBanner({ text: messageForCode(error.code) });
  }

  function setField<K extends keyof TValues>(key: K, value: TValues[K]) {
    setValues((current) => ({ ...current, [key]: value }));
    setErrors((current) => {
      if (!(key in current)) return current;
      const next = { ...current };
      delete next[key];
      return next;
    });
  }

  function check(): boolean {
    const problems = spec.validate(values, mode);
    setErrors(problems);
    return Object.keys(problems).length === 0;
  }

  function finish(result: SaveResult, toast: string, preview = 0) {
    const count = result.reviewFlaggedCount ?? preview;
    if (count > 0) {
      setDialog({ type: 'flagged', count, toast, savedId: result.id });
    } else {
      setDialog(null);
      onDone(toast, result.id);
    }
  }

  async function update(isActive: boolean | undefined, toast: string, impact = 0) {
    if (!base) return;
    const changed = changedFields(spec.valuesOf(base), values);
    setSaving(true);
    setBanner(null);
    try {
      const result = await repository.update(
        base.id,
        base.version,
        spec.toChanges(changed, isActive),
      );
      const replaced = result.id !== base.id && spec.texts.toastReplaced;
      finish(result, replaced || toast, impact);
    } catch (error) {
      setDialog(null);
      if (isActive !== undefined) {
        setActiveState(base.isActive);
      }
      handleError(error);
    } finally {
      setSaving(false);
    }
  }

  async function create() {
    setSaving(true);
    setBanner(null);
    try {
      const result = await repository.create(spec.toInput(values));
      finish(result, spec.texts.toastCreated(spec.nameOf(values)));
    } catch (error) {
      handleError(error);
    } finally {
      setSaving(false);
    }
  }

  async function openDeactivation() {
    if (!base) return;
    if (!repository.deactivationImpact) {
      setDialog({ type: 'deactivate', impact: 0, impactFailed: false });
      return;
    }
    setDialog({ type: 'deactivate', impact: null, impactFailed: false });
    try {
      const impact = await repository.deactivationImpact(base.id);
      setDialog((current) => (current?.type === 'deactivate' ? { ...current, impact } : current));
    } catch {
      setDialog((current) =>
        current?.type === 'deactivate' ? { ...current, impactFailed: true } : current,
      );
    }
  }

  async function submitEdit(nextActive: boolean, fromButton = false) {
    if (!base) return;
    if (!check()) {
      if (fromButton) setActiveState(base.isActive);
      return;
    }
    const name = spec.nameOf(values);
    if (nextActive !== base.isActive) {
      if (nextActive) {
        await update(true, spec.texts.toastReactivated(name));
      } else {
        await openDeactivation();
      }
      return;
    }
    if (Object.keys(changedFields(spec.valuesOf(base), values)).length === 0) {
      onDone(null, null);
      return;
    }
    await update(undefined, spec.texts.toastSaved ?? t.catalog.toastSaved);
  }

  function submit() {
    if (mode === 'create') {
      if (check()) void create();
      return;
    }
    void submitEdit(active);
  }

  return {
    values,
    active,
    base,
    errors,
    banner,
    saving,
    dialog,
    setField,
    setActive: setActiveState,
    submit,
    deactivate: () => {
      setActiveState(false);
      void submitEdit(false, true);
    },
    reactivate: () => {
      setActiveState(true);
      void submitEdit(true, true);
    },
    confirmDeactivation: () => {
      if (dialog?.type !== 'deactivate' || (dialog.impact === null && !dialog.impactFailed)) {
        return;
      }
      void update(false, spec.texts.toastDeactivated(spec.nameOf(values)), dialog.impact ?? 0);
    },
    closeDialog: () => {
      if (dialog?.type === 'flagged') {
        setDialog(null);
        onDone(dialog.toast, dialog.savedId);
        return;
      }
      if (dialog?.type === 'deactivate' && base) {
        setActiveState(base.isActive);
      }
      setDialog(null);
    },
  };
}
