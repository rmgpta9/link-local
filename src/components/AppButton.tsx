import React from 'react';
import { StyleSheet, Text, TouchableOpacity } from 'react-native';
import { colors } from '../theme';

type Variant = 'primary' | 'success' | 'danger' | 'outline';

interface Props {
  title: string;
  onPress: () => void;
  variant?: Variant;
  disabled?: boolean;
  testID?: string;
}

export function AppButton({
  title,
  onPress,
  variant = 'primary',
  disabled = false,
  testID,
}: Props) {
  const outline = variant === 'outline';
  const background = {
    primary: colors.primary,
    success: colors.success,
    danger: colors.danger,
    outline: 'transparent',
  }[variant];

  return (
    <TouchableOpacity
      testID={testID}
      onPress={onPress}
      disabled={disabled}
      style={[
        styles.button,
        { backgroundColor: background },
        outline && styles.outline,
        disabled && styles.disabled,
      ]}
    >
      <Text style={[styles.text, outline && styles.outlineText]}>{title}</Text>
    </TouchableOpacity>
  );
}

const styles = StyleSheet.create({
  button: {
    paddingVertical: 12,
    paddingHorizontal: 16,
    borderRadius: 6,
    alignItems: 'center',
  },
  outline: { borderWidth: 1, borderColor: colors.primary },
  disabled: { opacity: 0.5 },
  text: { color: colors.onPrimary, fontSize: 16, fontWeight: '600' },
  outlineText: { color: colors.primary },
});
