import { useState } from 'react';

import type { UserChanges, UserRepository } from '@/data/repositories/user-repository';
import type { Role } from '@/domain/enums';
import { ApiError, NetworkError } from '@/domain/errors';
import type { DeactivationImpact, ManagedUser } from '@/domain/models/user';
import { isSubdomainEmail } from '@/domain/validation/email-domain';
import {
  isLastActiveAdmin,
  validateUserEmail,
  validateUserName,
  type UserEmailError,
} from '@/domain/validation/user-form';
import { messageForCode, t } from '@/presentation/i18n';

export interface FormValues {
  name: string;
  email: string;
  role: Role;
  isActive: boolean;
}

export type FormDialog =
  | { type: 'role'; role: Role; changes: UserChanges }
  | {
      type: 'deactivate';
      changes: UserChanges;
      impact: DeactivationImpact | null;
      impactFailed: boolean;
    }
  | { type: 'reset' };

export interface UserFormModelArgs {
  mode: 'create' | 'edit';
  user: ManagedUser | null;
  users: readonly ManagedUser[];
  selfId: string | null;
  allowedEmailDomain: string | null;
  repository: UserRepository;
  onDone: (toast: string | null) => void;
  onToast: (text: string, kind?: 'success' | 'error') => void;
  onOpenUser: (id: string) => void;
  onSessionError?: (error: unknown) => boolean;
}

const emptyValues: FormValues = { name: '', email: '', role: 'TEACHER', isActive: true };

function valuesOf(user: ManagedUser | null): FormValues {
  return user
    ? { name: user.name, email: user.email, role: user.role, isActive: user.isActive }
    : emptyValues;
}

function changesBetween(base: ManagedUser, values: FormValues): UserChanges {
  const changes: UserChanges = {};
  if (values.name.trim() !== base.name) changes.name = values.name.trim();
  if (values.role !== base.role) changes.role = values.role;
  if (values.isActive !== base.isActive) changes.isActive = values.isActive;
  return changes;
}

const nameCodes: Record<string, 'required' | 'too-long'> = {
  REQUIRED: 'required',
  MAX_LENGTH: 'too-long',
};

export function useUserFormModel({
  mode,
  user,
  users,
  selfId,
  allowedEmailDomain,
  repository,
  onDone,
  onToast,
  onOpenUser,
  onSessionError,
}: UserFormModelArgs) {
  const [base, setBase] = useState<ManagedUser | null>(user);
  const [values, setValues] = useState<FormValues>(() => valuesOf(user));
  const [nameError, setNameError] = useState<string | null>(null);
  const [emailError, setEmailError] = useState<string | null>(null);
  const [duplicateOf, setDuplicateOf] = useState<string | null>(null);
  const [banner, setBanner] = useState<string | null>(null);
  const [saving, setSaving] = useState(false);
  const [dialog, setDialog] = useState<FormDialog | null>(null);

  if (mode === 'edit' && user && (!base || user.version !== base.version)) {
    if (!base) {
      setValues(valuesOf(user));
    } else {
      setValues((current) => ({
        name: current.name === base.name ? user.name : current.name,
        email: user.email,
        role: current.role === base.role ? user.role : current.role,
        isActive: current.isActive === base.isActive ? user.isActive : current.isActive,
      }));
    }
    setBase(user);
  }

  const lastAdmin = mode === 'edit' && base !== null && isLastActiveAdmin(base, users);
  const canReset =
    mode === 'edit' && base !== null && base.isActive && base.linked && base.id !== selfId;

  function emailMessage(error: UserEmailError): string {
    if (error === 'other-domain' && allowedEmailDomain) {
      return t.users.errors.emailOtherDomain(allowedEmailDomain);
    }
    return t.users.errors.email[error];
  }

  function handleError(error: unknown) {
    if (onSessionError?.(error)) {
      return;
    }
    if (error instanceof NetworkError) {
      setBanner(t.users.networkError);
      return;
    }
    if (!(error instanceof ApiError)) {
      setBanner(messageForCode(null));
      return;
    }
    if (error.status === 412 || error.code === 'VERSION_MISMATCH') {
      setBanner(t.users.versionMismatch);
      return;
    }
    if (error.code === 'EMAIL_ALREADY_AUTHORIZED') {
      const normalized = values.email.trim().toLowerCase();
      setEmailError(t.users.duplicate);
      setDuplicateOf(users.find((other) => other.email === normalized)?.id ?? null);
      return;
    }
    if (error.code === 'VALIDATION_ERROR' && error.fieldErrors.length > 0) {
      let mapped = false;
      for (const problem of error.fieldErrors) {
        if (problem.field === 'name' && nameCodes[problem.code]) {
          setNameError(t.users.errors.name[nameCodes[problem.code]!]);
          mapped = true;
        } else if (problem.field === 'email') {
          const code: UserEmailError =
            problem.code === 'REQUIRED'
              ? 'required'
              : problem.code === 'MAX_LENGTH'
                ? 'too-long'
                : problem.code === 'INVALID_EMAIL_DOMAIN'
                  ? allowedEmailDomain && isSubdomainEmail(values.email, allowedEmailDomain)
                    ? 'student'
                    : 'other-domain'
                  : 'invalid';
          setEmailError(emailMessage(code));
          mapped = true;
        }
      }
      if (mapped) {
        return;
      }
    }
    setBanner(messageForCode(error.code));
  }

  function setField<K extends keyof FormValues>(key: K, value: FormValues[K]) {
    setValues((current) => ({ ...current, [key]: value }));
    if (key === 'name') setNameError(null);
    if (key === 'email') {
      setEmailError(null);
      setDuplicateOf(null);
    }
  }

  async function save(changes: UserChanges) {
    if (!base) return;
    setSaving(true);
    setBanner(null);
    try {
      await repository.update(base.id, base.version, changes);
      const impact = dialog?.type === 'deactivate' ? dialog.impact : null;
      setDialog(null);
      const name = changes.name ?? base.name;
      onDone(
        changes.isActive === false
          ? t.users.toastDeactivated(
              name,
              impact
                ? impact.requesterOpenCount +
                    impact.substituteOpenCount +
                    impact.dependentsFlaggedCount
                : 0,
            )
          : changes.isActive === true
            ? t.users.toastReactivated(name)
            : t.users.toastSaved,
      );
    } catch (error) {
      setDialog(null);
      handleError(error);
    } finally {
      setSaving(false);
    }
  }

  async function openDeactivation(changes: UserChanges) {
    if (!base) return;
    setDialog({ type: 'deactivate', changes, impact: null, impactFailed: false });
    try {
      const impact = await repository.deactivationImpact(base.id);
      setDialog((current) => (current?.type === 'deactivate' ? { ...current, impact } : current));
    } catch {
      setDialog((current) =>
        current?.type === 'deactivate' ? { ...current, impactFailed: true } : current,
      );
    }
  }

  async function submitEdit(overrides: Partial<FormValues> = {}) {
    if (!base) return;
    const target = { ...values, ...overrides };
    if (overrides.isActive !== undefined) {
      setValues(target);
    }
    const nameProblem = validateUserName(target.name);
    if (nameProblem) {
      setNameError(t.users.errors.name[nameProblem]);
      return;
    }
    const changes = changesBetween(base, target);
    if (Object.keys(changes).length === 0) {
      onDone(null);
      return;
    }
    if (changes.isActive === false) {
      await openDeactivation(changes);
    } else if (changes.role) {
      setDialog({ type: 'role', role: changes.role, changes });
    } else {
      await save(changes);
    }
  }

  async function submitCreate() {
    const nameProblem = validateUserName(values.name);
    const emailProblem = validateUserEmail(values.email, allowedEmailDomain);
    setNameError(nameProblem ? t.users.errors.name[nameProblem] : null);
    setEmailError(emailProblem ? emailMessage(emailProblem) : null);
    if (nameProblem || emailProblem) {
      return;
    }
    setSaving(true);
    setBanner(null);
    try {
      await repository.create(values);
      onDone(t.users.toastCreated(values.name.trim()));
    } catch (error) {
      handleError(error);
    } finally {
      setSaving(false);
    }
  }

  async function confirmDialog() {
    if (!dialog) return;
    if (dialog.type === 'reset') {
      if (!base) return;
      setSaving(true);
      try {
        await repository.resetAccess(base.id, base.version);
        setDialog(null);
        onToast(t.users.toastReset);
      } catch (error) {
        setDialog(null);
        if (
          error instanceof ApiError &&
          (error.status === 412 || error.code === 'VERSION_MISMATCH')
        ) {
          setBanner(t.users.versionMismatch);
        } else if (!onSessionError?.(error)) {
          onToast(t.users.toastResetFailed, 'error');
        }
      } finally {
        setSaving(false);
      }
      return;
    }
    await save(dialog.changes);
  }

  return {
    values,
    base,
    setName: (value: string) => setField('name', value),
    setEmail: (value: string) => setField('email', value),
    setRole: (value: Role) => setField('role', value),
    setActive: (value: boolean) => setField('isActive', value),
    nameError,
    emailError,
    emailAction: duplicateOf
      ? { label: t.users.openExisting, onPress: () => onOpenUser(duplicateOf) }
      : null,
    banner,
    saving,
    dialog,
    lastAdmin,
    canReset,
    submit: () => void (mode === 'create' ? submitCreate() : submitEdit()),
    deactivate: () => void submitEdit({ isActive: false }),
    reactivate: () => void submitEdit({ isActive: true }),
    requestReset: () => setDialog({ type: 'reset' }),
    confirmDialog: () => void confirmDialog(),
    cancelDialog: () => {
      if (dialog?.type === 'deactivate' && base) {
        setValues((current) => ({ ...current, isActive: base.isActive }));
      }
      setDialog(null);
    },
  };
}

export type UserFormModel = ReturnType<typeof useUserFormModel>;
