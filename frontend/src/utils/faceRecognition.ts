import * as faceapi from '@vladmandic/face-api';

let modelsLoaded = false;

const MODEL_URL = '/models';

export async function loadFaceModels(): Promise<void> {
  if (modelsLoaded) return;
  await Promise.all([
    faceapi.nets.tinyFaceDetector.loadFromUri(MODEL_URL),
    faceapi.nets.faceLandmark68Net.loadFromUri(MODEL_URL),
    faceapi.nets.faceRecognitionNet.loadFromUri(MODEL_URL),
  ]);
  modelsLoaded = true;
}

export function areModelsLoaded(): boolean {
  return modelsLoaded;
}

export async function detectFace(video: HTMLVideoElement): Promise<Float32Array | null> {
  const detection = await faceapi
    .detectSingleFace(video, new faceapi.TinyFaceDetectorOptions({ inputSize: 416, scoreThreshold: 0.5 }))
    .withFaceLandmarks()
    .withFaceDescriptor();

  return detection?.descriptor ?? null;
}

export function euclideanDistance(a: Float32Array | number[], b: Float32Array | number[]): number {
  let sum = 0;
  for (let i = 0; i < a.length; i++) {
    const diff = a[i] - b[i];
    sum += diff * diff;
  }
  return Math.sqrt(sum);
}

export function findBestMatch(
  descriptor: Float32Array,
  knownDescriptors: { id: string; name: string; employee_id: string | null; descriptor: number[] }[],
  threshold = 0.6
): { id: string; name: string; employee_id: string | null; distance: number } | null {
  let bestMatch: { id: string; name: string; employee_id: string | null; distance: number } | null = null;

  for (const known of knownDescriptors) {
    const distance = euclideanDistance(descriptor, known.descriptor);
    if (distance < threshold && (!bestMatch || distance < bestMatch.distance)) {
      bestMatch = { id: known.id, name: known.name, employee_id: known.employee_id, distance };
    }
  }

  return bestMatch;
}

export { faceapi };
