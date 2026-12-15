import assert from 'node:assert/strict';
import test from 'node:test';
import { MOBILE_EMBEDDER_VERSION, rankCounterCandidates } from '../src/services/counterMatching.js';

function vector(a, b = 0, c = 0) {
  return [a, b, c, ...Array(1021).fill(0)];
}

function counter(id, distance, embedding, version = MOBILE_EMBEDDER_VERSION) {
  return { id, distance_m: distance, embedding_vector: embedding, embedder_version: version };
}

const query = vector(1);
const rank = (candidates, embedding = query) =>
  rankCounterCandidates(candidates, embedding, MOBILE_EMBEDDER_VERSION);
const ids = ({ topCandidates }) => topCandidates.map(({ id }) => id);

test('a strong image match takes first place and keeps the closest GPS alternatives', () => {
  const result = rank([
    counter(4, 40, JSON.stringify(query)),
    counter(3, 30, vector(0, 1)),
    counter(1, 10, null),
    counter(2, 20, null),
  ]);
  assert.equal(result.matchedByImage, true);
  assert.deepEqual(ids(result), [4, 1, 2]);
  assert.equal(result.topCandidates[0].similarity, 1);
});

test('close image scores retain GPS order regardless of input order', () => {
  const candidates = [counter(3, 20, query), counter(1, 10, vector(0.99, 0.14))];
  for (const order of [candidates, candidates.toReversed()]) {
    assert.equal(rank(order).matchedByImage, false);
    assert.deepEqual(ids(rank(order)), [1, 3]);
  }
});

test('a single reference cannot disambiguate several nearby counters', () => {
  const result = rank([counter(1, 10, null), counter(2, 20, query)]);
  assert.equal(result.matchedByImage, false);
  assert.deepEqual(ids(result), [1, 2]);
});

test('missing, incompatible, invalid and weak embeddings keep GPS order', () => {
  const candidates = [
    counter(7, 70, query, null),
    counter(6, 60, query, 'mobilenet_v3_large_1280'),
    counter(5, 50, Array(1023).fill(1)),
    counter(4, 40, vector(Infinity)),
    counter(3, 30, vector(0, 1)),
    counter(2, 10, null),
    counter(1, 10, vector(0, 0, 1)),
  ];
  for (const embedding of [query, null, Array(1023).fill(1), vector(0), vector(Infinity)]) {
    const result = rank(candidates, embedding);
    assert.equal(result.matchedByImage, false);
    assert.deepEqual(ids(result), [1, 2, 3]);
  }
  const incompatible = rank(candidates.slice(0, 4));
  assert.deepEqual(incompatible.topCandidates.map((item) => item.similarity), [null, null, null]);
});
