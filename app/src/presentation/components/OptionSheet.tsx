import Check from 'lucide-react-native/icons/check';
import Square from 'lucide-react-native/icons/square';
import SquareCheck from 'lucide-react-native/icons/square-check';
import { useState } from 'react';
import { Pressable, ScrollView, StyleSheet, View } from 'react-native';

import { matchesQuery } from '@/presentation/format/text-search';
import { theme } from '@/presentation/theme';

import { AppText } from './AppText';
import { BottomSheet } from './BottomSheet';
import { Button } from './Button';
import { SearchField } from './SearchField';

export interface SheetOption<T extends string> {
  value: T;
  label: string;
  description?: string;
  disabled?: boolean;
}

interface ListSheetProps<T extends string> {
  visible: boolean;
  title: string;
  options: readonly SheetOption<T>[];
  onClose: () => void;
  closeLabel: string;
  emptyText: string;
  search?: { label: string; clearLabel: string };
}

export interface OptionSheetProps<T extends string> extends ListSheetProps<T> {
  selected: T | null;
  onSelect: (value: T) => void;
}

export interface ChecklistSheetProps<T extends string> extends ListSheetProps<T> {
  confirmLabel: (count: number) => string;
  onConfirm: (values: T[]) => void;
}

function useFilter() {
  const [query, setQuery] = useState('');
  return { query, setQuery, reset: () => setQuery('') };
}

function OptionList<T extends string>({
  options,
  query,
  emptyText,
  isChecked,
  multiple,
  onPress,
}: {
  options: readonly SheetOption<T>[];
  query: string;
  emptyText: string;
  isChecked: (value: T) => boolean;
  multiple: boolean;
  onPress: (value: T) => void;
}) {
  const shown = options.filter((option) => matchesQuery(query, option.label));
  return (
    <ScrollView keyboardShouldPersistTaps="handled" contentContainerStyle={styles.list}>
      {shown.length === 0 ? (
        <AppText variant="bodySm" tone="secondary" style={styles.empty}>
          {emptyText}
        </AppText>
      ) : (
        shown.map((option) => {
          const checked = isChecked(option.value);
          const Box = checked ? SquareCheck : Square;
          return (
            <Pressable
              key={option.value}
              testID={`option-${option.value}`}
              accessibilityRole={multiple ? 'checkbox' : 'radio'}
              accessibilityLabel={[option.label, option.description].filter(Boolean).join(', ')}
              accessibilityState={{ checked, disabled: option.disabled }}
              disabled={option.disabled}
              onPress={() => onPress(option.value)}
              style={({ pressed }) => [styles.option, pressed && styles.pressed]}
            >
              <View style={[styles.optionTexts, option.disabled && styles.disabled]}>
                <AppText variant="bodyMd">{option.label}</AppText>
                {option.description ? (
                  <AppText variant="bodySm" tone="secondary">
                    {option.description}
                  </AppText>
                ) : null}
              </View>
              {multiple ? (
                <Box
                  size={theme.size.icon.lg}
                  color={checked ? theme.color.action.primary : theme.color.border.input}
                />
              ) : checked ? (
                <Check size={theme.size.icon.md} color={theme.color.action.primary} />
              ) : null}
            </Pressable>
          );
        })
      )}
    </ScrollView>
  );
}

export function OptionSheet<T extends string>({
  visible,
  title,
  options,
  selected,
  onSelect,
  onClose,
  closeLabel,
  emptyText,
  search,
}: OptionSheetProps<T>) {
  const filter = useFilter();
  const close = () => {
    filter.reset();
    onClose();
  };
  return (
    <BottomSheet visible={visible} title={title} onClose={close} closeLabel={closeLabel}>
      {search ? (
        <SearchField
          label={search.label}
          value={filter.query}
          onChangeText={filter.setQuery}
          clearLabel={search.clearLabel}
        />
      ) : null}
      <OptionList
        options={options}
        query={filter.query}
        emptyText={emptyText}
        multiple={false}
        isChecked={(value) => value === selected}
        onPress={(value) => {
          filter.reset();
          onSelect(value);
        }}
      />
    </BottomSheet>
  );
}

export function ChecklistSheet<T extends string>({
  visible,
  title,
  options,
  onClose,
  closeLabel,
  emptyText,
  search,
  confirmLabel,
  onConfirm,
}: ChecklistSheetProps<T>) {
  const filter = useFilter();
  const [checked, setChecked] = useState<readonly T[]>([]);
  const close = () => {
    filter.reset();
    setChecked([]);
    onClose();
  };
  return (
    <BottomSheet
      visible={visible}
      title={title}
      onClose={close}
      closeLabel={closeLabel}
      footer={
        <Button
          testID="checklist-confirm"
          label={confirmLabel(checked.length)}
          disabled={checked.length === 0}
          onPress={() => {
            const values = [...checked];
            filter.reset();
            setChecked([]);
            onConfirm(values);
          }}
        />
      }
    >
      {search ? (
        <SearchField
          label={search.label}
          value={filter.query}
          onChangeText={filter.setQuery}
          clearLabel={search.clearLabel}
        />
      ) : null}
      <OptionList
        options={options}
        query={filter.query}
        emptyText={emptyText}
        multiple
        isChecked={(value) => checked.includes(value)}
        onPress={(value) =>
          setChecked((current) =>
            current.includes(value)
              ? current.filter((item) => item !== value)
              : [...current, value],
          )
        }
      />
    </BottomSheet>
  );
}

const styles = StyleSheet.create({
  list: { paddingBottom: theme.space[2] },
  option: {
    minHeight: theme.size.touch.comfortable,
    flexDirection: 'row',
    alignItems: 'center',
    gap: theme.space[3],
    paddingVertical: theme.space[3],
    borderBottomWidth: 1,
    borderBottomColor: theme.color.border.subtle,
  },
  pressed: { backgroundColor: theme.color.bg.surfacePressed },
  optionTexts: { flex: 1, gap: theme.space[1] },
  disabled: { opacity: 0.5 },
  empty: { paddingVertical: theme.space[6], textAlign: 'center' },
});
