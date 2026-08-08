import { mkdir, writeFile } from 'fs/promises';
import { join, dirname } from 'path';
import { fileURLToPath } from 'url';

const __dirname = dirname(fileURLToPath(import.meta.url));
const modelsDir = join(__dirname, '..', 'frontend', 'public', 'models');

const BASE_URL = 'https://raw.githubusercontent.com/vladmandic/face-api/master/model';

const models = [
  'tiny_face_detector_model-weights_manifest.json',
  'tiny_face_detector_model.bin',
  'face_landmark_68_model-weights_manifest.json',
  'face_landmark_68_model.bin',
  'face_recognition_model-weights_manifest.json',
  'face_recognition_model.bin',
];

async function downloadModels() {
  await mkdir(modelsDir, { recursive: true });
  console.log('Downloading face-api models...');

  for (const model of models) {
    const url = `${BASE_URL}/${model}`;
    const dest = join(modelsDir, model);
    console.log(`  Downloading ${model}...`);
    const res = await fetch(url);
    if (!res.ok) throw new Error(`Failed to download ${model}: ${res.status}`);
    const buffer = Buffer.from(await res.arrayBuffer());
    await writeFile(dest, buffer);
  }

  console.log('All models downloaded successfully!');
}

downloadModels().catch(err => {
  console.error('Error downloading models:', err);
  process.exit(1);
});
