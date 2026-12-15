import env from '../config/env.js';
import { cosineSimilarity, parseEmbeddingVector } from '../utils/mathUtils.js';

export const MOBILE_EMBEDDER_VERSION = 'mobilenet_v3_small_1024_v1';
const MIN_SIMILARITY_MARGIN = 0.02;

export function isUsableCounterEmbedding(vector, version) {
  const dimensions = version === MOBILE_EMBEDDER_VERSION ? 1024 : env.AI_CONFIG.EMBEDDING_DIM;
  if ((version !== MOBILE_EMBEDDER_VERSION && version !== env.AI_CONFIG.EMBEDDER_VERSION) ||
    !Array.isArray(vector) || vector.length !== dimensions || !vector.every(Number.isFinite)) {
    return false;
  }
  const normSquared = vector.reduce((sum, component) => sum + component * component, 0);
  return Number.isFinite(normSquared) && normSquared > 0;
}

export function rankCounterCandidates(candidates, vector, version) {
  const hasEmbedding = isUsableCounterEmbedding(vector, version);
  const rankedByGps = candidates.map((candidate) => {
    const reference = hasEmbedding && candidate.embedder_version === version
      ? parseEmbeddingVector(candidate.embedding_vector)
      : null;
    const similarity = isUsableCounterEmbedding(reference, version)
      ? cosineSimilarity(vector, reference)
      : null;
    return { ...candidate, similarity };
  }).sort((a, b) => Number(a.distance_m) - Number(b.distance_m) || a.id - b.id);

  const [best, runnerUp] = rankedByGps
    .filter(({ similarity }) => similarity !== null)
    .sort((a, b) => b.similarity - a.similarity);
  const matchedByImage = Boolean(
    best && best.similarity >= env.AI_CONFIG.SIMILARITY_THRESHOLD &&
      (rankedByGps.length === 1 || runnerUp) &&
      (!runnerUp || best.similarity - runnerUp.similarity >= MIN_SIMILARITY_MARGIN)
  );
  const ranked = matchedByImage
    ? [best, ...rankedByGps.filter(({ id }) => id !== best.id)]
    : rankedByGps;

  return { topCandidates: ranked.slice(0, 3), matchedByImage };
}
