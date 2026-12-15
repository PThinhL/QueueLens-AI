import assert from 'node:assert/strict';
import test from 'node:test';
import { validate } from '../src/middlewares/validateMiddleware.js';
import {
  confirmOverrideSchema,
  historyQuerySchema,
  nearbyQuerySchema,
  resolveAndEstimateSchema,
} from '../src/validators/locationValidator.js';
import { feedbackBodySchema, reportIdParamSchema } from '../src/validators/reportValidator.js';

function runValidation(schema, source, payload) {
  const request = { [source]: payload };
  let error;
  validate(schema, source)(request, {}, (result) => { error = result; });
  return { value: request[source], error };
}

const scan = {
  lat: 10.25,
  lng: 106.5,
  ai_count: 4,
  confirmed_count: 5,
  detector_model: 'EffDet-L2-INT8',
};

test('resolve accepts the Android GPS and count fields without an embedding', () => {
  const { value, error } = runValidation(resolveAndEstimateSchema, 'body', scan);
  assert.equal(error, undefined);
  assert.deepEqual(value, {
    ...scan,
    embedding_vector: null,
    embedder_version: 'mobilenet_v3_large_1280',
    suggested_category: 'FNB_DRINK',
  });
});

test('resolve rejects former latitude and longitude field names', () => {
  const { lat, lng, ...counts } = scan;
  const { error } = runValidation(resolveAndEstimateSchema, 'body', {
    ...counts,
    latitude: lat,
    longitude: lng,
  });
  assert.equal(error.statusCode, 400);
  assert.equal(error.code, 'VALIDATION_ERROR');
  assert.deepEqual(error.details.map(({ field }) => field), ['lat', 'lng']);
});

test('resolve rejects out-of-range coordinates and counts', () => {
  const { error } = runValidation(resolveAndEstimateSchema, 'body', {
    ...scan,
    lat: 91,
    lng: -181,
    ai_count: -1,
    confirmed_count: 501,
  });
  assert.equal(error.statusCode, 400);
  assert.deepEqual(error.details.map(({ field }) => field),
    ['lat', 'lng', 'ai_count', 'confirmed_count']);
});

test('confirm accepts selected_location_id for an existing counter', () => {
  const { value, error } = runValidation(confirmOverrideSchema, 'body', {
    report_id: 42,
    selected_location_id: 9,
  });
  assert.equal(error, undefined);
  assert.equal(value.report_id, 42);
  assert.equal(value.selected_location_id, 9);
  assert.equal(value.new_location_name, undefined);
});

test('confirm accepts the name and each supported string category for a new counter', () => {
  for (const category of ['ADMIN_DESK', 'CANTEEN_FOOD', 'FNB_DRINK']) {
    const body = { report_id: 42, new_location_name: 'Quầy thử nghiệm', category_id: category };
    const { value, error } = runValidation(confirmOverrideSchema, 'body', body);
    assert.equal(error, undefined);
    assert.deepEqual(value, body);
  }
});

test('confirm preserves the explicit model version and GPS pair from a scan', () => {
  const body = {
    report_id: 42,
    new_location_name: 'Quầy thử nghiệm',
    category_id: 'FNB_DRINK',
    embedder_version: 'mobilenet_v3_small_1024_v1',
    embedding_vector: [1, ...Array(1023).fill(0)],
    lat: 10.25,
    lng: 106.5,
  };
  const { value, error } = runValidation(confirmOverrideSchema, 'body', body);
  assert.equal(error, undefined);
  assert.deepEqual(value, body);

  const { lng, ...incomplete } = body;
  assert.equal(runValidation(confirmOverrideSchema, 'body', incomplete).error.statusCode, 400);
});

test('confirm rejects the old override fields and numeric category IDs', () => {
  for (const body of [
    { report_id: 42, location_id: 9 },
    { report_id: 42, location_name: 'Quầy thử nghiệm' },
    { report_id: 42, new_location_name: 'Quầy thử nghiệm', category_id: 2 },
  ]) {
    const { error } = runValidation(confirmOverrideSchema, 'body', body);
    assert.equal(error.statusCode, 400);
    assert.equal(error.code, 'VALIDATION_ERROR');
  }
});

test('nearby, history and feedback accept the Android query and body fields', () => {
  for (const [schema, source, payload] of [
    [nearbyQuerySchema, 'query', { lat: 10.25, lng: 106.5, radius_km: 5 }],
    [historyQuerySchema, 'query', { limit: 20 }],
    [reportIdParamSchema, 'params', { reportId: 42 }],
    [feedbackBodySchema, 'body', { actual_wait_sec: 240 }],
  ]) {
    const { value, error } = runValidation(schema, source, payload);
    assert.equal(error, undefined);
    assert.deepEqual(value, payload);
  }
});
