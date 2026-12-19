import { useCallback, useEffect, useState } from 'react';
import { AccessibilityInfo } from 'react-native';

import { newIdempotencyKey } from '@/data/api/concurrency';
import { ApiError } from '@/data/api/errors';
import {
  IMPORT_ORDER,
  MAX_IMPORT_BYTES,
  type ImportJob,
  type ImportType,
  type PickedFile,
} from '@/domain/models/import';
import { t } from '@/presentation/i18n';
import { useRepositories } from '@/presentation/session/RepositoriesContext';
import { useSessionService } from '@/presentation/session/SessionContext';
import { clearPickedFiles, discardPickedFile, pickCsvFile } from '@/services/pick-file';

const texts = t.imports;
const RATE_FALLBACK_MS = 10_000;
const STALE_CONFIRM_MS = 5 * 60_000;
const POLL_MS = 2_000;
const BUSY_POLL_MS = 5_000;

export interface FileProblem {
  text: string;
  blocking: boolean;
}

export interface RateWait {
  until: number;
  seconds: number | null;
}

export type Stage =
  | { kind: 'types' }
  | { kind: 'file'; type: ImportType; file: PickedFile | null; problem: FileProblem | null }
  | { kind: 'validating'; type: ImportType; file: PickedFile }
  | { kind: 'preview'; job: ImportJob }
  | { kind: 'errors'; job: ImportJob; changedSince: boolean }
  | { kind: 'confirming'; job: ImportJob }
  | { kind: 'writing'; job: ImportJob }
  | { kind: 'done'; job: ImportJob }
  | {
      kind: 'stopped';
      job: ImportJob;
      why: 'nothing' | 'partial' | 'unknown' | 'busy';
      stale: boolean;
    };

const isStale = (job: ImportJob) => Date.now() - job.updatedAt.getTime() > STALE_CONFIRM_MS;

export function rateText(rate: RateWait): string {
  return rate.seconds === null ? texts.rateLimitedSoon : texts.rateLimited(rate.seconds);
}

export function nextType(type: ImportType): ImportType | null {
  return IMPORT_ORDER[IMPORT_ORDER.indexOf(type) + 1] ?? null;
}

export function useImportWizard(initial: ImportType | null = null) {
  const { imports } = useRepositories();
  const session = useSessionService();
  const [stage, setStage] = useState<Stage>(() =>
    initial ? { kind: 'file', type: initial, file: null, problem: null } : { kind: 'types' },
  );
  const [rate, setRate] = useState<RateWait | null>(null);

  useEffect(() => () => clearPickedFiles(), []);

  const waitRate = useCallback((error: ApiError) => {
    const seconds = error.retryAfterSeconds;
    const wait: RateWait =
      seconds === null
        ? { until: Date.now() + RATE_FALLBACK_MS, seconds: null }
        : { until: Date.now() + seconds * 1000, seconds };
    setRate(wait);
    AccessibilityInfo.announceForAccessibility(rateText(wait));
  }, []);

  const rateUntil = rate?.until ?? null;
  useEffect(() => {
    if (rateUntil === null) return undefined;
    const timer = setInterval(() => {
      const left = Math.ceil((rateUntil - Date.now()) / 1000);
      setRate((current) => {
        if (current?.until !== rateUntil) return current;
        if (left <= 0) return null;
        return current.seconds === null ? current : { ...current, seconds: left };
      });
    }, 1000);
    return () => clearInterval(timer);
  }, [rateUntil]);

  const chooseType = useCallback(
    (type: ImportType) => setStage({ kind: 'file', type, file: null, problem: null }),
    [],
  );

  const pickFile = useCallback(async (type: ImportType, previous: PickedFile | null) => {
    const file = await pickCsvFile();
    if (!file) return;
    if (previous) discardPickedFile(previous);
    const tooBig = file.size !== null && file.size > MAX_IMPORT_BYTES;
    setStage({
      kind: 'file',
      type,
      file,
      problem: tooBig ? { text: texts.tooBig, blocking: true } : null,
    });
  }, []);

  const send = useCallback(
    async (type: ImportType, file: PickedFile) => {
      setStage({ kind: 'validating', type, file });
      try {
        const job = await imports.start(type, file);
        discardPickedFile(file);
        setStage({ kind: 'preview', job });
      } catch (error) {
        if (session.handleApiError(error)) return;
        let problem: FileProblem | null = { text: texts.uploadError, blocking: false };
        if (error instanceof ApiError && error.status === 429) {
          waitRate(error);
          problem = null;
        } else if (error instanceof ApiError && error.status === 400) {
          const message = error.fieldErrors.find((item) => item.field === 'file')?.message;
          problem = { text: message ?? texts.uploadError, blocking: true };
        }
        setStage({ kind: 'file', type, file, problem });
      }
    },
    [imports, session, waitRate],
  );

  const settle = useCallback((job: ImportJob, readFailed = false) => {
    if (job.status === 'COMPLETED') {
      setStage({ kind: 'done', job });
    } else if (job.status === 'CONFIRMED') {
      setStage({ kind: 'stopped', job, why: 'busy', stale: isStale(job) });
    } else {
      const why = readFailed ? 'unknown' : job.persistedRows > 0 ? 'partial' : 'nothing';
      setStage({ kind: 'stopped', job, why, stale: false });
    }
  }, []);

  const confirm = useCallback(
    async (job: ImportJob) => {
      setStage({ kind: 'writing', job });
      try {
        setStage({ kind: 'done', job: await imports.confirm(job.id, newIdempotencyKey()) });
      } catch (error) {
        if (session.handleApiError(error)) return;
        if (error instanceof ApiError && error.status === 429) {
          waitRate(error);
          if (job.status === 'VALIDATED') setStage({ kind: 'preview', job });
          else settle(job);
          return;
        }
        if (error instanceof ApiError && error.code === 'IMPORT_HAS_ERRORS') {
          const fresh = await imports.get(job.id).catch(() => job);
          setStage({ kind: 'errors', job: fresh, changedSince: true });
          return;
        }
        try {
          settle(await imports.get(job.id));
        } catch {
          settle(job, true);
        }
      }
    },
    [imports, session, settle, waitRate],
  );

  const retry = useCallback(
    async (job: ImportJob) => {
      try {
        const fresh = await imports.get(job.id);
        if (fresh.status === 'COMPLETED' || (fresh.status === 'CONFIRMED' && !isStale(fresh))) {
          settle(fresh);
          return;
        }
        await confirm(fresh);
      } catch (error) {
        if (session.handleApiError(error)) return;
        settle(job, true);
      }
    },
    [confirm, imports, session, settle],
  );

  const writingId = stage.kind === 'writing' ? stage.job.id : null;
  useEffect(() => {
    if (!writingId) return undefined;
    let reading = false;
    const timer = setInterval(() => {
      if (reading) return;
      reading = true;
      imports
        .get(writingId)
        .then((job) =>
          setStage((current) =>
            current.kind === 'writing' && current.job.id === job.id
              ? { kind: 'writing', job }
              : current,
          ),
        )
        .catch(() => undefined)
        .finally(() => {
          reading = false;
        });
    }, POLL_MS);
    return () => clearInterval(timer);
  }, [imports, writingId]);

  const busyId = stage.kind === 'stopped' && stage.why === 'busy' ? stage.job.id : null;
  useEffect(() => {
    if (!busyId) return undefined;
    let reading = false;
    const timer = setInterval(() => {
      if (reading) return;
      reading = true;
      imports
        .get(busyId)
        .then((job) => {
          if (job.status !== 'CONFIRMED') {
            settle(job);
            return;
          }
          setStage((current) =>
            current.kind === 'stopped' && current.job.id === job.id
              ? { ...current, job, stale: isStale(job) }
              : current,
          );
        })
        .catch(() => undefined)
        .finally(() => {
          reading = false;
        });
    }, BUSY_POLL_MS);
    return () => clearInterval(timer);
  }, [busyId, imports, settle]);

  const toErrors = useCallback(
    (job: ImportJob) => setStage({ kind: 'errors', job, changedSince: false }),
    [],
  );
  const askConfirm = useCallback((job: ImportJob) => setStage({ kind: 'confirming', job }), []);
  const toPreview = useCallback((job: ImportJob) => setStage({ kind: 'preview', job }), []);
  const backToFile = useCallback(
    (type: ImportType) => setStage({ kind: 'file', type, file: null, problem: null }),
    [],
  );
  const toTypes = useCallback(() => setStage({ kind: 'types' }), []);

  return {
    stage,
    rate,
    chooseType,
    pickFile,
    send,
    toErrors,
    askConfirm,
    toPreview,
    confirm,
    retry,
    backToFile,
    toTypes,
  };
}
