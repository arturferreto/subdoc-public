import type { LucideIcon } from 'lucide-react-native';
import Check from 'lucide-react-native/icons/check';
import CircleAlert from 'lucide-react-native/icons/circle-alert';
import CircleCheck from 'lucide-react-native/icons/circle-check';
import Lock from 'lucide-react-native/icons/lock';
import TriangleAlert from 'lucide-react-native/icons/triangle-alert';
import type { ReactNode } from 'react';
import { Pressable, StyleSheet, View } from 'react-native';

import type { TimeSlotSnapshot } from '@/domain/models/substitution';
import { AppText, BottomSheet, Button } from '@/presentation/components';
import { t } from '@/presentation/i18n';
import { theme } from '@/presentation/theme';

import type { SaveProblem } from './substitution-form';

const texts = t.newSubstitution;

export function Stepper({ step }: { step: number }) {
  return (
    <View style={styles.stepper}>
      <View style={styles.bars} importantForAccessibility="no-hide-descendants">
        {[1, 2, 3, 4].map((bar) => (
          <View key={bar} style={[styles.bar, bar <= step && styles.barDone]} />
        ))}
      </View>
      <AppText variant="labelSm" tone="secondary">
        {texts.stepOf(step)}
      </AppText>
    </View>
  );
}

export interface ChoiceCardProps {
  icon: LucideIcon;
  title: string;
  text: string;
  note?: string;
  selected: boolean;
  onPress: () => void;
  disabled?: boolean;
  testID?: string;
}

export function ChoiceCard({
  icon: Icon,
  title,
  text,
  note,
  selected,
  onPress,
  disabled = false,
  testID,
}: ChoiceCardProps) {
  return (
    <Pressable
      testID={testID}
      accessibilityRole="radio"
      accessibilityLabel={[title, text, note].filter(Boolean).join('. ')}
      accessibilityState={{ checked: selected, disabled }}
      disabled={disabled}
      onPress={onPress}
      style={[styles.card, selected && styles.cardSelected, disabled && styles.cardDisabled]}
    >
      <View style={[styles.cardIcon, selected && styles.cardIconSelected]}>
        <Icon
          size={theme.size.icon.lg}
          color={disabled ? theme.color.text.disabled : theme.color.action.primary}
        />
      </View>
      <View style={styles.cardTexts}>
        <AppText variant="bodyStrong" tone={disabled ? 'tertiary' : 'primary'}>
          {title}
        </AppText>
        <AppText variant="bodySm" tone={disabled ? 'tertiary' : 'secondary'}>
          {text}
        </AppText>
        {note ? (
          <AppText variant="bodySm" tone="tertiary">
            {note}
          </AppText>
        ) : null}
      </View>
      {selected ? (
        <CircleCheck size={22} color={theme.color.action.primary} />
      ) : (
        <View style={[styles.radio, disabled && styles.radioDisabled]} />
      )}
    </Pressable>
  );
}

export function LessonOption({
  title,
  detail,
  selected,
  onPress,
  testID,
}: {
  title: string;
  detail: string;
  selected: boolean;
  onPress: () => void;
  testID?: string;
}) {
  return (
    <Pressable
      testID={testID}
      accessibilityRole="radio"
      accessibilityLabel={`${title}. ${detail}`}
      accessibilityState={{ checked: selected }}
      onPress={onPress}
      style={[styles.option, selected && styles.optionSelected]}
    >
      {selected ? (
        <CircleCheck size={22} color={theme.color.action.primary} />
      ) : (
        <View style={styles.radio} />
      )}
      <View style={styles.optionTexts}>
        <AppText variant="bodyStrong">{title}</AppText>
        <AppText variant="bodySm" tone="secondary">
          {detail}
        </AppText>
      </View>
    </Pressable>
  );
}

export function SlotChips({
  slots,
  selected,
  onToggle,
  conflictIds = [],
  disabled = false,
}: {
  slots: readonly TimeSlotSnapshot[];
  selected: readonly string[];
  onToggle: (id: string) => void;
  conflictIds?: readonly string[];
  disabled?: boolean;
}) {
  return (
    <View style={styles.chips}>
      {slots.map((slot) => {
        const checked = selected.includes(slot.id);
        const conflict = conflictIds.includes(slot.id);
        const label = texts.slotChip(slot.name, slot.startTime, slot.endTime);
        return (
          <Pressable
            key={slot.id}
            testID={`slot-${slot.id}`}
            accessibilityRole="checkbox"
            accessibilityLabel={conflict ? texts.conflictSlot(label) : label}
            accessibilityState={{ checked, disabled }}
            disabled={disabled}
            onPress={() => onToggle(slot.id)}
            style={[
              styles.chip,
              disabled
                ? styles.chipDisabled
                : [checked && styles.chipChecked, conflict && styles.chipConflict],
            ]}
          >
            {disabled ? null : conflict ? (
              <TriangleAlert size={18} color={theme.color.feedback.error.fg} />
            ) : checked ? (
              <Check size={18} color={theme.color.action.primary} />
            ) : null}
            <AppText
              variant="labelMd"
              style={
                disabled
                  ? styles.chipDisabledText
                  : conflict
                    ? styles.chipConflictText
                    : checked
                      ? styles.chipCheckedText
                      : undefined
              }
            >
              {label}
            </AppText>
          </Pressable>
        );
      })}
    </View>
  );
}

export function DetailRow({
  label,
  value,
  suffix = null,
}: {
  label: string;
  value: string;
  suffix?: string | null;
}) {
  return (
    <View style={styles.row}>
      <AppText variant="labelSm" tone="secondary">
        {label}
      </AppText>
      <AppText variant="bodyMd">
        {value}
        {suffix ? (
          <AppText variant="bodyMd" tone="secondary">
            {suffix}
          </AppText>
        ) : null}
      </AppText>
    </View>
  );
}

export function ReviewCard({
  title,
  onChange,
  locked = false,
  rows,
  testID,
  children,
}: {
  title: string;
  onChange?: () => void;
  locked?: boolean;
  rows: readonly { label: string; value: string }[];
  testID?: string;
  children?: ReactNode;
}) {
  return (
    <View style={styles.review}>
      <View style={styles.reviewHeader}>
        <AppText variant="overline" tone="secondary" accessibilityRole="header">
          {title}
        </AppText>
        {locked ? (
          <Lock size={theme.size.icon.md} color={theme.color.text.secondary} />
        ) : onChange ? (
          <Pressable
            testID={testID}
            accessibilityRole="button"
            accessibilityLabel={`${texts.change}: ${title}`}
            onPress={onChange}
            hitSlop={12}
          >
            <AppText variant="labelMd" tone="link" style={styles.link}>
              {texts.change}
            </AppText>
          </Pressable>
        ) : null}
      </View>
      {rows.map((row) => (
        <DetailRow key={row.label} label={row.label} value={row.value} />
      ))}
      {children}
    </View>
  );
}

export function ProblemSheet({
  problem,
  onAction,
  onOpen,
  onClose,
}: {
  problem: SaveProblem;
  onAction: () => void;
  onOpen: (id: string) => void;
  onClose: () => void;
}) {
  const { openId } = problem;
  return (
    <BottomSheet
      visible
      title={texts.problemTitle}
      onClose={onClose}
      closeLabel={texts.close}
      footer={
        <View style={styles.actions}>
          <Button testID="problem-action" label={problem.action} onPress={onAction} />
          {openId ? (
            <Button
              testID="problem-open"
              variant="secondary"
              label={texts.openExisting}
              onPress={() => onOpen(openId)}
            />
          ) : null}
        </View>
      }
    >
      <View style={styles.problem} accessibilityRole="alert">
        <CircleAlert size={theme.size.icon.md} color={theme.color.feedback.error.fg} />
        <View style={styles.problemTexts}>
          {problem.lines.map((line) => (
            <AppText key={line} variant="bodyStrong" style={styles.problemText}>
              {line}
            </AppText>
          ))}
          <AppText variant="bodySm" style={styles.problemText}>
            {problem.hint}
          </AppText>
        </View>
      </View>
    </BottomSheet>
  );
}

const styles = StyleSheet.create({
  stepper: { gap: 6 },
  bars: { flexDirection: 'row', gap: theme.space[1] },
  bar: { flex: 1, height: 4, borderRadius: 2, backgroundColor: theme.color.border.subtle },
  barDone: { backgroundColor: theme.color.action.primary },
  card: {
    flexDirection: 'row',
    alignItems: 'flex-start',
    gap: theme.space[3],
    padding: theme.space[4],
    borderRadius: theme.radius.lg,
    borderWidth: 1,
    borderColor: theme.color.border.input,
    backgroundColor: theme.color.bg.surface,
  },
  cardSelected: {
    borderWidth: 2,
    borderColor: theme.color.action.primary,
    backgroundColor: theme.color.action.primarySubtle,
  },
  cardDisabled: { borderColor: theme.color.border.subtle },
  cardIcon: {
    width: theme.size.touch.min,
    height: theme.size.touch.min,
    borderRadius: theme.radius.pill,
    alignItems: 'center',
    justifyContent: 'center',
    backgroundColor: theme.color.action.primarySubtle,
  },
  cardIconSelected: { backgroundColor: theme.color.bg.surface },
  cardTexts: { flex: 1, gap: theme.space[1] },
  option: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: theme.space[3],
    paddingVertical: theme.space[3],
    paddingHorizontal: theme.space[4],
    borderRadius: theme.radius.md,
    borderWidth: 1,
    borderColor: theme.color.border.input,
    backgroundColor: theme.color.bg.surface,
  },
  optionSelected: {
    borderWidth: 2,
    borderColor: theme.color.action.primary,
    backgroundColor: theme.color.action.primarySubtle,
  },
  optionTexts: { flex: 1, gap: 2 },
  radio: {
    width: 22,
    height: 22,
    borderRadius: theme.radius.pill,
    borderWidth: 2,
    borderColor: theme.color.border.input,
  },
  radioDisabled: { borderColor: theme.color.border.subtle },
  chips: { flexDirection: 'row', flexWrap: 'wrap', gap: theme.space[2] },
  chip: {
    minHeight: theme.size.touch.comfortable,
    flexDirection: 'row',
    alignItems: 'center',
    gap: theme.space[2],
    paddingHorizontal: 14,
    borderRadius: theme.radius.sm,
    borderWidth: 1,
    borderColor: theme.color.border.input,
    backgroundColor: theme.color.bg.surface,
  },
  chipChecked: {
    borderWidth: 2,
    borderColor: theme.color.action.primary,
    backgroundColor: theme.color.action.primarySubtle,
  },
  chipCheckedText: { color: theme.color.action.primary },
  chipConflict: {
    borderWidth: 2,
    borderColor: theme.color.feedback.error.fg,
    backgroundColor: theme.color.feedback.error.bg,
  },
  chipConflictText: { color: theme.color.feedback.error.fg },
  chipDisabled: {
    backgroundColor: theme.color.bg.surfacePressed,
    borderColor: theme.color.border.subtle,
  },
  chipDisabledText: { color: theme.color.text.secondary },
  row: { gap: 2 },
  review: {
    gap: theme.space[2],
    padding: theme.space[4],
    borderRadius: theme.radius.lg,
    borderWidth: 1,
    borderColor: theme.color.border.subtle,
    backgroundColor: theme.color.bg.surface,
  },
  reviewHeader: { flexDirection: 'row', justifyContent: 'space-between', alignItems: 'center' },
  link: { textDecorationLine: 'underline' },
  problem: {
    flexDirection: 'row',
    gap: theme.space[2],
    padding: theme.space[4],
    borderRadius: theme.radius.md,
    backgroundColor: theme.color.feedback.error.bg,
  },
  problemTexts: { flex: 1, gap: theme.space[2] },
  actions: { gap: theme.space[2] },
  problemText: { color: theme.color.feedback.error.fg },
});
