import ClipboardList from 'lucide-react-native/icons/clipboard-list';
import { ScrollView, StyleSheet, View } from 'react-native';

import { AppText, BottomSheet, Button } from '@/presentation/components';
import { t } from '@/presentation/i18n';
import { theme } from '@/presentation/theme';

import type { LeaveOutcome } from './leave-result';
import { NoticePanel } from './NoticePanel';

const texts = t.leave;

export function LeaveResultSheet({
  outcome,
  onClose,
  onOpen,
  onReview,
}: {
  outcome: LeaveOutcome | null;
  onClose: () => void;
  onOpen: (id: string) => void;
  onReview?: () => void;
}) {
  const rest = outcome ? outcome.done - outcome.dropped.length - outcome.converted.length : 0;
  return (
    <BottomSheet
      visible={outcome !== null}
      title={outcome ? texts.resultTitle(outcome.done, outcome.total) : ''}
      onClose={onClose}
      closeLabel={texts.close}
      footer={
        outcome ? (
          <Button
            testID="leave-result-ok"
            label={outcome.done === 0 && onReview ? texts.reviewAgain : texts.understood}
            onPress={outcome.done === 0 && onReview ? onReview : onClose}
          />
        ) : null
      }
    >
      {outcome ? (
        <ScrollView contentContainerStyle={styles.content}>
          {outcome.dropped.length > 0 ? (
            <NoticePanel
              kind="warning"
              testID="leave-result-dropped"
              title={texts.droppedTitle(outcome.dropped.length)}
              lines={outcome.dropped.map((item) => item.line)}
              actions={[
                {
                  label: texts.defineSubstitute,
                  onPress: () => onOpen(outcome.dropped[0]!.substitutionId),
                },
              ]}
            />
          ) : null}
          {outcome.converted.length > 0 ? (
            <NoticePanel
              kind="warning"
              testID="leave-result-converted"
              title={texts.convertedTitle(outcome.converted.length)}
              lines={outcome.converted.map((item) => item.line)}
              actions={[
                {
                  label: texts.defineSubstitute,
                  onPress: () => onOpen(outcome.converted[0]!.substitutionId),
                },
              ]}
            >
              <View style={styles.badge}>
                <ClipboardList size={14} color={theme.color.feedback.warning.fg} />
                <AppText variant="labelSm" style={styles.badgeText}>
                  {texts.convertedBadge}
                </AppText>
              </View>
            </NoticePanel>
          ) : null}
          {outcome.failed.length > 0 ? (
            <NoticePanel
              kind="error"
              testID="leave-result-failed"
              title={texts.failedTitle(outcome.failed.length)}
              lines={outcome.failed.map((item) => item.line)}
              actions={
                outcome.failed.find((item) => item.openId)
                  ? [
                      {
                        label: texts.seeClassSubstitution,
                        onPress: () => onOpen(outcome.failed.find((item) => item.openId)!.openId!),
                      },
                    ]
                  : []
              }
            />
          ) : null}
          {outcome.done > 0 ? (
            <AppText variant="bodySm" tone="secondary">
              {rest > 0
                ? texts.resultRest(rest, texts.notices(outcome.people))
                : texts.notices(outcome.people)}
            </AppText>
          ) : null}
        </ScrollView>
      ) : null}
    </BottomSheet>
  );
}

const styles = StyleSheet.create({
  content: { gap: theme.space[3], paddingBottom: theme.space[2] },
  badge: {
    alignSelf: 'flex-start',
    flexDirection: 'row',
    alignItems: 'center',
    gap: 6,
    paddingVertical: theme.space[1],
    paddingLeft: theme.space[2],
    paddingRight: 10,
    borderRadius: theme.radius.pill,
    backgroundColor: theme.color.bg.surface,
  },
  badgeText: { color: theme.color.feedback.warning.fg },
});
