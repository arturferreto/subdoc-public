const path = require('node:path');
const { ESLint } = require('eslint');

const LAYER_RULES = new Set(['no-restricted-imports', 'import/no-restricted-paths']);
const appRoot = path.resolve(__dirname, '..');

async function main() {
  let input = '';
  for await (const chunk of process.stdin) input += chunk;
  const cases = JSON.parse(input);
  const eslint = new ESLint({ cwd: appRoot });
  const output = [];
  for (const { file, source } of cases) {
    const [result] = await eslint.lintText(`${source}\n`, { filePath: path.join(appRoot, file) });
    output.push(
      result.messages
        .filter((message) => message.ruleId && LAYER_RULES.has(message.ruleId))
        .map((message) => message.message),
    );
  }
  process.stdout.write(JSON.stringify(output));
}

main().catch((error) => {
  console.error(error);
  process.exit(1);
});
