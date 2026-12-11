import DateTimePicker, { DateTimePickerAndroid, type DateTimePickerEvent } from '@react-native-community/datetimepicker';
import Ionicons from '@expo/vector-icons/Ionicons';
import { useState } from 'react';
import { Modal, Platform, Pressable, StyleSheet, View } from 'react-native';

import { formatDate } from '@/domain/format';
import { isoFromLocalDate, localDateFromIso } from '@/domain/dates';
import { radius, spacing } from '@/theme/colors';
import { useAppTheme } from '@/theme/theme';

import { AppText } from './AppText';
import { Button } from './Button';

interface DateFieldProps {
  /** Rótulo acessível (ex.: "Vencimento"). */
  label: string;
  /** Data escolhida em AAAA-MM-DD (LocalDate), ou null. */
  value: string | null;
  onChange: (iso: string | null) => void;
  placeholder?: string;
  /** Datas mínima e máxima em AAAA-MM-DD. */
  minimumDate?: string;
  maximumDate?: string;
  /** Mostra o "x" para limpar (campos opcionais). */
  clearable?: boolean;
}

/**
 * Campo de data com o calendário nativo: no Android abre o diálogo do sistema; no iPhone,
 * um calendário numa folha com "Confirmar". Devolve sempre AAAA-MM-DD (LocalDate).
 */
export function DateField({ label, value, onChange, placeholder = 'Escolher data', minimumDate, maximumDate, clearable }: DateFieldProps) {
  const { colors, scheme } = useAppTheme();
  const [iosOpen, setIosOpen] = useState(false);
  const [iosDraft, setIosDraft] = useState<Date>(new Date());

  const initial = value ? localDateFromIso(value) : minimumDate ? localDateFromIso(minimumDate) : new Date();
  const min = minimumDate ? localDateFromIso(minimumDate) : undefined;
  const max = maximumDate ? localDateFromIso(maximumDate) : undefined;

  function open() {
    if (Platform.OS === 'android') {
      DateTimePickerAndroid.open({
        value: initial,
        mode: 'date',
        minimumDate: min,
        maximumDate: max,
        onChange: (event: DateTimePickerEvent, date?: Date) => {
          if (event.type === 'set' && date) onChange(isoFromLocalDate(date));
        },
      });
      return;
    }
    setIosDraft(initial);
    setIosOpen(true);
  }

  return (
    <>
      <Pressable
        accessibilityRole="button"
        accessibilityLabel={label}
        accessibilityValue={{ text: value ? formatDate(value) : 'sem data' }}
        accessibilityHint="Abre o calendário"
        onPress={open}
        style={({ pressed }) => [
          styles.field,
          { borderColor: colors.border, backgroundColor: pressed ? colors.surfaceMuted : colors.surface },
        ]}
      >
        <Ionicons name="calendar-outline" size={18} color={colors.primary} />
        <AppText style={styles.flex} color={value ? colors.text : colors.textMuted}>
          {value ? formatDate(value) : placeholder}
        </AppText>
        {clearable && value ? (
          <Pressable accessibilityRole="button" accessibilityLabel={`Limpar ${label}`} hitSlop={8} onPress={() => onChange(null)}>
            <Ionicons name="close-circle" size={18} color={colors.textMuted} />
          </Pressable>
        ) : null}
      </Pressable>

      {Platform.OS === 'ios' ? (
        <Modal visible={iosOpen} transparent animationType="slide" onRequestClose={() => setIosOpen(false)}>
          <Pressable style={[styles.flex, { backgroundColor: colors.overlay }]} onPress={() => setIosOpen(false)} accessibilityLabel="Fechar" />
          <View style={[styles.sheet, { backgroundColor: colors.surface }]}>
            <AppText variant="heading">{label}</AppText>
            <DateTimePicker
              value={iosDraft}
              mode="date"
              display="inline"
              locale="pt-BR"
              themeVariant={scheme}
              minimumDate={min}
              maximumDate={max}
              onChange={(_e, date) => date && setIosDraft(date)}
            />
            <Button
              label="Confirmar"
              onPress={() => {
                onChange(isoFromLocalDate(iosDraft));
                setIosOpen(false);
              }}
            />
            <Button label="Cancelar" variant="ghost" onPress={() => setIosOpen(false)} />
          </View>
        </Modal>
      ) : null}
    </>
  );
}

const styles = StyleSheet.create({
  flex: { flex: 1 },
  field: {
    minHeight: 48,
    flexDirection: 'row',
    alignItems: 'center',
    gap: spacing.sm,
    borderWidth: 1,
    borderRadius: radius.md,
    paddingHorizontal: spacing.md,
  },
  sheet: { padding: spacing.lg, paddingBottom: spacing.xxl, gap: spacing.sm, borderTopLeftRadius: radius.lg, borderTopRightRadius: radius.lg },
});
