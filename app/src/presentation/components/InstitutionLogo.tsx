import { brand } from '@brand';
import { Image, StyleSheet } from 'react-native';

export interface InstitutionLogoProps {
  width: number;
  height: number;
}

export function InstitutionLogo({ width, height }: InstitutionLogoProps) {
  if (!brand) return null;
  return (
    <Image
      source={brand.logo}
      style={[styles.image, { width, height }]}
      accessible
      accessibilityRole="image"
      accessibilityLabel={brand.logoLabel}
    />
  );
}

const styles = StyleSheet.create({
  image: { resizeMode: 'contain' },
});
