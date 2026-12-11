import { Text, type TextProps } from 'react-native';

import { font } from '@/theme/colors';
import { useAppTheme } from '@/theme/theme';

type Variant = 'title' | 'heading' | 'body' | 'small' | 'tiny' | 'label';

interface AppTextProps extends TextProps {
  variant?: Variant;
  muted?: boolean;
  color?: string;
  weight?: '400' | '500' | '600' | '700';
}

const SIZES: Record<Variant, number> = {
  title: font.title,
  heading: font.heading,
  body: font.body,
  small: font.small,
  tiny: font.tiny,
  label: font.small,
};

const WEIGHTS: Record<Variant, AppTextProps['weight']> = {
  title: '700',
  heading: '600',
  body: '400',
  small: '400',
  tiny: '500',
  label: '600',
};

export function AppText({ variant = 'body', muted, color, weight, style, ...rest }: AppTextProps) {
  const { colors } = useAppTheme();
  const isHeader = variant === 'title' || variant === 'heading';
  return (
    <Text
      accessibilityRole={isHeader ? 'header' : undefined}
      style={[
        {
          color: color ?? (muted ? colors.textMuted : colors.text),
          fontSize: SIZES[variant],
          fontWeight: weight ?? WEIGHTS[variant],
          lineHeight: Math.round(SIZES[variant] * 1.4),
          letterSpacing: variant === 'label' ? 0.2 : undefined,
        },
        style,
      ]}
      {...rest}
    />
  );
}
