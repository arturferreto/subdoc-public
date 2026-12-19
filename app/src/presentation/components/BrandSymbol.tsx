import { Image, StyleSheet } from 'react-native';

const symbol = require('../../../assets/images/brand-symbol.png');

export interface BrandSymbolProps {
  size: 56 | 96;
}

export function BrandSymbol({ size }: BrandSymbolProps) {
  return (
    <Image
      source={symbol}
      style={[styles.image, { width: size, height: size }]}
      accessibilityIgnoresInvertColors
      accessible={false}
      importantForAccessibility="no"
    />
  );
}

const styles = StyleSheet.create({
  image: { resizeMode: 'contain' },
});
