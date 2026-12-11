import { Image, type ImageStyle, type StyleProp } from 'react-native';

const POSES = {
  acenando: require('../../assets/brand/digazinho.png'),
  pensando: require('../../assets/brand/digazinho-pensando.png'),
};

export type MascotPose = keyof typeof POSES;

/** Digazinho, o mascote do Assistente QWERTY. Arte-fonte: `design/mascote/`. */
export function Mascot({ pose = 'acenando', size = 96, style }: { pose?: MascotPose; size?: number; style?: StyleProp<ImageStyle> }) {
  return (
    <Image
      source={POSES[pose]}
      style={[{ width: size, height: size }, style]}
      resizeMode="contain"
      accessibilityIgnoresInvertColors
      accessible={false}
    />
  );
}
