import { useState } from 'react';
import { Pressable, StyleSheet, View } from 'react-native';

import type { OfferingRepository } from '@/data/repositories/academic-repository';
import { ApiError } from '@/domain/errors';
import type { SchoolClass, Subject, SubjectOffering } from '@/domain/models/academic';
import {
  AppText,
  ChecklistSheet,
  Dialog,
  ListCard,
  SectionHeader,
  SwitchRow,
} from '@/presentation/components';
import { byText } from '@/presentation/format/text-search';
import { t } from '@/presentation/i18n';
import { theme } from '@/presentation/theme';

import { ImpactLine } from './ImpactLine';
import { ReviewFlaggedDialog } from './ReviewFlaggedDialog';
import { useActiveToggle } from './useActiveToggle';

export interface OfferingsSectionProps {
  schoolClass: SchoolClass;
  offerings: readonly SubjectOffering[];
  subjects: readonly Subject[];
  repository: OfferingRepository;
  offline: boolean;
  onToast: (text: string, kind?: 'success' | 'error') => void;
  onSessionError?: (error: unknown) => boolean;
  onViewFlagged: () => void;
}

export function offerableSubjects(
  subjects: readonly Subject[],
  classOfferings: readonly SubjectOffering[],
): Subject[] {
  const offered = new Set(
    classOfferings.filter((offering) => offering.isActive).map((offering) => offering.subjectId),
  );
  return subjects
    .filter((subject) => subject.isActive && !offered.has(subject.id))
    .sort(byText((subject) => subject.name));
}

export function OfferingsSection({
  schoolClass,
  offerings,
  subjects,
  repository,
  offline,
  onToast,
  onSessionError,
  onViewFlagged,
}: OfferingsSectionProps) {
  const [adding, setAdding] = useState(false);
  const [sheetOpen, setSheetOpen] = useState(false);
  const toggle = useActiveToggle({
    repository,
    texts: {
      toastDeactivated: (offering) => t.offerings.toastDeactivated(offering.subjectName),
      toastReactivated: (offering) => t.offerings.toastReactivated(offering.subjectName),
      versionMismatch: t.offerings.versionMismatch,
      inactiveReference: t.offerings.inactiveReference,
      failed: t.offerings.toastFailed,
    },
    onToast,
    onSessionError,
  });

  const activeSubjects = new Set(subjects.filter((s) => s.isActive).map((s) => s.id));
  const classOfferings = offerings
    .filter((offering) => offering.classId === schoolClass.id)
    .sort(byText((offering) => offering.subjectName));
  const choices = offerableSubjects(subjects, classOfferings);
  const classInactive = !schoolClass.isActive;
  const writeDisabled = offline || adding || classInactive;
  const activeCount = classOfferings.filter((offering) => offering.isActive).length;

  async function add(subjectIds: string[]) {
    setSheetOpen(false);
    setAdding(true);
    let added = 0;
    let failed = 0;
    for (const subjectId of subjectIds) {
      try {
        await repository.create({ classId: schoolClass.id, subjectId });
        added += 1;
      } catch (error) {
        if (onSessionError?.(error)) {
          setAdding(false);
          return;
        }
        if (error instanceof ApiError && error.code === 'DUPLICATE_RESOURCE') {
          added += 1;
        } else {
          failed += 1;
        }
      }
    }
    setAdding(false);
    if (failed > 0) {
      onToast(t.offerings.toastAddFailed(failed), 'error');
    } else if (added > 0) {
      onToast(t.offerings.toastAdded(added));
    }
  }

  return (
    <View style={styles.section}>
      <View style={styles.header}>
        <View style={styles.headerTitle}>
          <SectionHeader title={t.offerings.sectionTitle(activeCount)} />
        </View>
        <Pressable
          testID="offerings-add"
          accessibilityRole="button"
          accessibilityState={{ disabled: writeDisabled }}
          disabled={writeDisabled}
          onPress={() => setSheetOpen(true)}
          hitSlop={12}
          style={styles.add}
        >
          <AppText variant="labelMd" tone={writeDisabled ? 'tertiary' : 'link'} style={styles.link}>
            {`+ ${t.offerings.add}`}
          </AppText>
        </Pressable>
      </View>

      {classInactive ? (
        <AppText variant="bodySm" tone="secondary">
          {t.offerings.classInactive}
        </AppText>
      ) : null}

      {classOfferings.length === 0 ? (
        <AppText variant="bodySm" tone="secondary">
          {t.offerings.emptyText}
        </AppText>
      ) : (
        <ListCard>
          {classOfferings.map((offering) => {
            const subjectActive = activeSubjects.has(offering.subjectId);
            const blocked = !offering.isActive && (!subjectActive || classInactive);
            return (
              <View key={offering.id} style={styles.row}>
                <SwitchRow
                  testID={`offering-${offering.id}`}
                  label={offering.subjectName}
                  description={
                    offering.isActive
                      ? t.offerings.active
                      : classInactive
                        ? t.offerings.inactive
                        : blocked
                          ? t.offerings.subjectInactive
                          : t.offerings.inactive
                  }
                  value={toggle.valueOf(offering)}
                  onValueChange={(value) => toggle.setActive(offering, value)}
                  disabled={offline || blocked || toggle.isPending(offering.id)}
                />
              </View>
            );
          })}
        </ListCard>
      )}

      <ChecklistSheet
        visible={sheetOpen}
        title={t.offerings.sheetTitle(schoolClass.name)}
        options={choices.map((subject) => ({ value: subject.id, label: subject.name }))}
        onClose={() => setSheetOpen(false)}
        closeLabel={t.catalog.close}
        emptyText={t.offerings.sheetEmpty}
        search={{ label: t.catalog.filterLabel, clearLabel: t.catalog.clearSearch }}
        confirmLabel={t.offerings.confirm}
        onConfirm={(ids) => void add(ids)}
      />

      {toggle.dialog?.type === 'deactivate' ? (
        <Dialog
          visible
          title={t.offerings.deactivateTitle(toggle.dialog.item.subjectName, schoolClass.name)}
          text={t.offerings.deactivateText}
          confirmLabel={t.catalog.deactivateConfirm}
          cancelLabel={t.catalog.back}
          confirmVariant="destructive"
          confirmLoading={
            toggle.isPending(toggle.dialog.item.id) ||
            (toggle.dialog.impact === null && !toggle.dialog.impactFailed)
          }
          onConfirm={toggle.confirm}
          onCancel={toggle.close}
        >
          <ImpactLine
            impact={toggle.dialog.impact}
            failed={toggle.dialog.impactFailed}
            text={t.offerings.deactivateImpact}
          />
        </Dialog>
      ) : null}

      {toggle.dialog?.type === 'flagged' ? (
        <ReviewFlaggedDialog
          title={t.offerings.flaggedTitle}
          count={toggle.dialog.count}
          onView={() => {
            toggle.close();
            onViewFlagged();
          }}
          onClose={toggle.close}
        />
      ) : null}
    </View>
  );
}

const styles = StyleSheet.create({
  section: { gap: theme.space[2] },
  header: { flexDirection: 'row', alignItems: 'center', gap: theme.space[2] },
  headerTitle: { flex: 1 },
  add: { minHeight: theme.size.touch.min, justifyContent: 'center' },
  link: { textDecorationLine: 'underline' },
  row: { paddingHorizontal: theme.space[4], paddingVertical: theme.space[1] },
});
