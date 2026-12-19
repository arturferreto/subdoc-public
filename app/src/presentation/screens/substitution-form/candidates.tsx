import type { UseQueryResult } from '@tanstack/react-query';
import Ban from 'lucide-react-native/icons/ban';
import CircleAlert from 'lucide-react-native/icons/circle-alert';
import CircleCheck from 'lucide-react-native/icons/circle-check';
import Clock from 'lucide-react-native/icons/clock';
import { useState, type ReactNode } from 'react';
import { Pressable, StyleSheet, View } from 'react-native';

import type { Candidate } from '@/domain/models/substitution';
import { AppText, Avatar, Banner, ListRow, SearchField } from '@/presentation/components';
import { matchesQuery } from '@/presentation/format/text-search';
import { t } from '@/presentation/i18n';
import { theme } from '@/presentation/theme';

import { candidateReason } from './substitution-form';

const texts = t.newSubstitution;

export function CandidatePicker({
  candidates,
  online,
  selectedId,
  onSelect,
  help = texts.substituteHelp,
  empty,
}: {
  candidates: UseQueryResult<Candidate[]>;
  online: boolean;
  selectedId: string | null;
  onSelect: (candidate: Candidate) => void;
  help?: string;
  empty?: ReactNode;
}) {
  const [query, setQuery] = useState('');
  const shown = candidates.data?.filter((person) => matchesQuery(query, person.name)) ?? [];
  return (
    <>
      {candidates.isSuccess && candidates.data.length > 0 ? (
        <SearchField
          label={t.catalog.filterLabel}
          value={query}
          onChangeText={setQuery}
          clearLabel={t.catalog.clearSearch}
        />
      ) : null}
      <AppText variant="bodySm" tone="secondary">
        {help}
      </AppText>
      {candidates.isPending && !online ? (
        <Banner kind="offline" text={t.offline.banner} />
      ) : candidates.isPending ? (
        <AppText variant="bodySm" tone="secondary" accessibilityLiveRegion="polite">
          {t.states.loading}
        </AppText>
      ) : candidates.isError ? (
        <Banner
          kind="error"
          text={texts.candidatesError}
          action={{ label: t.states.retry, onPress: () => void candidates.refetch() }}
        />
      ) : candidates.data.length === 0 ? (
        (empty ?? (
          <AppText variant="bodySm" tone="secondary">
            {texts.candidatesEmpty}
          </AppText>
        ))
      ) : shown.length === 0 ? (
        <AppText variant="bodySm" tone="secondary">
          {t.catalog.noResultsTitle}
        </AppText>
      ) : (
        <CandidateList candidates={shown} selectedId={selectedId} onSelect={onSelect} />
      )}
    </>
  );
}

export function LaterRow({
  title = texts.later,
  text,
  selected,
  onPress,
}: {
  title?: string;
  text: string;
  selected?: boolean;
  onPress: () => void;
}) {
  if (selected === undefined) {
    return (
      <View style={styles.later}>
        <ListRow testID="substitute-later" title={title} subtitle={text} onPress={onPress} />
      </View>
    );
  }
  return (
    <Pressable
      testID="substitute-later"
      accessibilityRole="radio"
      accessibilityLabel={`${title}, ${text}`}
      accessibilityState={{ checked: selected }}
      onPress={onPress}
      style={[styles.later, styles.laterChoice, selected && styles.rowSelected]}
    >
      <View style={styles.texts}>
        <AppText variant="bodyMd">{title}</AppText>
        <AppText variant="bodySm" tone="secondary">
          {text}
        </AppText>
      </View>
      {selected ? (
        <CircleCheck size={22} color={theme.color.action.primary} />
      ) : (
        <View style={styles.radio} />
      )}
    </Pressable>
  );
}

function CandidateList({
  candidates,
  selectedId,
  onSelect,
}: {
  candidates: readonly Candidate[];
  selectedId: string | null;
  onSelect: (candidate: Candidate) => void;
}) {
  return (
    <View
      style={styles.list}
      accessibilityRole="radiogroup"
      accessibilityLabel={texts.candidatesLabel}
    >
      {candidates.map((candidate, index) => {
        const selected = candidate.id === selectedId;
        const reason = candidate.available ? null : candidateReason(candidate);
        return (
          <Pressable
            key={candidate.id}
            testID={`candidate-${candidate.id}`}
            accessibilityRole="radio"
            accessibilityLabel={[candidate.name, reason ?? candidate.email].join(', ')}
            accessibilityState={{ checked: selected, disabled: !candidate.available }}
            disabled={!candidate.available}
            onPress={() => onSelect(candidate)}
            style={[styles.row, index > 0 && styles.divider, selected && styles.rowSelected]}
          >
            <Avatar
              name={candidate.name}
              photoUrl={candidate.photoUrl}
              size={40}
              disabled={!candidate.available}
            />
            <View style={styles.texts}>
              <AppText variant="bodyStrong" tone={candidate.available ? 'primary' : 'secondary'}>
                {candidate.name}
              </AppText>
              {reason ? (
                <View style={styles.reason}>
                  <Clock size={14} color={theme.color.text.secondary} />
                  <AppText variant="bodySm" tone="secondary" style={styles.reasonText}>
                    {reason}
                  </AppText>
                </View>
              ) : (
                <AppText variant="bodySm" tone="secondary">
                  {candidate.email}
                </AppText>
              )}
            </View>
            {selected ? (
              <CircleCheck size={22} color={theme.color.action.primary} />
            ) : candidate.available ? (
              <View style={styles.radio} />
            ) : (
              <Ban size={22} color={theme.color.text.disabled} />
            )}
          </Pressable>
        );
      })}
    </View>
  );
}

export function ConflictPanel({
  lines,
  onChangeSlots,
  openId,
  onOpen,
}: {
  lines: readonly string[];
  onChangeSlots: () => void;
  openId?: string;
  onOpen: (id: string) => void;
}) {
  return (
    <View style={styles.panel} accessibilityRole="alert" testID="conflict-panel">
      <View style={styles.panelHead}>
        <CircleAlert size={theme.size.icon.md} color={theme.color.feedback.error.fg} />
        <View style={styles.panelTexts}>
          {lines.map((line, index) => (
            <AppText key={`${index}-${line}`} variant="bodyStrong" style={styles.panelText}>
              {line}
            </AppText>
          ))}
        </View>
      </View>
      <AppText variant="bodySm" style={[styles.panelText, styles.panelHint]}>
        {texts.conflictHint}
      </AppText>
      <View style={styles.links}>
        {openId ? (
          <Pressable
            testID="conflict-open"
            accessibilityRole="button"
            hitSlop={12}
            onPress={() => onOpen(openId)}
          >
            <AppText variant="labelMd" style={[styles.panelText, styles.link]}>
              {texts.conflictOpen}
            </AppText>
          </Pressable>
        ) : null}
        <Pressable
          testID="conflict-change"
          accessibilityRole="button"
          hitSlop={12}
          onPress={onChangeSlots}
        >
          <AppText variant="labelMd" style={[styles.panelText, styles.link]}>
            {texts.conflictAction}
          </AppText>
        </Pressable>
      </View>
    </View>
  );
}

const styles = StyleSheet.create({
  list: {
    borderRadius: theme.radius.lg,
    borderWidth: 1,
    borderColor: theme.color.border.subtle,
    backgroundColor: theme.color.bg.surface,
    overflow: 'hidden',
  },
  row: {
    minHeight: 72,
    flexDirection: 'row',
    alignItems: 'center',
    gap: theme.space[3],
    paddingHorizontal: theme.space[4],
    paddingVertical: theme.space[3],
  },
  divider: { borderTopWidth: 1, borderTopColor: theme.color.border.subtle },
  rowSelected: { backgroundColor: theme.color.action.primarySubtle },
  texts: { flex: 1, gap: 2 },
  reason: { flexDirection: 'row', alignItems: 'center', gap: theme.space[1] },
  reasonText: { flex: 1 },
  radio: {
    width: 22,
    height: 22,
    borderRadius: theme.radius.pill,
    borderWidth: 2,
    borderColor: theme.color.border.input,
  },
  later: {
    backgroundColor: theme.color.bg.surface,
    borderBottomWidth: 1,
    borderBottomColor: theme.color.border.subtle,
  },
  laterChoice: {
    minHeight: theme.size.touch.comfortable,
    flexDirection: 'row',
    alignItems: 'center',
    gap: theme.space[3],
    paddingHorizontal: theme.space[4],
    paddingVertical: theme.space[3],
  },
  panel: {
    gap: theme.space[2],
    padding: theme.space[4],
    borderRadius: theme.radius.md,
    backgroundColor: theme.color.feedback.error.bg,
  },
  panelHead: { flexDirection: 'row', alignItems: 'center', gap: theme.space[2] },
  panelTexts: { flex: 1, gap: theme.space[2] },
  panelHint: { marginLeft: theme.size.icon.md + theme.space[2] },
  panelText: { color: theme.color.feedback.error.fg },
  links: { flexDirection: 'row', gap: theme.space[4] },
  link: { textDecorationLine: 'underline' },
});
