import { readFileSync } from 'node:fs';
import { performance } from 'node:perf_hooks';
import env from '../src/config/env.js';
import { MOBILE_EMBEDDER_VERSION, rankCounterCandidates } from '../src/services/counterMatching.js';
import { calculateHaversineMeters } from '../src/utils/mathUtils.js';

if (process.argv.length !== 3) {
  throw new Error('Usage: node scripts/benchmark-counter-matching.js <embeddings.json>');
}
const { references, scans } = JSON.parse(readFileSync(process.argv[2], 'utf8'));
const referenceIds = new Set(references?.map(({ location_id }) => location_id));
if (!references?.length || !scans?.length || referenceIds.size !== references.length ||
    scans.some(({ location_id }) => !referenceIds.has(location_id)) ||
    [...references, ...scans].some(
      ({ location_id, lat, lng }) => !Number.isInteger(location_id) || location_id <= 0 ||
        !Number.isFinite(lat) || Math.abs(lat) > 90 || !Number.isFinite(lng) || Math.abs(lng) > 180
    )) {
  throw new Error('Expected unique reference locations and labeled scans with valid GPS coordinates');
}

function score(results) {
  const timings = results.map(({ ms }) => ms).sort((a, b) => a - b);
  return {
    top1: results.filter(({ rank }) => rank === 1).length,
    top3: results.filter(({ rank }) => rank > 0).length,
    rankingP50Ms: timings[Math.ceil(timings.length * 0.50) - 1],
    rankingP95Ms: timings[Math.ceil(timings.length * 0.95) - 1],
  };
}

function evaluate(candidates, scan, vector) {
  const start = performance.now();
  const result = rankCounterCandidates(candidates, vector, MOBILE_EMBEDDER_VERSION);
  const ms = performance.now() - start;
  return {
    rank: result.topCandidates.findIndex(({ id }) => id === scan.location_id) + 1,
    matchedByImage: result.matchedByImage,
    ms,
  };
}

const gpsOnly = [];
const gpsAndImage = [];
let scansOutsideCorrectLocationRadius = 0;
for (const scan of scans) {
  const candidates = references.map((reference) => ({
    id: reference.location_id,
    distance_m: calculateHaversineMeters(scan.lat, scan.lng, reference.lat, reference.lng),
    embedding_vector: reference.embedding_vector,
    embedder_version: MOBILE_EMBEDDER_VERSION,
  })).filter(({ distance_m }) => distance_m <= env.AI_CONFIG.GPS_RADIUS_M);

  if (!candidates.some(({ id }) => id === scan.location_id)) scansOutsideCorrectLocationRadius += 1;
  gpsOnly.push(evaluate(candidates, scan, null));
  gpsAndImage.push(evaluate(candidates, scan, scan.embedding_vector));
}

console.log(JSON.stringify({
  scans: scans.length,
  gpsOnly: score(gpsOnly),
  gpsAndImage: score(gpsAndImage),
  gpsFallbacks: gpsAndImage.filter(({ matchedByImage }) => !matchedByImage).length,
  scansOutsideCorrectLocationRadius,
}, null, 2));
