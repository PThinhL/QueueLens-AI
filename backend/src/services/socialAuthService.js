import { applicationDefault, initializeApp } from 'firebase-admin/app';
import { getAuth } from 'firebase-admin/auth';
import env, { DEFAULT_JWT_SECRET } from '../config/env.js';
import { createSocialUser, findSocialUser } from '../repositories/socialIdentityRepository.js';
import { AppError } from '../utils/AppError.js';
import { socialEmailSchema } from '../validators/authValidator.js';
import { signAccessToken } from './authService.js';

const googleProvider = 'google.com';
const invalidTokenErrors = new Set([
  'auth/argument-error',
  'auth/invalid-id-token',
  'auth/id-token-expired',
  'auth/id-token-revoked',
  'auth/user-disabled',
  'auth/user-not-found',
]);
let firebaseApp;

function socialUnavailable() {
  return new AppError('Hiện chưa thể đăng nhập với Google.', 503, 'SOCIAL_AUTH_UNAVAILABLE');
}

function invalidSocialToken() {
  return new AppError('Không thể xác minh tài khoản Google.', 401, 'INVALID_SOCIAL_TOKEN');
}

async function verifyGoogleIdentity(idToken) {
  const projectId = env.FIREBASE_PROJECT_ID;
  if (!projectId || process.env.FIREBASE_AUTH_EMULATOR_HOST ||
      env.JWT.SECRET === DEFAULT_JWT_SECRET || Buffer.byteLength(env.JWT.SECRET) < 32) {
    throw socialUnavailable();
  }

  let decoded;
  try {
    firebaseApp ??= initializeApp({ projectId, credential: applicationDefault() }, 'queuelens-social');
    decoded = await getAuth(firebaseApp).verifyIdToken(idToken, true);
  } catch (error) {
    if (invalidTokenErrors.has(error.code)) throw invalidSocialToken();
    console.error('[Social auth] Firebase Admin verification unavailable');
    throw socialUnavailable();
  }

  const googleIds = decoded.firebase?.identities?.[googleProvider];
  const googleId = Array.isArray(googleIds) && googleIds.length === 1 ? googleIds[0] : null;
  const email = socialEmailSchema.validate(decoded.email);
  if (decoded.firebase?.sign_in_provider !== googleProvider || decoded.email_verified !== true ||
      email.error || typeof googleId !== 'string' || !googleId || Buffer.byteLength(googleId) > 255) {
    throw invalidSocialToken();
  }

  return {
    provider: googleProvider,
    subject: Buffer.from(googleId),
    email: email.value,
    fullName: [...(typeof decoded.name === 'string' ? decoded.name.trim() : '')].slice(0, 100).join('')
      || 'Tài khoản Google',
  };
}

export async function exchangeGoogleIdToken(idToken) {
  const identity = await verifyGoogleIdentity(idToken);
  const { provider, subject } = identity;
  let user = await findSocialUser(provider, subject);
  if (!user) {
    try {
      user = await createSocialUser(identity);
    } catch (error) {
      if (error.code !== 'ER_DUP_ENTRY') throw error;

      // A concurrent exchange may have created this identity. An email collision alone proves no link.
      user = await findSocialUser(provider, subject);
      if (!user) {
        throw new AppError(
          'Email này đã thuộc một tài khoản QueueLens khác. Hãy dùng cách đăng nhập ban đầu.',
          409,
          'SOCIAL_EMAIL_CONFLICT'
        );
      }
    }
  }
  return { token: signAccessToken(user), user };
}
