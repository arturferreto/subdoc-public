import { useState } from 'react';
import { ScrollView, StyleSheet } from 'react-native';

import { ApiError } from '@/domain/errors';
import type { Me } from '@/domain/models/me';
import type { Candidate, Substitution } from '@/domain/models/substitution';
import { AppText, Banner, BottomSheet, Button, Dialog, useToast } from '@/presentation/components';
import { formatShortDay } from '@/presentation/format/date-time';
import { t } from '@/presentation/i18n';
import { CandidatePicker } from '@/presentation/screens/substitution-form/candidates';
import {
  saveProblem,
  timeRanges,
} from '@/presentation/screens/substitution-form/substitution-form';
import { useCandidates } from '@/presentation/screens/substitution-form/useCandidates';
import { useRepositories } from '@/presentation/session/RepositoriesContext';
import { useSessionService } from '@/presentation/session/SessionContext';
import { theme } from '@/presentation/theme';
import { useIsOnline } from '@/services/connectivity';

import { commonMessage } from './actions';

const texts = t.detail;
const formTexts = t.newSubstitution;

export function SubstituteSheet({
  substitution: s,
  me,
  onClose,
}: {
  substitution: Substitution;
  me: Me;
  onClose: () => void;
}) {
  const { substitutions } = useRepositories();
  const session = useSessionService();
  const showToast = useToast();
  const online = useIsOnline();
  const [version, setVersion] = useState(s.version);
  const [awaitingRebase, setAwaitingRebase] = useState(false);
  const [chosen, setChosen] = useState<Candidate | null>(null);
  const [declaring, setDeclaring] = useState(false);
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState<string | null>(null);
  if (awaitingRebase && s.version !== version) {
    setAwaitingRebase(false);
    setVersion(s.version);
    setError(null);
  }
  const otherName = s.requesterId === me.id ? null : s.requesterName;
  const candidates = useCandidates({
    requesterId: otherName ? s.requesterId : null,
    offeringId: s.offeringId,
    date: s.date,
    timeSlotIds: s.timeSlots.map((slot) => slot.id).sort(),
    substitutionId: s.id,
  });
  const day = formatShortDay(s.date);

  async function save(person: Candidate) {
    setSaving(true);
    setError(null);
    try {
      await substitutions.changeSubstitute(s.id, version, person.id);
      showToast(texts.substituteSet(person.name));
      onClose();
    } catch (caught) {
      if (session.handleApiError(caught)) return;
      const code = caught instanceof ApiError ? caught.code : null;
      if (code === 'SCHEDULE_CONFLICT' || code === 'SUBSTITUTE_NOT_ELIGIBLE') {
        setError(saveProblem(caught, otherName).lines.join(' '));
        setChosen(null);
        void candidates.refetch();
      } else {
        if (caught instanceof ApiError && caught.status === 412) setAwaitingRebase(true);
        setError(commonMessage(caught));
      }
    } finally {
      setSaving(false);
    }
  }

  return (
    <>
      <BottomSheet
        visible
        title={texts.setSubstitute}
        onClose={onClose}
        closeLabel={t.actions.close}
        footer={
          <Button
            testID="substitute-confirm"
            label={chosen ? texts.pick(chosen.name) : texts.pickSubstitute}
            loading={saving}
            disabled={!chosen || !online}
            accessibilityHint={online ? undefined : t.offline.writeDisabled}
            onPress={() => setDeclaring(true)}
          />
        }
      >
        <ScrollView keyboardShouldPersistTaps="handled" contentContainerStyle={styles.content}>
          {s.version !== version && !error ? (
            <Banner kind="warning" text={t.catalog.versionMismatch} />
          ) : null}
          {error ? <Banner kind="error" text={error} /> : null}
          <AppText variant="bodySm" tone="secondary">
            {[
              texts.summaryMeta(
                day.charAt(0).toUpperCase() + day.slice(1),
                timeRanges(s.timeSlots),
                s.className,
              ),
              s.subjectName,
            ].join(' · ')}
          </AppText>
          <CandidatePicker
            candidates={candidates}
            online={online}
            selectedId={chosen?.id ?? null}
            onSelect={setChosen}
          />
        </ScrollView>
      </BottomSheet>
      <Dialog
        visible={declaring}
        title={t.editSubstitution.declarationTitle}
        intro={
          otherName ? <Banner kind="info" text={formTexts.declarationOnBehalf(otherName)} /> : null
        }
        text={formTexts.declarationText}
        confirmLabel={formTexts.declarationAccept}
        cancelLabel={formTexts.back}
        onConfirm={() => {
          setDeclaring(false);
          if (chosen) void save(chosen);
        }}
        onCancel={() => setDeclaring(false)}
      />
    </>
  );
}

const styles = StyleSheet.create({
  content: { gap: theme.space[3], paddingBottom: theme.space[1] },
});
