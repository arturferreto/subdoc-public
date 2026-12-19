import { spawnSync } from 'node:child_process';
import path from 'node:path';

interface Probe {
  file: string;
  source: string;
}

const rejected: Probe[] = [
  { file: 'src/domain/time/probe.ts', source: "export { firebaseApp } from '@/firebase';" },
  { file: 'src/domain/time/probe.ts', source: "export { firebaseApp } from '../../firebase';" },
  {
    file: 'src/domain/time/probe.ts',
    source: "export { firebaseApp } from '../../firebase/index';",
  },
  { file: 'src/domain/probe.ts', source: "export { appConfig } from '@/services/config';" },
  { file: 'src/domain/probe.ts', source: "export { fetchHealth } from '../data/api/health';" },
  { file: 'src/domain/probe.ts', source: "export { t } from '@/presentation/i18n';" },
  { file: 'src/domain/probe.ts', source: "export { useState } from 'react';" },
  { file: 'src/domain/probe.ts', source: "export { default as Constants } from 'expo-constants';" },
  { file: 'src/presentation/probe.ts', source: "export { firebaseApp } from '@/firebase';" },
  {
    file: 'src/presentation/screens/probe.tsx',
    source: "export { firebaseApp } from '../../firebase';",
  },
  {
    file: 'src/presentation/probe.ts',
    source: "export { getApp } from '@react-native-firebase/app';",
  },
  { file: 'src/app/probe.tsx', source: "export { firebaseApp } from '@/firebase';" },
  { file: 'src/data/probe.ts', source: "export { getApp } from '@react-native-firebase/app';" },
  { file: 'src/services/probe.ts', source: "export { getApp } from '@react-native-firebase/app';" },
  { file: 'src/data/probe.ts', source: "export { initializeApp } from 'firebase/app';" },
  { file: 'src/presentation/probe.ts', source: "export { default } from 'firebase';" },
];

const allowed: Probe[] = [
  { file: 'src/data/probe.ts', source: "export { firebaseApp } from '@/firebase';" },
  { file: 'src/services/probe.ts', source: "export { firebaseApp } from '../firebase';" },
  { file: 'src/firebase/probe.ts', source: "export { getApp } from '@react-native-firebase/app';" },
  { file: 'src/presentation/probe.ts', source: "export { weekOf } from '@/domain/time/week';" },
  { file: 'src/data/probe.ts', source: "export { weekOf } from '@/domain/time/week';" },
  { file: 'src/domain/probe.ts', source: "export { addDays } from 'date-fns';" },
];

function lint(probes: Probe[]): string[][] {
  const result = spawnSync(
    process.execPath,
    [path.resolve(__dirname, '../../scripts/lint-probe.cjs')],
    {
      input: JSON.stringify(probes),
      encoding: 'utf8',
    },
  );
  if (result.status !== 0) {
    throw new Error(`lint-probe failed: ${result.stderr}`);
  }
  return JSON.parse(result.stdout) as string[][];
}

describe('ESLint layer rules', () => {
  let rejectedResults: string[][];
  let allowedResults: string[][];

  beforeAll(() => {
    const results = lint([...rejected, ...allowed]);
    rejectedResults = results.slice(0, rejected.length);
    allowedResults = results.slice(rejected.length);
  }, 120_000);

  it.each(rejected.map((probe, index) => [probe.file, probe.source, index] as const))(
    'rejects %s importing: %s',
    (_file, _source, index) => {
      expect(rejectedResults[index]).not.toHaveLength(0);
    },
  );

  it.each(allowed.map((probe, index) => [probe.file, probe.source, index] as const))(
    'allows %s importing: %s',
    (_file, _source, index) => {
      expect(allowedResults[index]).toEqual([]);
    },
  );
});
