import { writeFile } from 'node:fs/promises';
import { fileURLToPath } from 'node:url';
import { dirname, resolve } from 'node:path';

const scriptDirectory = dirname(fileURLToPath(import.meta.url));
const backendUrl = (process.env.BACKEND_URL || 'https://bicentral-backend.onrender.com')
  .trim()
  .replace(/\/$/, '');

if (!/^https?:\/\/[^\s'";]+$/.test(backendUrl)) {
  throw new Error('BACKEND_URL deve ser uma URL HTTP(S) válida.');
}

const configContents = `window.BICENTRAL_BACKEND_URL = ${JSON.stringify(backendUrl)};\n`;
await writeFile(resolve(scriptDirectory, '../public/backend-config.js'), configContents, 'utf8');
