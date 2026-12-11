// Inicia o Expo em modo mock (sem backend) de forma que funcione no Windows, macOS e Linux.
// Equivale a: EXPO_PUBLIC_USE_MOCK=true npx expo start --clear
const { spawn } = require('node:child_process');

const extraArgs = process.argv.slice(2);
const child = spawn('npx', ['expo', 'start', '--clear', ...extraArgs], {
  stdio: 'inherit',
  shell: true,
  env: { ...process.env, EXPO_PUBLIC_USE_MOCK: 'true' },
});

child.on('exit', (code) => process.exit(code ?? 0));
