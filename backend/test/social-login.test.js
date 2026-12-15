import assert from 'node:assert/strict';
import test from 'node:test';
import { BaseAuth } from 'firebase-admin/auth';
import jwt from 'jsonwebtoken';

process.env.FIREBASE_PROJECT_ID = 'queuelens-auth-test';
process.env.JWT_SECRET = 'queuelens-test-key-used-only-for-unit-tests';
process.env.JWT_EXPIRES_IN = '1h';
delete process.env.FIREBASE_AUTH_EMULATOR_HOST;

const { pool } = await import('../src/config/db.js');
const { exchangeSocialIdToken } = await import('../src/services/socialAuthService.js');
const facebook = 'facebook.com';
const google = 'google.com';
const subject = '12345678';
const facebookUser = { id: 23, email: 'fb@example.com', full_name: 'Facebook User' };

function mockFirebase(t, provider, options = {}) {
  t.mock.method(BaseAuth.prototype, 'verifyIdToken', async (token, checkRevoked) => {
    assert.equal(token, 'firebase-token');
    assert.equal(checkRevoked, true);
    return {
      uid: 'firebase-user',
      email: 'firebase@example.com',
      email_verified: provider === google,
      firebase: { sign_in_provider: provider, identities: { [provider]: [subject] } },
      ...options.claims,
    };
  });
  return t.mock.method(BaseAuth.prototype, 'getUser', async (uid) => {
    assert.equal(uid, 'firebase-user');
    return {
      providerData: [{
        providerId: facebook,
        uid: subject,
        email: facebookUser.email,
        displayName: facebookUser.full_name,
        ...options.facebookProfile,
      }],
    };
  });
}

function assertJwt(result, user) {
  assert.deepEqual(result.user, user);
  const claims = jwt.verify(result.token, process.env.JWT_SECRET);
  assert.equal(claims.id, user.id);
  assert.equal(claims.email, user.email);
}

test('Facebook creates a social-only account and repeat login reuses the provider identity', async (t) => {
  const getUser = mockFirebase(t, facebook);
  let storedUser;
  t.mock.method(pool, 'execute', async (_sql, args) => {
    assert.deepEqual(args, [facebook, Buffer.from(subject)]);
    return [[storedUser]];
  });
  const getConnection = t.mock.method(pool, 'getConnection', async () => ({
    beginTransaction: async () => {},
    commit: async () => { storedUser = facebookUser; },
    release: () => {},
    execute: async (sql, args) => {
      if (sql.startsWith('INSERT INTO users')) {
        assert.match(sql, /VALUES \(\?, \?, NULL\)/);
        assert.deepEqual(args, [facebookUser.email, facebookUser.full_name]);
        return [{ insertId: facebookUser.id }];
      }
      if (sql.startsWith('INSERT INTO user_social_identities')) {
        assert.deepEqual(args, [facebook, Buffer.from(subject), facebookUser.id]);
        return [{}];
      }
      assert.deepEqual(args, [facebookUser.id]);
      return [[facebookUser]];
    },
  }));

  assertJwt(await exchangeSocialIdToken('firebase-token'), facebookUser);
  assertJwt(await exchangeSocialIdToken('firebase-token'), facebookUser);
  assert.equal(getConnection.mock.callCount(), 1);
  assert.equal(getUser.mock.callCount(), 1);
});

test('Facebook rejects a duplicate email unless the matching identity already exists', async (t) => {
  mockFirebase(t, facebook);
  let storedUser;
  t.mock.method(pool, 'execute', async () => [[storedUser]]);
  t.mock.method(pool, 'getConnection', async () => ({
    beginTransaction: async () => {},
    rollback: async () => {},
    release: () => {},
    execute: async () => { throw Object.assign(new Error('Duplicate email'), { code: 'ER_DUP_ENTRY' }); },
  }));
  await assert.rejects(exchangeSocialIdToken('firebase-token'), { code: 'SOCIAL_EMAIL_CONFLICT' });

  // A second request can lose the insert race but then find the newly committed identity.
  pool.execute.mock.mockImplementationOnce(async () => [[]]);
  storedUser = facebookUser;
  assertJwt(await exchangeSocialIdToken('firebase-token'), facebookUser);
});

test('Facebook requires an email from the matching Facebook profile for a new account', async (t) => {
  mockFirebase(t, facebook, { facebookProfile: { email: undefined } });
  t.mock.method(pool, 'execute', async () => [[]]);
  await assert.rejects(exchangeSocialIdToken('firebase-token'), { code: 'SOCIAL_EMAIL_REQUIRED' });
});

test('a linked Facebook identity cannot exchange a token signed in with an unsupported provider', async (t) => {
  mockFirebase(t, 'password', { claims: {
    firebase: { sign_in_provider: 'password', identities: { [facebook]: [subject] } },
  } });
  await assert.rejects(exchangeSocialIdToken('firebase-token'), { code: 'INVALID_SOCIAL_TOKEN' });
});

test('Google still uses its verified email and existing Google identity', async (t) => {
  const getUser = mockFirebase(t, google);
  const user = { id: 42, email: 'firebase@example.com', full_name: 'Google User' };
  t.mock.method(pool, 'execute', async (_sql, args) => {
    assert.deepEqual(args, [google, Buffer.from(subject)]);
    return [[user]];
  });
  assertJwt(await exchangeSocialIdToken('firebase-token'), user);
  assert.equal(getUser.mock.callCount(), 0);
});

test('Google still rejects unverified emails', async (t) => {
  mockFirebase(t, google, { claims: { email_verified: false } });
  await assert.rejects(exchangeSocialIdToken('firebase-token'), { code: 'INVALID_SOCIAL_TOKEN' });
});
