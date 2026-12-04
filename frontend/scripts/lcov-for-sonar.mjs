// Rewrites the frontend coverage report for the Sonar analysis, which runs from the repository root:
// Vitest writes file paths relative to frontend/ (with backslashes on Windows), Sonar needs them
// relative to the root. Input: coverage/frontend/lcov.info. Output: coverage/frontend/lcov-sonar.info.
import { readFileSync, writeFileSync } from 'node:fs';

const input = 'coverage/frontend/lcov.info';
const output = 'coverage/frontend/lcov-sonar.info';
const lines = readFileSync(input, 'utf8').split('\n');
const fixed = lines.map((line) =>
  line.startsWith('SF:') ? `SF:frontend/${line.slice(3).trim().replaceAll('\\', '/')}` : line,
);
writeFileSync(output, fixed.join('\n'));
console.log(`${output}: ${fixed.filter((l) => l.startsWith('SF:')).length} files`);
