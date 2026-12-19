import { writeFileSync } from 'node:fs';

import openapiTS, { astToString } from 'openapi-typescript';

const contract = new URL('../../contracts/openapi.yaml', import.meta.url);
const output = new URL('../src/data/api/schema.gen.ts', import.meta.url);

const ast = await openapiTS(contract);
writeFileSync(output, astToString(ast, { formatOptions: { removeComments: true } }));
