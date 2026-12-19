import { useState } from 'react';
import { Pressable, StyleSheet, View } from 'react-native';

import type { DependentRef } from '@/domain/models/substitution';
import { AppText, BottomSheet, Button, StatusBadge } from '@/presentation/components';
import { formatCardDay } from '@/presentation/format/date-time';
import { t } from '@/presentation/i18n';
import { theme } from '@/presentation/theme';

const texts = t.detail;

export type BlockedAction = keyof typeof texts.blockedTitle;

function people(dependent: DependentRef, meId: string): string {
  if (!dependent.requesterName) return dependent.teacherName;
  const who = (id: string | null, name: string | null) =>
    id !== null && id === meId ? texts.dependentYou : name;
  return `${who(dependent.requesterId, dependent.requesterName)} → ${
    who(dependent.substituteId, dependent.substituteName) ?? texts.noSubstitute
  }`;
}

function DependentRow({
  dependent,
  meId,
  onPress,
}: {
  dependent: DependentRef;
  meId: string;
  onPress?: () => void;
}) {
  const body = (
    <View style={styles.row}>
      <AppText variant="bodyStrong">{people(dependent, meId)}</AppText>
      <AppText variant="bodySm" tone="secondary">
        {texts.dependentWhen(
          formatCardDay(dependent.date),
          `${dependent.startTime}–${dependent.endTime}`,
          dependent.className,
        )}
      </AppText>
      {dependent.status ? (
        <View style={styles.badge}>
          <StatusBadge status={dependent.status} size="md" />
        </View>
      ) : null}
    </View>
  );
  return onPress ? (
    <Pressable
      testID={`dependent-${dependent.substitutionId}`}
      accessibilityRole="button"
      onPress={onPress}
    >
      {body}
    </Pressable>
  ) : (
    body
  );
}

export function DependencySheet({
  action,
  dependents,
  meId,
  onClose,
  onOpen,
}: {
  action: BlockedAction | null;
  dependents: readonly DependentRef[];
  meId: string;
  onClose: () => void;
  onOpen: (substitutionId: string) => void;
}) {
  const [listing, setListing] = useState(action === null);
  if (listing || action === null) {
    return (
      <BottomSheet
        visible
        title={texts.dependentsTitle}
        onClose={onClose}
        closeLabel={t.actions.close}
        footer={
          <Button
            variant="secondary"
            label={texts.back}
            onPress={action === null ? onClose : () => setListing(false)}
          />
        }
      >
        <AppText variant="bodySm" tone="secondary">
          {texts.dependentsText}
        </AppText>
        {dependents.map((dependent) => (
          <DependentRow
            key={dependent.substitutionId}
            dependent={dependent}
            meId={meId}
            onPress={() => onOpen(dependent.substitutionId)}
          />
        ))}
      </BottomSheet>
    );
  }
  const one = dependents.length === 1;
  return (
    <BottomSheet
      visible
      title={texts.blockedTitle[action]}
      onClose={onClose}
      closeLabel={t.actions.close}
      footer={
        <View style={styles.actions}>
          <View style={styles.flex}>
            <Button
              testID="dependency-see"
              variant="secondary"
              label={one ? texts.seeSubstitution : texts.seeSubstitutions}
              onPress={() => (one ? onOpen(dependents[0]!.substitutionId) : setListing(true))}
            />
          </View>
          <View style={styles.flex}>
            <Button label={texts.understood} onPress={onClose} />
          </View>
        </View>
      }
    >
      <AppText variant="bodySm" tone="secondary">
        {one ? texts.blockedOne : texts.blockedMany}
      </AppText>
      {dependents.slice(0, 3).map((dependent) => (
        <DependentRow key={dependent.substitutionId} dependent={dependent} meId={meId} />
      ))}
      {dependents.length > 3 ? (
        <AppText variant="bodySm" tone="secondary">
          {texts.andMore(dependents.length - 3)}
        </AppText>
      ) : null}
    </BottomSheet>
  );
}

const styles = StyleSheet.create({
  row: {
    gap: 2,
    padding: theme.space[4],
    borderRadius: theme.radius.lg,
    borderWidth: 1,
    borderColor: theme.color.border.subtle,
    backgroundColor: theme.color.bg.surface,
  },
  badge: { flexDirection: 'row', marginTop: theme.space[1] },
  actions: { flexDirection: 'row', gap: theme.space[3] },
  flex: { flex: 1 },
});
