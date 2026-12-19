import { useQuery } from '@tanstack/react-query';
import { useRouter } from 'expo-router';
import ArrowLeftRight from 'lucide-react-native/icons/arrow-left-right';
import CalendarRange from 'lucide-react-native/icons/calendar-range';
import CircleCheck from 'lucide-react-native/icons/circle-check';
import ClipboardList from 'lucide-react-native/icons/clipboard-list';
import EyeOff from 'lucide-react-native/icons/eye-off';
import CalendarClock from 'lucide-react-native/icons/calendar-clock';
import HandHelping from 'lucide-react-native/icons/hand-helping';
import Info from 'lucide-react-native/icons/info';
import Link2 from 'lucide-react-native/icons/link-2';
import RotateCcw from 'lucide-react-native/icons/rotate-ccw';
import { useState, type ReactNode } from 'react';
import { Pressable, ScrollView, StyleSheet, View } from 'react-native';
import { SafeAreaView } from 'react-native-safe-area-context';

import type { Me } from '@/domain/models/me';
import type { Release, Substitution, TimeSlotSnapshot } from '@/domain/models/substitution';
import { allowedActions, firstSlotStart, reopenExpired } from '@/domain/policies/substitution';
import { todayIn } from '@/domain/time/month-grid';
import {
  AppText,
  Banner,
  Button,
  ListRow,
  OfflineBanner,
  StateScreen,
  ReviewBadge,
  StatusBadge,
} from '@/presentation/components';
import {
  formatDateTime,
  formatInstantDay,
  formatLongDate,
  formatShortDay,
} from '@/presentation/format/date-time';
import { useInactive } from '@/presentation/hooks/useInactive';
import { useLeaveLessons } from '@/presentation/hooks/useLeaveLessons';
import { useNow } from '@/presentation/hooks/useNow';
import { useSubstitution } from '@/presentation/hooks/useSubstitution';
import { shiftLabel, substitutionTypeLabel, t } from '@/presentation/i18n';
import { leaveSpan } from '@/presentation/screens/leave/leave-format';
import { DetailRow } from '@/presentation/screens/substitution-form/parts';
import {
  reviewStripText,
  SWAP_ENTRY,
} from '@/presentation/screens/substitution-form/substitution-form';
import { useRepositories } from '@/presentation/session/RepositoriesContext';
import { useMe } from '@/presentation/session/SessionContext';
import { theme } from '@/presentation/theme';
import { useIsOnline } from '@/services/connectivity';

import { CancelSheet, ReopenDialog } from './actions';
import {
  AcceptDialog,
  DeclineSheet,
  LateWithdrawDialog,
  RespondSheet,
  VolunteerSheet,
  WithdrawSheet,
} from './answers';
import { DependencySheet, type BlockedAction } from './DependencySheet';
import { SubstituteSheet } from './SubstituteSheet';
import { SwapSummary } from './SwapSummary';

const texts = t.detail;

function slotLines(slots: readonly TimeSlotSnapshot[]): string {
  return slots
    .map((slot) => texts.slotLine(slot.name, shiftLabel[slot.shift], slot.startTime, slot.endTime))
    .join('\n');
}

export interface SubstitutionDetailScreenProps {
  substitutionId: string;
}

export function SubstitutionDetailScreen({ substitutionId }: SubstitutionDetailScreenProps) {
  const me = useMe();
  const { state, retry } = useSubstitution(substitutionId);
  const online = useIsOnline();

  if (state.status === 'error') {
    return (
      <StateScreen
        kind="error"
        title={t.states.errorTitle}
        code={`ERR-SUBSTITUTION-${state.code}`}
        actionLabel={t.states.retry}
        onAction={retry}
      />
    );
  }
  if (state.status === 'loading' || !me) {
    return <DetailSkeleton />;
  }
  if (!state.substitution) {
    return (
      <StateScreen kind="empty" title={texts.notFoundTitle} description={texts.notFoundText} />
    );
  }
  return <Detail substitution={state.substitution} me={me} offline={!online} />;
}

function DetailSkeleton() {
  return (
    <View style={styles.content} accessible accessibilityLabel={t.states.loading}>
      <View style={[styles.skeletonLine, styles.skeletonBadge]} />
      <View style={[styles.skeletonLine, styles.skeletonTitle]} />
      {[0, 1, 2].map((index) => (
        <View key={index} style={[styles.section, styles.skeleton]}>
          <View style={[styles.skeletonLine, styles.skeletonShort]} />
          <View style={styles.skeletonLine} />
          <View style={styles.skeletonLine} />
        </View>
      ))}
    </View>
  );
}

function releaseLine(release: Release, meId: string, day: string): string {
  if (release.actedByName) {
    return texts.declinedByAdmin(release.actedByName, release.teacherName, day, release.reason);
  }
  return release.teacherId === meId
    ? texts.releasedSelf(release.kind, day, release.reason)
    : texts.released(release.teacherName, release.kind, day, release.reason);
}

function Section({ title, children }: { title: string; children: ReactNode }) {
  return (
    <View style={styles.section}>
      <AppText variant="overline" tone="secondary" accessibilityRole="header">
        {title}
      </AppText>
      {children}
    </View>
  );
}

function Detail({
  substitution: s,
  me,
  offline,
}: {
  substitution: Substitution;
  me: Me;
  offline: boolean;
}) {
  const { substitutions } = useRepositories();
  const router = useRouter();
  const group = useLeaveLessons(s.leave?.id ?? null);
  const [dialog, setDialog] = useState<
    | 'cancel'
    | 'reopen'
    | 'substitute'
    | 'respond'
    | 'accept'
    | 'decline'
    | 'withdraw'
    | 'late'
    | 'volunteer'
    | null
  >(null);
  const [blocked, setBlocked] = useState<BlockedAction | 'list' | null>(null);
  const dependents = s.dependents;
  const locked = dependents.length > 0;
  const first = dependents[0];
  const openOther = (id: string) =>
    router.push({ pathname: '/substitutions/[id]', params: { id } });
  const blockedBy = (action: BlockedAction) => () => {
    setDialog(null);
    setBlocked(action);
  };
  const guarded = (action: BlockedAction) => (locked ? blockedBy(action) : () => setDialog(action));
  const linkIcon = (color: string) =>
    locked ? <Link2 size={theme.size.icon.md} color={color} /> : undefined;
  const isSubstitute = s.substituteId === me.id;
  const now = useNow(
    (s.status === 'CONFIRMED' && isSubstitute) || s.status === 'PENDING_SUBSTITUTE'
      ? firstSlotStart(s)
      : null,
  );
  const today = todayIn(now);
  const actions = allowedActions(me, s, today, now);
  const answering = actions.has('ACCEPT') && isSubstitute;
  const respondFor = actions.has('ACCEPT') && !isSubstitute ? s.substituteName : null;
  const forName = isSubstitute ? null : s.substituteName;
  const mayDefine = actions.has('CHANGE_SUBSTITUTE');
  const readerId = me.role === 'ADMIN' ? null : me.id;
  const lastRelease = useQuery({
    queryKey: ['last-release', s.id, s.version, readerId],
    queryFn: () => substitutions.lastRelease(s.id, readerId),
    enabled: s.status === 'PENDING_SUBSTITUTE',
    retry: false,
  });
  const release = lastRelease.isSuccess ? lastRelease.data : null;
  const canView = actions.has('VIEW_JUSTIFICATION');
  const pastReopen = reopenExpired(me, s, today);
  const automatic = s.cancellationReasonCode === 'REQUESTER_DEACTIVATED';
  const openEdit = () =>
    router.push({ pathname: '/substitutions/[id]/edit', params: { id: s.id } });
  const justification = useQuery({
    queryKey: ['justification', s.id, s.version],
    queryFn: () => substitutions.justification(s.id),
    enabled: canView,
    retry: false,
  });
  const inactive = useInactive(true);
  const off = (set: ReadonlySet<string>, id: string | null) =>
    id !== null && set.has(id) ? t.filters.inactiveSuffix : null;
  const titleSuffix = (id: string | null) =>
    off(inactive.teachers, id) ? (
      <AppText variant="titleLg" tone="secondary">
        {t.filters.inactiveSuffix}
      </AppText>
    ) : null;
  const mine = (id: string | null, name: string | null) =>
    name && id === me.id ? texts.you(name) : name;
  const declaredBy =
    s.activityDeclaredById === me.id
      ? texts.declaredByYou
      : s.activityDeclaredById === s.requesterId
        ? texts.declaredBy(s.requesterName)
        : texts.declaredOnBehalf(s.createdByName);
  const updated = s.updatedAt ? formatDateTime(s.updatedAt) : '';

  return (
    <SafeAreaView style={styles.safeArea} edges={['bottom']}>
      {offline ? <OfflineBanner /> : null}
      <ScrollView contentContainerStyle={styles.content}>
        <View style={styles.header}>
          <View style={styles.badges}>
            <StatusBadge status={s.status} />
            {s.reviewRequired ? <ReviewBadge /> : null}
          </View>
          <AppText variant="titleLg" accessibilityRole="header">
            {s.requesterName}
            {titleSuffix(s.requesterId)}
            {` → ${s.substituteName ?? texts.noSubstitute}`}
            {titleSuffix(s.substituteId)}
          </AppText>
          <View style={styles.modality}>
            {s.type === 'CLASS_SWAP' ? (
              <ArrowLeftRight size={18} color={theme.color.text.secondary} />
            ) : (
              <ClipboardList size={18} color={theme.color.text.secondary} />
            )}
            <AppText variant="bodySm" tone="secondary">
              {substitutionTypeLabel[s.type]}
            </AppText>
          </View>
        </View>

        {first ? (
          <Banner
            kind="warning"
            icon={Link2}
            text={
              dependents.length === 1
                ? texts.dependencyOne(
                    first.teacherName,
                    formatShortDay(first.date),
                    `${first.startTime}–${first.endTime}`,
                  )
                : texts.dependencyMany(dependents.length)
            }
            action={
              dependents.length === 1
                ? { label: texts.seeSubstitution, onPress: () => openOther(first.substitutionId) }
                : { label: texts.seeSubstitutions, onPress: () => setBlocked('list') }
            }
          />
        ) : null}
        {s.reviewRequired ? (
          <Banner
            kind="warning"
            icon={CalendarClock}
            text={reviewStripText(s, me.id)}
            action={
              actions.has('EDIT') && !offline ? { label: t.review.revise, onPress: openEdit } : null
            }
          />
        ) : null}
        {answering ? (
          <Banner
            kind="action"
            text={s.date < today ? texts.designatedPast : texts.designated(s.requesterName)}
          />
        ) : null}
        {s.status === 'PENDING_SUBSTITUTE' ? (
          <Banner
            kind="info"
            text={
              mayDefine && release
                ? s.type === 'CLASS_SWAP'
                  ? release.kind === 'DECLINED'
                    ? texts.swapDeclinedStrip(release.teacherName)
                    : texts.swapWithdrewStrip(release.teacherName)
                  : release.kind === 'DECLINED'
                    ? texts.declinedStrip(release.teacherName)
                    : texts.withdrewStrip(release.teacherName)
                : actions.has('VOLUNTEER')
                  ? texts.volunteerStrip
                  : texts.pendingBanner
            }
            action={
              mayDefine && !offline
                ? s.type === 'CLASS_SWAP'
                  ? {
                      label: texts.chooseSwap,
                      onPress: () =>
                        router.push({
                          pathname: '/substitutions/[id]/edit',
                          params: { id: s.id, view: SWAP_ENTRY },
                        }),
                    }
                  : { label: texts.setSubstitute, onPress: () => setDialog('substitute') }
                : null
            }
          />
        ) : null}

        {s.leave ? (
          <View style={styles.leaveBox}>
            <ListRow
              testID="detail-leave"
              icon={CalendarRange}
              title={t.leave.partOf(leaveSpan(s.leave.startDate, s.leave.endDate))}
              subtitle={
                group.state.status === 'ready' && group.state.lessons.length > 0
                  ? t.leave.partOfCount(group.state.lessons.length)
                  : t.leave.partOfAll
              }
              onPress={() => router.push({ pathname: '/leaves/[id]', params: { id: s.leave!.id } })}
            />
          </View>
        ) : null}

        <Section title={texts.lessonSection}>
          <DetailRow
            label={texts.course}
            value={s.courseName}
            suffix={off(inactive.courses, s.courseId)}
          />
          <DetailRow
            label={texts.class}
            value={s.className}
            suffix={off(inactive.classes, s.classId)}
          />
          <DetailRow
            label={texts.subject}
            value={s.subjectName}
            suffix={off(inactive.subjects, s.subjectId)}
          />
          <DetailRow label={texts.date} value={formatLongDate(s.date)} />
          <DetailRow label={texts.periods} value={slotLines(s.timeSlots)} />
        </Section>

        <Section title={texts.peopleSection}>
          <DetailRow
            label={texts.requester}
            value={mine(s.requesterId, s.requesterName) ?? ''}
            suffix={off(inactive.teachers, s.requesterId)}
          />
          <DetailRow
            label={s.classSwap ? texts.swapTeacher : texts.substitute}
            value={mine(s.substituteId, s.substituteName) ?? texts.notDefined}
            suffix={off(inactive.teachers, s.substituteId)}
          />
          {s.createdById !== s.requesterId ? (
            <DetailRow
              label={texts.registeredBy}
              value={mine(s.createdById, s.createdByName) ?? ''}
            />
          ) : null}
          {(s.status === 'CONFIRMED' || s.status === 'COMPLETED') &&
          s.confirmedByName &&
          s.confirmedById !== s.substituteId ? (
            <DetailRow
              label={texts.confirmedBy}
              value={mine(s.confirmedById, s.confirmedByName) ?? ''}
            />
          ) : null}
        </Section>

        {s.classSwap ? (
          <Section title={texts.swapSection}>
            <DetailRow
              label={texts.swapTeacher}
              value={mine(s.substituteId, s.substituteName) ?? ''}
              suffix={off(inactive.teachers, s.substituteId)}
            />
            <DetailRow
              label={texts.course}
              value={s.courseName}
              suffix={off(inactive.courses, s.courseId)}
            />
            <DetailRow
              label={texts.class}
              value={s.className}
              suffix={off(inactive.classes, s.classId)}
            />
            <DetailRow
              label={texts.subject}
              value={s.classSwap.subjectName}
              suffix={off(inactive.subjects, s.classSwap.subjectId)}
            />
            <DetailRow label={texts.date} value={formatLongDate(s.classSwap.date)} />
            <DetailRow label={texts.swapTimes} value={slotLines(s.classSwap.timeSlots)} />
            <SwapSummary substitution={s} meId={me.id} />
          </Section>
        ) : null}

        {s.type === 'ACTIVITY_APPLICATION' && s.activityDeclaredById ? (
          <Section title={texts.declarationSection}>
            <View style={styles.declared}>
              <CircleCheck size={20} color={theme.color.feedback.success.fg} />
              <AppText variant="bodyMd" style={styles.flex}>
                {declaredBy}
              </AppText>
            </View>
          </Section>
        ) : null}

        <Section title={texts.justificationSection}>
          {!canView ? (
            <RestrictedNote />
          ) : justification.isPending ? (
            <View accessibilityLabel={t.states.loading} style={styles.skeleton}>
              <View style={styles.skeletonLine} />
              <View style={[styles.skeletonLine, styles.skeletonShort]} />
            </View>
          ) : justification.isError ? (
            <Banner
              kind="error"
              text={texts.justificationError}
              action={{ label: t.states.retry, onPress: () => void justification.refetch() }}
            />
          ) : (
            <AppText variant="bodyMd">{justification.data ?? ''}</AppText>
          )}
          {actions.has('EDIT_JUSTIFICATION') && !offline ? (
            <Pressable
              testID="edit-justification"
              accessibilityRole="button"
              onPress={openEdit}
              hitSlop={12}
              style={styles.link}
            >
              <AppText variant="labelMd" tone="link" style={styles.underline}>
                {texts.editJustification}
              </AppText>
            </Pressable>
          ) : null}
        </Section>

        {release ? (
          <Section title={texts.releaseSection}>
            <AppText variant="bodyMd">
              {releaseLine(release, me.id, formatInstantDay(release.releasedAt))}
            </AppText>
            <AppText variant="caption" tone="tertiary">
              {texts.releaseNote(s.requesterId === me.id, release.kind)}
            </AppText>
          </Section>
        ) : null}

        {s.status === 'CANCELLED' && automatic ? (
          <Section title={texts.cancellationSection}>
            <DetailRow
              label={texts.cancelledAutomatically}
              value={s.cancelledAt ? formatDateTime(s.cancelledAt) : ''}
            />
            <DetailRow label={texts.reason} value={texts.requesterDeactivated} />
          </Section>
        ) : s.status === 'CANCELLED' ? (
          <Section title={texts.cancellationSection}>
            <DetailRow label={texts.reason} value={s.cancellationReason ?? ''} />
            {s.origin === 'IMPORT' ? (
              <DetailRow label={texts.cancelledBy} value={texts.importedRecord} />
            ) : s.cancelledByName ? (
              <DetailRow label={texts.cancelledBy} value={s.cancelledByName} />
            ) : null}
            {s.cancelledAt && s.origin !== 'IMPORT' ? (
              <DetailRow label={texts.cancelledAt} value={formatDateTime(s.cancelledAt)} />
            ) : null}
          </Section>
        ) : null}

        <Section title={texts.recordSection}>
          {s.createdAt ? (
            <DetailRow label={texts.createdAt} value={formatDateTime(s.createdAt)} />
          ) : null}
          <DetailRow
            label={texts.updatedAt}
            value={s.status === 'COMPLETED' ? texts.completedAuto(updated) : updated}
          />
          {s.reopenedAt && s.reopenedByName ? (
            <DetailRow
              label={texts.reopenedBy}
              value={texts.reopened(s.reopenedByName, formatDateTime(s.reopenedAt))}
            />
          ) : null}
        </Section>

        {respondFor ? (
          <Button
            testID="respond-open"
            variant="secondary"
            label={texts.respondFor(respondFor)}
            disabled={offline}
            accessibilityHint={offline ? t.offline.writeDisabled : undefined}
            onPress={() => setDialog('respond')}
          />
        ) : null}
        {answering && actions.has('EDIT') ? (
          <Button
            testID="edit-open"
            variant="secondary"
            label={texts.edit}
            icon={linkIcon(theme.color.text.primary)}
            disabled={offline}
            accessibilityHint={offline ? t.offline.writeDisabled : undefined}
            onPress={openEdit}
          />
        ) : null}
        {actions.has('WITHDRAW') ? (
          <Button
            testID="withdraw-open"
            variant="destructiveText"
            label={texts.withdraw}
            icon={linkIcon(theme.color.action.destructivePressed)}
            accessibilityLabel={locked ? texts.blockedLabel(texts.withdraw) : undefined}
            disabled={offline}
            accessibilityHint={offline ? t.offline.writeDisabled : undefined}
            onPress={guarded('withdraw')}
          />
        ) : null}
        {actions.has('CANCEL') ? (
          <Button
            testID="cancel-open"
            variant="destructiveText"
            label={texts.cancel}
            icon={linkIcon(theme.color.action.destructivePressed)}
            accessibilityLabel={locked ? texts.blockedLabel(texts.cancel) : undefined}
            disabled={offline}
            accessibilityHint={offline ? t.offline.writeDisabled : undefined}
            onPress={guarded('cancel')}
          />
        ) : null}
        {pastReopen || (s.status === 'CANCELLED' && automatic) ? (
          <View style={styles.note}>
            <Info size={20} color={theme.color.text.secondary} />
            <AppText variant="bodySm" tone="secondary" style={styles.flex}>
              {pastReopen ? texts.pastNote : texts.reopensIfActive}
            </AppText>
          </View>
        ) : null}
      </ScrollView>

      {answering ? (
        <View style={[styles.footer, styles.row]}>
          <View style={styles.flex}>
            <Button
              testID="decline-open"
              variant="secondary"
              label={texts.decline}
              icon={linkIcon(theme.color.text.primary)}
              accessibilityLabel={locked ? texts.blockedLabel(texts.decline) : undefined}
              disabled={offline}
              accessibilityHint={offline ? t.offline.writeDisabled : undefined}
              onPress={guarded('decline')}
            />
          </View>
          <View style={styles.flex}>
            <Button
              testID="accept-open"
              label={texts.accept}
              disabled={offline}
              accessibilityHint={offline ? t.offline.writeDisabled : undefined}
              onPress={() => setDialog('accept')}
            />
          </View>
        </View>
      ) : actions.has('VOLUNTEER') ? (
        <View style={styles.footer}>
          <Button
            testID="volunteer-open"
            label={texts.volunteer}
            icon={<HandHelping size={theme.size.icon.md} color={theme.color.text.onPrimary} />}
            disabled={offline}
            accessibilityHint={offline ? t.offline.writeDisabled : undefined}
            onPress={() => setDialog('volunteer')}
          />
        </View>
      ) : actions.has('EDIT') ? (
        <View style={styles.footer}>
          <Button
            testID="edit-open"
            variant="secondary"
            label={texts.edit}
            icon={linkIcon(theme.color.text.primary)}
            disabled={offline}
            accessibilityHint={offline ? t.offline.writeDisabled : undefined}
            onPress={openEdit}
          />
        </View>
      ) : null}
      {actions.has('REOPEN') ? (
        <View style={styles.footer}>
          <Button
            testID="reopen-open"
            variant="secondary"
            label={texts.reopen}
            icon={<RotateCcw size={theme.size.icon.md} color={theme.color.text.primary} />}
            disabled={offline}
            accessibilityHint={offline ? t.offline.writeDisabled : undefined}
            onPress={() => setDialog('reopen')}
          />
        </View>
      ) : null}

      {blocked ? (
        <DependencySheet
          action={blocked === 'list' ? null : blocked}
          dependents={dependents}
          meId={me.id}
          onClose={() => setBlocked(null)}
          onOpen={(id) => {
            setBlocked(null);
            openOther(id);
          }}
        />
      ) : null}
      {dialog === 'cancel' ? (
        <CancelSheet
          substitution={s}
          onClose={() => setDialog(null)}
          onBlocked={blockedBy('cancel')}
        />
      ) : null}
      {dialog === 'substitute' ? (
        <SubstituteSheet substitution={s} me={me} onClose={() => setDialog(null)} />
      ) : null}
      {dialog === 'respond' && respondFor ? (
        <RespondSheet
          name={respondFor}
          onAccept={() => setDialog('accept')}
          onDecline={guarded('decline')}
          onClose={() => setDialog(null)}
        />
      ) : null}
      {dialog === 'accept' ? (
        <AcceptDialog
          substitution={s}
          forName={forName}
          meId={me.id}
          onClose={() => setDialog(null)}
        />
      ) : null}
      {dialog === 'decline' ? (
        <DeclineSheet
          substitution={s}
          forName={forName}
          onClose={() => setDialog(null)}
          onBlocked={blockedBy('decline')}
        />
      ) : null}
      {dialog === 'withdraw' ? (
        <WithdrawSheet
          substitution={s}
          onClose={() => setDialog(null)}
          onLate={() => setDialog('late')}
          onBlocked={blockedBy('withdraw')}
        />
      ) : null}
      {dialog === 'volunteer' ? (
        <VolunteerSheet substitution={s} onClose={() => setDialog(null)} />
      ) : null}
      {dialog === 'late' ? (
        <LateWithdrawDialog substitution={s} onClose={() => setDialog(null)} />
      ) : null}
      {dialog === 'reopen' ? (
        <ReopenDialog
          substitution={s}
          requesterName={s.requesterId === me.id ? null : s.requesterName}
          onClose={() => setDialog(null)}
          onOpen={(id) => {
            setDialog(null);
            router.push({ pathname: '/substitutions/[id]', params: { id } });
          }}
        />
      ) : null}
    </SafeAreaView>
  );
}

export function RestrictedNote() {
  return (
    <View style={styles.restricted}>
      <EyeOff size={20} color={theme.color.text.secondary} />
      <AppText variant="bodySm" tone="secondary" style={styles.flex}>
        {texts.restricted}
      </AppText>
    </View>
  );
}

const styles = StyleSheet.create({
  safeArea: { flex: 1, backgroundColor: theme.color.bg.canvas },
  content: { padding: theme.space[4], paddingBottom: theme.space[6], gap: theme.space[4] },
  header: { gap: theme.space[2] },
  badges: { flexDirection: 'row', flexWrap: 'wrap', alignItems: 'center', gap: theme.space[2] },
  link: { alignSelf: 'flex-start', minHeight: theme.size.touch.min, justifyContent: 'center' },
  underline: { textDecorationLine: 'underline' },
  footer: {
    paddingVertical: theme.space[3],
    paddingHorizontal: theme.space[4],
    backgroundColor: theme.color.bg.surface,
    borderTopWidth: 1,
    borderTopColor: theme.color.border.subtle,
  },
  row: { flexDirection: 'row', gap: theme.space[3] },
  note: {
    flexDirection: 'row',
    alignItems: 'flex-start',
    gap: theme.space[2],
    padding: theme.space[3],
    borderRadius: theme.radius.md,
    backgroundColor: theme.color.bg.surfacePressed,
  },
  modality: { flexDirection: 'row', alignItems: 'center', gap: 6 },
  section: {
    gap: theme.space[3],
    padding: theme.space[4],
    borderRadius: theme.radius.lg,
    borderWidth: 1,
    borderColor: theme.color.border.subtle,
    backgroundColor: theme.color.bg.surface,
  },
  declared: { flexDirection: 'row', alignItems: 'center', gap: theme.space[2] },
  flex: { flex: 1 },
  leaveBox: {
    borderRadius: theme.radius.lg,
    borderWidth: 1,
    borderColor: theme.color.border.subtle,
    backgroundColor: theme.color.bg.surface,
    overflow: 'hidden',
  },
  restricted: {
    flexDirection: 'row',
    alignItems: 'flex-start',
    gap: theme.space[2],
    padding: theme.space[3],
    borderRadius: theme.radius.md,
    borderWidth: 1,
    borderStyle: 'dashed',
    borderColor: theme.color.border.subtle,
    backgroundColor: theme.color.bg.surfacePressed,
  },
  skeleton: { gap: theme.space[2] },
  skeletonLine: {
    height: 16,
    borderRadius: theme.radius.sm,
    backgroundColor: theme.color.bg.surfacePressed,
  },
  skeletonShort: { width: '60%' },
  skeletonBadge: { width: 180, height: 34, borderRadius: theme.radius.pill },
  skeletonTitle: { width: '80%', height: 28 },
});
